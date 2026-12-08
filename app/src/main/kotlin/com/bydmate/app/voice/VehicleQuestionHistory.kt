package com.bydmate.app.voice

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

/** What the history questions read: trip totals of a period and the newest finished charge. */
internal data class TripTotals(val km: Double, val kwh: Double, val cost: Double, val count: Int)

internal data class Money(val amount: Double, val currency: String)

internal data class ChargeFacts(val startTs: Long, val kwh: Double?, val cost: Double?)

/** Answers of the history questions, Polish and Ukrainian only. A value the data lacks is never made up. */
internal object VehicleQuestionHistory {

    fun periodStart(q: VehicleQuestion, nowMs: Long, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val first = when (q) {
            VehicleQuestion.DISTANCE_WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            VehicleQuestion.DISTANCE_MONTH, VehicleQuestion.TRIP_COST_MONTH, VehicleQuestion.CHARGE_COST_MONTH ->
                today.withDayOfMonth(1)
            else -> today
        }
        return first.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun noData(language: VoiceLanguage): String = if (language == VoiceLanguage.UK) "Немає даних." else "Nie mam danych."

    fun tripAnswer(q: VehicleQuestion, t: TripTotals, currency: String, language: VoiceLanguage): String {
        val uk = language == VoiceLanguage.UK
        if (t.count <= 0 || !t.km.isFinite() || t.km <= 0.0) return noData(language)
        return when (q) {
            VehicleQuestion.TRIP_COST_MONTH -> money(t.cost, currency)?.let {
                if (uk) "Цього місяця поїздки коштували $it." else "W tym miesiącu przejazdy kosztowały $it."
            } ?: noData(language)
            else -> distance(q, t, uk)
        }
    }

    private fun distance(q: VehicleQuestion, t: TripTotals, uk: Boolean): String {
        val per100 = t.kwh.takeIf { it.isFinite() && it > 0.0 }?.let { VehicleQuestionStatus.decimal(it / t.km * 100) }
        val head = distanceHead(q, kmText(t.km, uk), uk)
        val tail = per100?.let { if (uk) ", витрата $it кіловат-години на 100 кілометрів" else ", zużycie $it kilowatogodziny na 100 kilometrów" }
        return "$head${tail.orEmpty()}."
    }

    private fun kmText(totalKm: Double, uk: Boolean): String {
        val km = totalKm.roundToInt()
        return when {
            km == 0 -> VehicleQuestionStatus.decimal(totalKm) + if (uk) " кілометра" else " kilometra"
            uk -> "$km ${VehicleQuestion.plural(km, "кілометр", "кілометри", "кілометрів")}"
            else -> "$km ${VehicleQuestion.plPlural(km, "kilometr", "kilometry", "kilometrów")}"
        }
    }

    private fun distanceHead(q: VehicleQuestion, kmText: String, uk: Boolean): String = when {
        uk -> when (q) {
            VehicleQuestion.DISTANCE_TODAY -> "Сьогодні"
            VehicleQuestion.DISTANCE_WEEK -> "Цього тижня"
            else -> "Цього місяця"
        } + " ви проїхали $kmText"
        else -> when (q) {
            VehicleQuestion.DISTANCE_TODAY -> "Dziś"
            VehicleQuestion.DISTANCE_WEEK -> "W tym tygodniu"
            else -> "W tym miesiącu"
        } + " przejechałeś $kmText"
    }

    fun chargeAnswer(q: VehicleQuestion, last: ChargeFacts?, month: Money, daysAgo: Long?, language: VoiceLanguage): String {
        val uk = language == VoiceLanguage.UK
        val text = when (q) {
            VehicleQuestion.CHARGE_COST_MONTH -> monthCostText(month, uk)
            VehicleQuestion.LAST_CHARGE_COST -> last?.cost?.let { money(it, month.currency) }?.let {
                if (uk) "Останнє заряджання коштувало $it." else "Ostatnie ładowanie kosztowało $it."
            }
            VehicleQuestion.LAST_CHARGE_KWH -> lastKwhText(last, uk)
            VehicleQuestion.LAST_CHARGE_WHEN -> daysAgo?.let { ago(it, uk) }
            else -> null
        }
        return text ?: noData(language)
    }

    private fun monthCostText(month: Money, uk: Boolean): String? = money(month.amount, month.currency)?.let {
        if (uk) "Цього місяця на заряджання ви витратили $it." else "W tym miesiącu na ładowanie wydałeś $it."
    }

    private fun lastKwhText(last: ChargeFacts?, uk: Boolean): String? =
        last?.kwh?.takeIf { it.isFinite() && it > 0.0 }?.let {
            val v = VehicleQuestionStatus.decimal(it)
            if (uk) "Під час останнього заряджання додано $v кіловат-години." else "W ostatnim ładowaniu weszło $v kilowatogodziny."
        }

    fun daysBetween(startTs: Long, nowMs: Long, zone: ZoneId): Long = ChronoUnit.DAYS.between(
        Instant.ofEpochMilli(startTs).atZone(zone).toLocalDate(),
        Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate(),
    )
}

private fun money(v: Double, currency: String): String? =
    v.takeIf { it.isFinite() && it > 0.0 }?.let { String.format(Locale.ROOT, "%.2f", it).replace('.', ',') + " $currency" }

private fun ago(total: Long, uk: Boolean): String? {
    if (total < 0) return null
    return when {
        total == 0L -> if (uk) "Востаннє ви заряджалися сьогодні." else "Ostatnio ładowałeś dzisiaj."
        total == 1L -> if (uk) "Востаннє ви заряджалися вчора." else "Ostatnio ładowałeś wczoraj."
        uk -> "Востаннє ви заряджалися $total ${VehicleQuestion.plural(total.toInt(), "день", "дні", "днів")} тому."
        else -> "Ostatnio ładowałeś $total dni temu."
    }
}
