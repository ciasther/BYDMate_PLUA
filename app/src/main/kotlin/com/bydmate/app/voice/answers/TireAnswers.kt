package com.bydmate.app.voice.answers

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VehicleQuestionStatus

/** Tire pressure (kPa, said as bar) and temperature, all at once or one wheel. */
internal object TireAnswers {

    private class Wheel(val pl: String, val ukrainian: String, kpa: Int?, temp: Int?) {
        val kpa: Int? = kpa?.takeIf { it > 0 }
        val temp: Int? = temp?.takeIf { it in TEMP }
        val bar: String? get() = kpa?.let { VehicleQuestionStatus.decimal(it / KPA_PER_BAR) }
        fun name(uk: Boolean) = if (uk) ukrainian else pl
    }

    fun answer(q: VehicleQuestion, d: DiParsData, uk: Boolean): String? {
        val w = wheels(d)
        return when (q) {
            VehicleQuestion.TIRE_PRESSURE ->
                list(w, if (uk) "Тиск у шинах" else "Ciśnienie w oponach", if (uk) "бара" else "bara", uk) { it.bar }
            VehicleQuestion.TIRE_TEMP -> temps(w, uk)
            VehicleQuestion.TIRE_FL -> one(w[0], uk)
            VehicleQuestion.TIRE_FR -> one(w[1], uk)
            VehicleQuestion.TIRE_RL -> one(w[2], uk)
            VehicleQuestion.TIRE_RR -> one(w[3], uk)
            else -> null
        }
    }

    /** Low wheels by name, "all fine" only when all four are read and in range, otherwise null. */
    fun report(d: DiParsData, uk: Boolean): String? {
        val w = wheels(d)
        val low = w.filter { (it.kpa ?: Int.MAX_VALUE) < LOW_KPA }
        return when {
            low.isNotEmpty() -> low.joinToString(
                ", ", if (uk) "Низький тиск у шинах: " else "Za niskie ciśnienie w oponach: ", if (uk) " бара." else " bara.",
            ) { "${it.name(uk)} ${it.bar}" }
            w.any { it.kpa == null } -> null
            else -> if (uk) "Тиск у шинах у нормі." else "Ciśnienie w oponach jest w porządku."
        }
    }

    private fun wheels(d: DiParsData) = listOf(
        Wheel("lewa przednia", "ліва передня", d.tirePressFL, d.tyreTempFL),
        Wheel("prawa przednia", "права передня", d.tirePressFR, d.tyreTempFR),
        Wheel("lewa tylna", "ліва задня", d.tirePressRL, d.tyreTempRL),
        Wheel("prawa tylna", "права задня", d.tirePressRR, d.tyreTempRR),
    )

    private fun temps(w: List<Wheel>, uk: Boolean): String? {
        val last = w.lastOrNull { it.temp != null }?.temp ?: return null
        val unit = AnswerWords.degrees(last, uk).substringAfterLast(' ')
        val minus = if (uk) "мінус" else "minus"
        return list(w, if (uk) "Температура шин" else "Temperatura opon", unit, uk) { wheel ->
            wheel.temp?.let { if (it < 0) "$minus ${-it}" else "$it" }
        }
    }

    private fun list(w: List<Wheel>, head: String, unit: String, uk: Boolean, value: (Wheel) -> String?): String? {
        val (known, missing) = w.partition { value(it) != null }
        if (known.isEmpty()) return null
        val said = known.joinToString(", ", "$head: ", " $unit.") { "${it.name(uk)} ${value(it)}" }
        return listOfNotNull(said, AnswerLists.missing(missing.map { it.name(uk) }, uk)).joinToString(" ")
    }

    private fun one(w: Wheel, uk: Boolean): String? {
        val parts = listOfNotNull(
            w.bar?.let { if (uk) "$it бара" else "$it bara" },
            w.temp?.let { AnswerWords.degrees(it, uk) },
        )
        if (parts.isEmpty()) return null
        val head = AnswerLists.capitalized(w.name(uk)) + if (uk) " шина: " else " opona: "
        val low = when {
            (w.kpa ?: LOW_KPA) >= LOW_KPA -> ""
            uk -> " Тиск занизький."
            else -> " Ciśnienie jest za niskie."
        }
        return head + parts.joinToString(", ") + "." + low
    }

    /** The low-pressure limit the agent warns at too. */
    private const val LOW_KPA = 210
    private const val KPA_PER_BAR = 100.0
    private val TEMP = -50..150
}
