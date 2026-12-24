package com.bydmate.app.voice.answers

import android.util.Log
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceHistory
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.freshSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** The answer to a read question: the sentence to say, or no reading behind it. */
sealed interface VehicleAnswer {
    data class Text(val text: String) : VehicleAnswer
    data object NoData : VehicleAnswer
}

/**
 * The one entry for every `ASK` question: collects the readings itself, live, recorded and from
 * the history. Live readings count only while the snapshot is fresh ([freshSnapshot]).
 * The whole answer takes at most [ANSWER_TIMEOUT_MS]. Never throws except on cancellation. The questions beyond the first eight and the last trip are
 * asked and answered in Polish and Ukrainian only.
 */
@Singleton
class VehicleAnswers @Inject constructor(
    private val gate: VoiceGate,
    private val history: VoiceHistory,
    private val car: CarReads,
    private val drive: DriveReads,
) {
    internal var clock: () -> Long = System::currentTimeMillis
    internal var zone: () -> ZoneId = { ZoneId.systemDefault() }

    suspend fun answer(question: VehicleQuestion, language: VoiceLanguage): VehicleAnswer {
        val text = try {
            readInTime(question, language)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) { // a failed read is a missing one
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "answer ${question.id} failed", e)
            null
        }
        return text?.let { VehicleAnswer.Text(it) } ?: VehicleAnswer.NoData
    }

    /**
     * The read runs in a job of its own on the caller's dispatcher: a binder or provider call cannot
     * be interrupted, and as a child it would keep the driver waiting past the limit.
     */
    private suspend fun readInTime(question: VehicleQuestion, language: VoiceLanguage): String? {
        val reading = CoroutineScope(currentCoroutineContext().minusKey(Job) + SupervisorJob()).async { Said(read(question, language)) }
        val said = try {
            withTimeoutOrNull(ANSWER_TIMEOUT_MS) { reading.await() }
        } finally {
            reading.cancel()
        }
        if (said == null) Log.w(TAG, "answer ${question.id}: no reading within $ANSWER_TIMEOUT_MS ms")
        return said?.text
    }

    /** Tells a finished read without a value from a timeout. */
    private class Said(val text: String?)

    private suspend fun read(q: VehicleQuestion, language: VoiceLanguage): String? {
        if (q.isHistory) return history.answer(q, language)
        if (q.isTrip) return q.answer(null, null, language, gate.lastTrip())
        val live = gate.freshSnapshot()
        val uk = language == VoiceLanguage.UK
        val own = if (uk || language == VoiceLanguage.PL) recorded(q, uk) ?: live?.let { fromLive(q, it, uk) } else null
        return own ?: live?.let { q.answer(it, gate.rangeKm(), language) }
    }

    /** Questions that do not need the live snapshot: each source keeps its own freshness. */
    private suspend fun recorded(q: VehicleQuestion, uk: Boolean): String? = when (q) {
        VehicleQuestion.TIME_NOW, VehicleQuestion.DATE_TODAY -> RouteAnswers.clock(q, clock(), zone(), uk)
        VehicleQuestion.NAV_ETA, VehicleQuestion.NAV_NEXT, VehicleQuestion.NAV_LIMIT ->
            clock().let { now -> RouteAnswers.nav(q, drive.nav(now), now, zone(), uk) }
        VehicleQuestion.NOW_PLAYING -> RouteAnswers.playing(drive.playing(), uk)
        VehicleQuestion.FAULTS -> ServiceAnswers.faults(car.service(), car.lastScanCodes(), uk)
        VehicleQuestion.SERVICE_DUE -> ServiceAnswers.service(car.service(), uk)
        VehicleQuestion.AIR_QUALITY -> ServiceAnswers.air(car.air(), uk)
        VehicleQuestion.BATTERY_HEALTH -> EnergyAnswers.health(car.sohPercent(), uk)
        VehicleQuestion.CONSUMPTION_AVG -> electric { EnergyAnswers.consumption(drive.consumptionAvg(), average = true, uk) }
        VehicleQuestion.CAR_REPORT -> CarReport.say(gate.freshSnapshot(), gate.rangeKm(), car.service(), uk)
        else -> null
    }

    private suspend fun fromLive(q: VehicleQuestion, d: DiParsData, uk: Boolean): String? = when (q) {
        VehicleQuestion.SEATS_STATE -> SeatAnswers.seats(car.seats(d), uk)
        VehicleQuestion.WHEEL_HEAT_STATE -> SeatAnswers.wheelHeat(car.wheelHeat(), uk)
        VehicleQuestion.DRIVE_MODE -> DrivingAnswers.driveMode(car.driveModeTarget(), d, uk)
        VehicleQuestion.CHARGE_POWER -> EnergyAnswers.chargePower(d, uk)
        VehicleQuestion.CHARGE_TIME -> EnergyAnswers.chargeTime(d, drive.capacityKwh(), uk)
        VehicleQuestion.CONSUMPTION_NOW -> electric { EnergyAnswers.consumption(drive.consumptionNow(), average = false, uk) }
        VehicleQuestion.TRIP_NOW -> drive.trip()
            ?.let { if (drive.electricOnly()) it else it.copy(kwh = null) }
            .let { EnergyAnswers.trip(it, clock(), uk) }
        VehicleQuestion.CAN_REACH -> RouteAnswers.canReach(drive.nav(clock()), reach(d), !drive.electricOnly(), uk)
        else -> null
    }

    /** How far the car goes, km: a hybrid needs both of its ranges, half of them would answer "no" wrongly. */
    private fun reach(d: DiParsData): Double? {
        if (drive.electricOnly()) return gate.rangeKm()
        val fuel = d.fuelRangeKm ?: return null
        return d.evRangeKm?.let { (fuel + it).toDouble() }
    }

    private inline fun electric(say: () -> String?): String? = if (drive.electricOnly()) say() else null

    private companion object {
        const val TAG = "VehicleAnswers"
        const val ANSWER_TIMEOUT_MS = 4_000L
    }
}
