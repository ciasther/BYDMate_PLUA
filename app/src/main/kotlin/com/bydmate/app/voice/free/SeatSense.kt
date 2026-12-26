package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget

/** Heating, airing and massage of the seats. */
internal object SeatSense {
    private const val FRONT_LEVELS = 5
    private const val REAR_LEVELS = 2
    private val ZONES = mapOf("zone.waist" to "腰部", "zone.shoulders" to "肩部", "zone.stretch" to "拉伸", "zone.wave" to "波浪", "zone.pulse" to "脉冲")
    private val OBJECTS = setOf("obj.seat", "obj.seats", "obj.body", "obj.all", "obj.heat", "obj.blow", "obj.fan")

    fun read(f: Frame): Sense? = when {
        "obj.massage" in f -> massage(f)
        f.any("obj.seat", "obj.seats", "obj.body") || bySide(f) -> seats(f)
        else -> null
    }

    /** "wyłącz to grzanie u pasażera": only a seat has a side. */
    private fun bySide(f: Frame): Boolean = f.places.isNotEmpty() && f.places.none { "at.all" in it } &&
        f.any("obj.heat", "obj.blow", "act.heat", "act.cool") && f.only("obj.heat", "obj.blow")

    /** The front seats of the clause, or the rear ones; without a side the driver's own. */
    private fun seatNames(f: Frame): List<String> {
        val several = "obj.seats" in f || "obj.all" in f || f.spared.any { "at.me" in it || "at.driver" in it }
        val named = if (f.places.isEmpty()) (if (several) listOf(Doors.DRIVER, Doors.PASSENGER) else listOf(Doors.DRIVER)) else f.places.flatMap { place ->
            when {
                place.any { it == "at.all" || it == "at.front" } && place.size == 1 -> listOf(Doors.DRIVER, Doors.PASSENGER)
                place == setOf("at.left") -> listOf(Doors.DRIVER)
                place == setOf("at.right") -> listOf(Doors.PASSENGER)
                else -> Doors.of(place, plural = true).names.flatMap(Doors::members)
            }
        }
        return named.distinct().filterNot { it in f.spared.flatMap { s -> Doors.of(s, plural = true).names }.flatMap(Doors::members) }
    }

    /** What is asked of [seats]: [air] or [warm], or neither was said. */
    private class Wish(val seats: List<String>, val air: Boolean, val warm: Boolean) {
        val rear = seats.any { it == Doors.REAR_LEFT || it == Doors.REAR_RIGHT }
        val kind = if (air) "通风" else "加热"
        val levels = if (rear) REAR_LEVELS else FRONT_LEVELS
        val top = if (rear) REAR_LEVELS else STRONG

        /** Neither heat nor air was said: better ask. */
        val vague = !air && !warm
    }

    private fun seats(f: Frame): Sense? {
        val moved = f.any("act.open", "act.up", "act.down") && !f.any("obj.heat", "obj.blow")
        if (!f.only(OBJECTS) || moved) return null
        val feels = !f.hasAct && !f.any("obj.heat", "obj.blow") && f.any("st.cold", "st.hot")
        return if (feels) felt(f) else asked(f)
    }

    /** "zimno mi w plecy" wants them warmed. */
    private fun felt(f: Frame): Sense? {
        val cold = "st.cold" in f
        val seats = seatNames(f).filter { cold || it == Doors.DRIVER || it == Doors.PASSENGER }
        return if (seats.isEmpty()) null else ask(seats.map { "${it}座椅" + if (cold) "加热1档" else "通风1档" })
    }

    private fun asked(f: Frame): Sense? {
        val wish = Wish(seatNames(f).ifEmpty { return null }, f.any(AIRING) || "obj.fan" in f, f.any(WARMING))
        val both = wish.air && wish.warm && !("obj.heat" in f && "act.quit" in f)
        return if (both || (wish.air && wish.rear)) null else meant(f, wish)
    }

    private fun meant(f: Frame, wish: Wish): Sense? {
        val way = f.direction(STRONGER - "cmp.warmer", WEAKER - "cmp.colder")
        val stepped = way != 0 && (f.number == null || f.delta) && !f.any("amt.max", "amt.min")
        return when {
            f.any(TURN_OFF) -> each(wish, "关闭")
            stepped -> steps(wish.seats, wish.air, way * (f.number ?: 1))
            else -> f.level(wish.levels, wish.top)?.let { each(wish, "${it}档") }
        }
    }

    private fun each(wish: Wish, setting: String): Sense =
        Sense.Do(ParseResult.Command(wish.seats.map { "${it}座椅${wish.kind}$setting" }), ask = wish.vague)

    private fun steps(seats: List<String>, air: Boolean, way: Int): Sense? {
        val steps = seats.map { seat ->
            val target = when (seat) {
                Doors.DRIVER -> if (air) StepTarget.SEAT_VENT_DRIVER else StepTarget.SEAT_HEAT_DRIVER
                Doors.PASSENGER -> if (air) StepTarget.SEAT_VENT_PASSENGER else StepTarget.SEAT_HEAT_PASSENGER
                else -> return null
            }
            ParseResult.Step(target, way)
        }
        return Sense.Do(steps.singleOrNull() ?: ParseResult.Sequence(steps))
    }

    fun massage(f: Frame): Sense? {
        if (!f.only("obj.massage", "obj.seat", "obj.seats", "obj.body")) return null
        val seats = seatNames(f).filter { it == Doors.DRIVER || it == Doors.PASSENGER }.ifEmpty { return null }
        if (f.any(TURN_OFF)) return run(seats.map { "${it}按摩关闭" })
        ZONES.entries.firstOrNull { it.component1() in f }?.let { return run(seats.map { s -> "${s}按摩${it.value}" }) }
        val level = f.level(STRONG, STRONG) ?: return null
        return run(seats.map { "${it}按摩${level}档" })
    }
}
