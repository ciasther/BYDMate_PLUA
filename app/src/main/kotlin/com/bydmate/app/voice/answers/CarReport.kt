package com.bydmate.app.voice.answers

import com.bydmate.app.data.carstatus.CarServiceStatus
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.domain.BatteryThresholds
import com.bydmate.app.voice.VehicleQuestion
import kotlin.math.roundToInt

/** The short spoken overview of the car: the most important sentences first, at most [MAX_SENTENCES]. */
internal object CarReport {

    fun say(d: DiParsData?, rangeKm: Double?, status: CarServiceStatus?, uk: Boolean): String? = listOfNotNull(
        d?.let { battery(it, rangeKm, uk) },
        d?.let { TireAnswers.report(it, uk) },
        d?.let { openOrUnlocked(it, uk) },
        ServiceAnswers.faults(status, null, uk),
        ServiceAnswers.serviceSoon(status, uk),
        d?.voltage12v?.takeIf { it < BatteryThresholds.V12_WARN }?.let { DrivingAnswers.voltage(it, uk) },
    ).take(MAX_SENTENCES).takeIf { it.isNotEmpty() }?.joinToString(" ")

    private fun battery(d: DiParsData, rangeKm: Double?, uk: Boolean): String? {
        val soc = d.soc?.takeIf { it in 1..100 }?.let { AnswerWords.percent(it, uk) }
        val km = rangeKm?.takeIf { it.isFinite() && it > 0 }?.roundToInt()?.let { AnswerWords.km(it, uk) }
        val parts = listOfNotNull(
            soc?.let { if (uk) "заряд $it" else "bateria $it" },
            km?.let { if (uk) "запас ходу $it" else "zasięg $it" },
        )
        return parts.takeIf { it.isNotEmpty() }?.let { AnswerLists.capitalized(it.joinToString(", ")) + "." }
    }

    /** An open part matters more than the lock; a locked car is not news. */
    private fun openOrUnlocked(d: DiParsData, uk: Boolean): String? = OpeningAnswers.openParts(d, uk)
        ?: OpeningAnswers.answer(VehicleQuestion.LOCKED, d, uk)?.takeIf { d.lockFL == UNLOCKED }

    private const val UNLOCKED = 1
    private const val MAX_SENTENCES = 5
}
