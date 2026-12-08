package com.bydmate.app.voice

import android.util.Log
import com.bydmate.app.data.local.dao.ChargeDao
import com.bydmate.app.data.local.dao.TripDao
import com.bydmate.app.data.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the trip and charge history for the history questions and says the answer; never throws except on cancellation. */
@Singleton
class VoiceHistory @Inject constructor(
    private val trips: TripDao,
    private val charges: ChargeDao,
    private val settings: SettingsRepository,
) {
    internal var clock: () -> Long = System::currentTimeMillis
    internal var zone: () -> ZoneId = { ZoneId.systemDefault() }

    suspend fun answer(question: VehicleQuestion, language: VoiceLanguage): String = runCatching { read(question, language) }
        .onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "history answer failed", it)
        }
        .getOrElse { VehicleQuestionHistory.noData(language) }

    private suspend fun read(question: VehicleQuestion, language: VoiceLanguage): String {
        val now = clock()
        val zoneId = zone()
        val from = VehicleQuestionHistory.periodStart(question, now, zoneId)
        val currency = settings.getCurrency().symbol
        if (question in TRIP_QUESTIONS) {
            val s = trips.getPeriodSummary(from, now)
            return VehicleQuestionHistory.tripAnswer(question, TripTotals(s.totalKm, s.totalKwh, s.totalCost, s.tripCount), currency, language)
        }
        val monthQuestion = question == VehicleQuestion.CHARGE_COST_MONTH
        val last = if (monthQuestion) null else lastCharge(now)
        val month = if (monthQuestion) charges.getPeriodSummary(from, now).totalCost else 0.0
        val daysAgo = last?.let { VehicleQuestionHistory.daysBetween(it.startTs, now, zoneId) }
        return VehicleQuestionHistory.chargeAnswer(question, last, Money(month, currency), daysAgo, language)
    }

    private suspend fun lastCharge(now: Long): ChargeFacts? =
        charges.getByDateRange(0L, now).first().firstOrNull { it.status == "COMPLETED" }
            ?.let { ChargeFacts(it.startTs, it.kwhCharged, it.cost) }

    private companion object {
        const val TAG = "VoiceHistory"
        val TRIP_QUESTIONS = setOf(
            VehicleQuestion.DISTANCE_TODAY, VehicleQuestion.DISTANCE_WEEK, VehicleQuestion.DISTANCE_MONTH,
            VehicleQuestion.TRIP_COST_MONTH,
        )
    }
}
