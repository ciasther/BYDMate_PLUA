package com.bydmate.app.voice.answers

import com.bydmate.app.navdata.NavGuidanceHub
import com.bydmate.app.navdata.NavManeuverCodes
import com.bydmate.app.voice.VehicleQuestion
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** What plays now; both fields null when no session is playing. */
data class NowPlaying(val title: String?, val artist: String?)

/** Active route guidance, the playing track and the system clock. */
internal object RouteAnswers {

    fun nav(q: VehicleQuestion, s: NavGuidanceHub.Snapshot, now: Long, zone: ZoneId, uk: Boolean): String? = when {
        !s.active -> null
        q == VehicleQuestion.NAV_ETA -> eta(s, now, zone, uk)
        q == VehicleQuestion.NAV_NEXT -> next(s, uk)
        q == VehicleQuestion.NAV_LIMIT && s.speedLimit > 0 ->
            if (uk) "Обмеження швидкості: ${AnswerWords.km(s.speedLimit, true)} на годину."
            else "Ograniczenie prędkości: ${AnswerWords.km(s.speedLimit, false)} na godzinę."
        else -> null
    }

    /** Whether [rangeKm] covers the rest of the guided route; both figures are said, the driver judges. */
    fun canReach(s: NavGuidanceHub.Snapshot, rangeKm: Double?, hybrid: Boolean, uk: Boolean): String? {
        val range = rangeKm?.takeIf { it.isFinite() && it >= 0 } ?: return null
        val rangeSaid = AnswerWords.km(range.roundToInt(), uk)
        val km = s.totalDistMeters / M_PER_KM.toDouble()
        val figures = pick(TO_GO, uk) + meters(s.totalDistMeters, uk) + pick(RANGE, uk) + rangeSaid + "."
        val spare = range - km
        return when {
            !s.active -> pick(NO_ROUTE, uk) + rangeSaid + "."
            km <= 0 -> pick(NO_DISTANCE, uk) + rangeSaid + "."
            spare < 0 -> pick(if (hybrid) SHORT_HYBRID else SHORT, uk) + figures
            spare < maxOf(km * SPARE_SHARE, SPARE_KM) -> pick(TIGHT, uk) + figures + pick(if (hybrid) TOP_UP_HYBRID else TOP_UP, uk)
            else -> pick(ENOUGH, uk) + AnswerLists.capitalized(figures)
        }
    }

    private fun pick(text: Pair<String, String>, uk: Boolean): String = if (uk) text.second else text.first

    private fun eta(s: NavGuidanceHub.Snapshot, now: Long, zone: ZoneId, uk: Boolean): String? {
        val minutes = s.etaSeconds.takeIf { it > 0 }?.let { (it / SEC_PER_MIN).roundToInt().coerceAtLeast(1) }
        val parts = listOfNotNull(
            minutes?.let { AnswerTime.duration(it, uk) },
            s.totalDistMeters.takeIf { it > 0 }?.let { meters(it, uk) },
        )
        if (parts.isEmpty()) return null
        val arrival = minutes?.let { AnswerTime.clock(now + s.etaSeconds * MS_PER_SEC, zone) }
            ?.let { if (uk) " Прибуття о $it." else " Na miejscu o $it." }.orEmpty()
        return (if (uk) "До мети: " else "Do celu: ") + parts.joinToString(", ") + "." + arrival
    }

    private fun next(s: NavGuidanceHub.Snapshot, uk: Boolean): String? {
        val maneuver = maneuver(s.maneuverGaode, uk) ?: return null
        if (s.distanceMeters <= 0) return AnswerLists.capitalized(maneuver) + "."
        return (if (uk) "Через " else "Za ") + meters(s.distanceMeters, uk) + " " + maneuver + "."
    }

    private fun meters(m: Int, uk: Boolean): String =
        if (m < M_PER_KM) AnswerWords.meters(m, uk) else AnswerWords.distance(m / M_PER_KM.toDouble(), uk)

    private fun maneuver(code: Int, uk: Boolean): String? {
        val exit = code - NavManeuverCodes.GAODE_ROUNDABOUT_EXIT
        if (exit in EXITS) return if (uk) "на кільці $exit-й з'їзд" else "na rondzie zjazd numer $exit"
        return MANEUVERS[code]?.let { if (uk) it.second else it.first }
    }

    fun playing(track: NowPlaying?, uk: Boolean): String? {
        track ?: return null
        val said = listOfNotNull(track.artist, track.title).filter { it.isNotBlank() }
        return when {
            said.isNotEmpty() -> (if (uk) "Зараз грає: " else "Teraz gra: ") + said.joinToString(", ") + "."
            uk -> "Зараз нічого не грає."
            else -> "Teraz nic nie gra."
        }
    }

    fun clock(q: VehicleQuestion, now: Long, zone: ZoneId, uk: Boolean): String? = when (q) {
        VehicleQuestion.TIME_NOW -> (if (uk) "Зараз " else "Jest ") + AnswerTime.clock(now, zone) + "."
        VehicleQuestion.DATE_TODAY -> {
            val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val week = (if (uk) WEEK_UK else WEEK_PL)[day.dayOfWeek.value - 1]
            val month = (if (uk) MONTHS_UK else MONTHS_PL)[day.monthValue - 1]
            (if (uk) "Сьогодні" else "Dziś") + " $week, ${day.dayOfMonth} $month."
        }
        else -> null
    }

    private const val SEC_PER_MIN = 60.0
    private const val MS_PER_SEC = 1000L
    private const val M_PER_KM = 1000
    private val EXITS = 1..10

    /** The range left at the destination that makes a plain "yes": this share of the way and this many km. */
    private const val SPARE_SHARE = 0.15
    private const val SPARE_KM = 10.0
    private val NO_ROUTE = "Nawigacja teraz nie prowadzi. Zasięg to " to "Навігація зараз не веде. Запас ходу "
    private val NO_DISTANCE =
        "Nawigacja nie podaje odległości do celu. Zasięg to " to "Навігація не показує відстань до мети. Запас ходу "
    private val TO_GO = "do celu " to "до мети "
    private val RANGE = ", zasięg " to ", запас ходу "
    private val ENOUGH = "Tak. " to "Так. "
    private val TIGHT = "Na styk: " to "Впритул: "
    private val TOP_UP = " Lepiej doładować po drodze." to " Краще підзарядитися дорогою."
    private val TOP_UP_HYBRID = " Lepiej zatankować albo doładować po drodze." to " Краще заправитися або підзарядитися дорогою."
    private val SHORT = "Nie na tym ładowaniu: " to "На цьому заряді ні: "
    private val SHORT_HYBRID = "Nie bez tankowania albo ładowania: " to "Без заправки чи заряджання ні: "

    private val MANEUVERS = mapOf(
        NavManeuverCodes.GAODE_LEFT to ("skręć w lewo" to "поверніть ліворуч"),
        NavManeuverCodes.GAODE_RIGHT to ("skręć w prawo" to "поверніть праворуч"),
        NavManeuverCodes.GAODE_SLIGHT_LEFT to ("trzymaj się lewej" to "тримайтеся лівіше"),
        NavManeuverCodes.GAODE_SLIGHT_RIGHT to ("trzymaj się prawej" to "тримайтеся правіше"),
        NavManeuverCodes.GAODE_HARD_LEFT to ("skręć ostro w lewo" to "круто поверніть ліворуч"),
        NavManeuverCodes.GAODE_HARD_RIGHT to ("skręć ostro w prawo" to "круто поверніть праворуч"),
        NavManeuverCodes.GAODE_UTURN to ("zawróć" to "розверніться"),
        NavManeuverCodes.GAODE_UTURN_RIGHT to ("zawróć w prawo" to "розверніться праворуч"),
        NavManeuverCodes.GAODE_STRAIGHT to ("jedź prosto" to "їдьте прямо"),
        NavManeuverCodes.GAODE_ROUNDABOUT_ENTER to ("wjedź na rondo" to "в'їдьте на кільце"),
        NavManeuverCodes.GAODE_ROUNDABOUT_EXIT to ("zjedź z ronda" to "з'їдьте з кільця"),
        NavManeuverCodes.GAODE_WAYPOINT to ("punkt pośredni" to "проміжна точка"),
        NavManeuverCodes.GAODE_FERRY to ("wjazd na prom" to "в'їзд на пором"),
        NavManeuverCodes.GAODE_TOLL to ("punkt opłat" to "пункт оплати"),
        NavManeuverCodes.GAODE_TUNNEL to ("tunel" to "тунель"),
        NavManeuverCodes.GAODE_ARRIVE to ("cel podróży" to "місце призначення"),
    )
    private val WEEK_PL = listOf("poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota", "niedziela")
    private val WEEK_UK = listOf("понеділок", "вівторок", "середа", "четвер", "п'ятниця", "субота", "неділя")
    private val MONTHS_PL = listOf(
        "stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca",
        "lipca", "sierpnia", "września", "października", "listopada", "grudnia",
    )
    private val MONTHS_UK = listOf(
        "січня", "лютого", "березня", "квітня", "травня", "червня",
        "липня", "серпня", "вересня", "жовтня", "листопада", "грудня",
    )
}
