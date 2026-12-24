package com.bydmate.app.voice.answers

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VehicleQuestion

/** Front seat comfort levels: 0 = off, 1..5 = on, null = no reading. */
data class SeatLevels(val heatDriver: Int?, val ventDriver: Int?, val heatPassenger: Int?, val ventPassenger: Int?)

/** Seat heating and ventilation, the heated wheel and the seat belts. */
internal object SeatAnswers {

    fun seats(s: SeatLevels, uk: Boolean): String? = AnswerLists.onOff(
        listOf(
            item("grzanie fotela kierowcy", "підігрів сидіння водія", s.heatDriver, uk),
            item("grzanie fotela pasażera", "підігрів сидіння пасажира", s.heatPassenger, uk),
            item("wentylacja fotela kierowcy", "вентиляція сидіння водія", s.ventDriver, uk),
            item("wentylacja fotela pasażera", "вентиляція сидіння пасажира", s.ventPassenger, uk),
        ),
        if (uk) "Увімкнено" else "Włączone",
        if (uk) "Підігрів і вентиляцію сидінь не ввімкнено." else "Grzanie i wentylacja foteli nie są włączone.",
        uk,
    )

    private fun item(pl: String, ukrainian: String, level: Int?, uk: Boolean): AnswerItem {
        val known = level?.takeIf { it in 0..MAX_LEVEL }
        val said = if (known != null && known > 0) " $known" else ""
        return AnswerItem(pl + said, ukrainian + said, uk, known?.let { it > 0 })
    }

    /** Steering wheel heater state: 2 = on, 1 = off; 0 (no heater) and 65535 (no link) answer nothing. */
    fun wheelHeat(state: Int?, uk: Boolean): String? = when (state) {
        2 -> if (uk) "Підігрів керма увімкнено." else "Grzanie kierownicy jest włączone."
        1 -> if (uk) "Підігрів керма вимкнено." else "Grzanie kierownicy jest wyłączone."
        else -> null
    }

    fun answer(q: VehicleQuestion, d: DiParsData, uk: Boolean): String? =
        if (q == VehicleQuestion.SEATBELTS) belts(d, uk) else null

    /** The driver and every seat known to be occupied; only what was read is said. */
    private fun belts(d: DiParsData, uk: Boolean): String? {
        fun seat(pl: String, ukrainian: String, belt: Int?, occupied: Boolean): AnswerItem? {
            val buckled = belt?.takeIf { occupied && it in 0..1 }?.let { it == 1 } ?: return null
            return AnswerItem(pl, ukrainian, uk, buckled)
        }
        val seats = listOfNotNull(
            seat("kierowca", "водій", d.seatbeltFL, true),
            seat("pasażer z przodu", "пасажир спереду", d.seatbeltFR, d.occupancyFR == OCCUPIED),
            seat("lewe miejsce z tyłu", "ліве місце ззаду", d.seatbeltRL, d.occupancyRL == OCCUPIED),
            seat("środkowe miejsce z tyłu", "середнє місце ззаду", d.seatbeltRM, d.occupancyRM == OCCUPIED),
            seat("prawe miejsce z tyłu", "праве місце ззаду", d.seatbeltRR, d.occupancyRR == OCCUPIED),
        )
        val open = seats.filter { it.on == false }
        return when {
            seats.isEmpty() -> null
            open.isNotEmpty() -> open.joinToString(", ", if (uk) "Не пристебнуто: " else "Niezapięte pasy: ", ".") { it.name }
            else -> seats.joinToString(", ", if (uk) "Пристебнуто: " else "Zapięte pasy: ", ".") { it.name }
        }
    }

    private const val MAX_LEVEL = 5
    private const val OCCUPIED = 2
}
