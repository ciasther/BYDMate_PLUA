package com.bydmate.app.voice.answers

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VehicleQuestion

/** Climate and lights from the live snapshot. */
internal object ComfortAnswers {

    fun answer(q: VehicleQuestion, d: DiParsData, uk: Boolean): String? = when (q) {
        VehicleQuestion.CLIMATE_STATE -> climate(d, uk)
        VehicleQuestion.FAN_LEVEL -> fan(d, uk)
        VehicleQuestion.LIGHTS_STATE -> lights(d, uk)
        else -> null
    }

    private fun off(uk: Boolean) = if (uk) "Клімат вимкнено." else "Klima jest wyłączona."

    private fun climate(d: DiParsData, uk: Boolean): String? = when (d.acStatus) {
        0 -> off(uk)
        1 -> {
            val parts = climateParts(d, uk)
            val head = if (uk) "Клімат працює" else "Klima działa"
            if (parts.isEmpty()) "$head." else "$head: ${parts.joinToString(", ")}."
        }
        else -> null
    }

    private fun climateParts(d: DiParsData, uk: Boolean): List<String> = listOfNotNull(
        d.acTemp?.takeIf { it > 0 }?.let { AnswerWords.degrees(it, uk) },
        d.fanLevel?.takeIf { it in FAN }?.let { if (uk) "обдув $it" else "nawiew $it" },
        if (d.acCtrlMode == 0) (if (uk) "автоматичний режим" else "tryb automatyczny") else null,
        circulation(d.acCirc, uk),
    )

    private fun circulation(mode: Int?, uk: Boolean): String? = when (mode) {
        1 -> if (uk) "рециркуляція" else "obieg wewnętrzny"
        0 -> if (uk) "повітря ззовні" else "powietrze z zewnątrz"
        else -> null
    }

    private fun fan(d: DiParsData, uk: Boolean): String? {
        if (d.acStatus == 0) return off(uk)
        val level = d.fanLevel?.takeIf { it in FAN } ?: return null
        val direction = direction(d.acWindMode, uk)?.let { ", $it" }.orEmpty()
        return (if (uk) "Обдув на рівні $level" else "Nawiew na poziomie $level") + "$direction."
    }

    private fun direction(mode: Int?, uk: Boolean): String? = when (mode) {
        1 -> if (uk) "в обличчя" else "na twarz"
        2 -> if (uk) "в обличчя і на ноги" else "na twarz i nogi"
        3 -> if (uk) "на ноги" else "na nogi"
        4 -> if (uk) "на ноги і скло" else "na nogi i szybę"
        5 -> if (uk) "на скло" else "na szybę"
        else -> null
    }

    private fun flag(value: Int?): Boolean? = value?.let { it == 1 }

    private fun lights(d: DiParsData, uk: Boolean): String? {
        val drl = when (d.drl) {
            1 -> true
            2 -> false
            else -> null
        }
        val required = listOf(
            AnswerItem("światła mijania", "ближнє світло", uk, flag(d.lightLow)),
            AnswerItem("światła drogowe", "дальнє світло", uk, flag(d.lightHigh)),
            AnswerItem("światła postojowe", "габарити", uk, flag(d.lightSide)),
        )
        val optional = listOf(
            AnswerItem("światła dzienne", "денні вогні", uk, drl),
            AnswerItem("światła awaryjne", "аварійка", uk, d.turnSignal?.let { it == HAZARD }),
        ).filter { it.on != null }
        return AnswerLists.onOff(
            required + optional,
            if (uk) "Увімкнено" else "Włączone",
            if (uk) "Світло вимкнено." else "Światła są wyłączone.",
            uk,
        )
    }

    private val FAN = 1..7

    /** The turn-signal mask while the hazard lights run. */
    private const val HAZARD = 6
}
