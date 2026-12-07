package com.bydmate.app.voice

import com.bydmate.app.data.local.entity.TripEntity
import kotlin.math.roundToInt

/** Answers of the last-trip questions, Polish and Ukrainian only. A field the trip lacks is skipped. */
internal object VehicleQuestionTrip {

    fun answer(q: VehicleQuestion, t: TripEntity?, language: VoiceLanguage): String? {
        if (t == null || (language != VoiceLanguage.PL && language != VoiceLanguage.UK)) return null
        val uk = language == VoiceLanguage.UK
        val parts = when (q) {
            VehicleQuestion.LAST_TRIP_DISTANCE -> listOfNotNull(distance(t, uk))
            VehicleQuestion.LAST_TRIP_CONSUMPTION -> consumption(t, uk)
            VehicleQuestion.LAST_TRIP_SUMMARY -> listOfNotNull(distance(t, uk)) + consumption(t, uk)
            else -> emptyList()
        }
        if (parts.isEmpty()) return null
        return (if (uk) "Остання поїздка: " else "Ostatnia podróż: ") + parts.joinToString(", ") + "."
    }

    private fun Double?.real(): Double? = this?.takeIf { it.isFinite() && it > 0 }

    private fun distance(t: TripEntity, uk: Boolean): String? {
        val exact = t.distanceKm.real() ?: return null
        val km = exact.roundToInt()
        if (km == 0) return shortDistance(exact, uk)
        return if (uk) {
            "$km ${VehicleQuestion.plural(km, "кілометр", "кілометри", "кілометрів")}"
        } else {
            "$km ${VehicleQuestion.plPlural(km, "kilometr", "kilometry", "kilometrów")}"
        }
    }

    private fun shortDistance(km: Double, uk: Boolean): String? {
        val spoken = VehicleQuestionStatus.decimal(km).takeIf { it != "0,0" } ?: return null
        return if (uk) "$spoken кілометра" else "$spoken kilometra"
    }

    private fun consumption(t: TripEntity, uk: Boolean): List<String> {
        val per100 = t.kwhPer100km.real()?.let { VehicleQuestionStatus.decimal(it) }
        val kwh = t.kwhConsumed.real()?.let { VehicleQuestionStatus.decimal(it) }
        val fuel = t.fuelLiters.real()?.let { VehicleQuestionStatus.decimal(it) }
        return if (uk) {
            listOfNotNull(
                per100?.let { "витрата $it кіловат-години на 100 кілометрів" },
                kwh?.let { "витрачено $it кіловат-години" },
                fuel?.let { "спалено $it літра пального" },
            )
        } else {
            listOfNotNull(
                per100?.let { "zużycie $it kilowatogodziny na 100 kilometrów" },
                kwh?.let { "zużyto $it kilowatogodziny" },
                fuel?.let { "spalono $it litra paliwa" },
            )
        }
    }
}
