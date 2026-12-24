package com.bydmate.app.voice.answers

import com.bydmate.app.data.charging.AutoserviceChargingDetector
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.telegram.LiveTrip
import com.bydmate.app.data.telegram.TelegramReportBuilder
import com.bydmate.app.domain.calculator.RangeCalculator
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VehicleQuestionStatus
import com.bydmate.app.voice.VoiceLanguage
import kotlin.math.roundToInt

/** Charging power and time, battery health, consumption and the trip under way. */
internal object EnergyAnswers {

    /** The battery power (+ draw, - charge) turned to charging watts; null unless the car charges. */
    private fun chargingWatts(d: DiParsData): Double? = d.batteryPowerW
        ?.takeIf { d.chargingStatus == CHARGING && it.isFinite() }
        ?.let { -it }
        ?.takeIf { it >= MIN_CHARGE_W }

    fun chargePower(d: DiParsData, uk: Boolean): String? {
        if (d.chargingStatus != CHARGING) return notCharging(d, uk)
        val kw = chargingWatts(d)?.let { VehicleQuestionStatus.decimal(it / W_PER_KW) } ?: return null
        return if (uk) "Заряджання потужністю $kw кіловата." else "Ładowanie z mocą $kw kilowata."
    }

    /** To a full battery: the car reports no charge target. Charging slows near the end, hence "about". */
    fun chargeTime(d: DiParsData, capacityKwh: Double?, uk: Boolean): String? {
        if (d.chargingStatus != CHARGING) return notCharging(d, uk)
        val soc = d.soc?.takeIf { it in 1..FULL } ?: return null
        if (soc == FULL) return if (uk) "Батарея заряджена повністю." else "Bateria jest naładowana do pełna."
        val capacity = capacityKwh?.takeIf { it in RangeCalculator.CAPACITY_SANE_KWH } ?: return null
        val watts = chargingWatts(d) ?: return null
        val minutes = (FULL - soc) / FULL.toDouble() * capacity * W_PER_KW / watts * MIN_PER_HOUR
        val said = AnswerTime.about(roundMinutes(minutes), uk)
        return if (uk) "До повного заряду залишилося $said." else "Do pełna zostało $said."
    }

    private fun notCharging(d: DiParsData, uk: Boolean): String? =
        VehicleQuestionStatus.answer(VehicleQuestion.CHARGING, d, if (uk) VoiceLanguage.UK else VoiceLanguage.PL)

    /** An estimate is not given to the minute: steps of 5 above half an hour. */
    private fun roundMinutes(minutes: Double): Int =
        if (minutes < ROUND_FROM_MIN) minutes.roundToInt().coerceAtLeast(1)
        else (minutes / ROUND_STEP_MIN).roundToInt() * ROUND_STEP_MIN

    fun health(sohPercent: Double?, uk: Boolean): String? {
        val soh = sohPercent?.takeIf { it in AutoserviceChargingDetector.SOH_SANITY_MIN..FULL.toDouble() } ?: return null
        val said = AnswerWords.percent(soh.roundToInt(), uk)
        return if (uk) "Стан здоров’я батареї: $said." else "Kondycja baterii: $said."
    }

    /** [average] is the long-run figure; the other is the widget's number: this trip, or the last one when parked. */
    fun consumption(kwhPer100: Double?, average: Boolean, uk: Boolean): String? {
        val said = AnswerWords.perHundred(kwhPer100.real() ?: return null, uk)
        return when {
            uk -> if (average) "Середня витрата $said." else "Витрата: $said."
            average -> "Średnie zużycie: $said."
            else -> "Zużycie: $said."
        }
    }

    fun trip(t: LiveTrip?, nowMs: Long, uk: Boolean): String? {
        if (t == null || !t.km.isFinite() || t.km < TelegramReportBuilder.MIN_LIVE_TRIP_KM) return null
        val minutes = ((nowMs - t.startedAtMs) / MS_PER_MIN).toInt()
        val perHundred = t.kwh.real()
            ?.takeIf { t.km >= TelegramReportBuilder.MIN_LIVE_CONSUMPTION_KM }
            ?.let { AnswerWords.perHundred(it / t.km * FULL, uk) }
        val parts = listOfNotNull(
            AnswerWords.distance(t.km, uk),
            if (minutes > 0) AnswerTime.duration(minutes, uk) else null,
            perHundred?.let { if (uk) "витрата $it" else "zużycie $it" },
        )
        return (if (uk) "Ця поїздка: " else "Ta trasa: ") + parts.joinToString(", ") + "."
    }

    private fun Double?.real(): Double? = this?.takeIf { it.isFinite() && it > 0 }

    private const val CHARGING = 2
    private const val FULL = 100
    private const val W_PER_KW = 1000.0
    private const val MIN_CHARGE_W = 100.0
    private const val MIN_PER_HOUR = 60
    private const val MS_PER_MIN = 60_000L
    private const val ROUND_FROM_MIN = 30
    private const val ROUND_STEP_MIN = 5
}
