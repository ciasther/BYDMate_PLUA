package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget

/** What the previous turn leaves for this one: its clause and one more step of it. Pure. */
internal object Recall {
    private val SEAT_LEVEL = Regex("(主驾|副驾)座椅(加热|通风)\\d档")

    /** The clause the previous result stands for; null when nothing can lean on it. */
    fun frame(result: ParseResult): Frame? = when (result) {
        is ParseResult.Command -> commands(result.commands)
        is ParseResult.Sequence -> result.parts.asReversed().firstNotNullOfOrNull(::frame)
        is ParseResult.Choice -> result.options.firstOrNull()?.let { commands(it.commands) }?.copy(places = emptyList())
        is ParseResult.RelativeTemp -> Frame(setOf("act.set", "obj.temp", if (result.sign > 0) "cmp.warmer" else "cmp.colder"))
        is ParseResult.Volume -> Frame(setOf("act.set", "obj.volume"))
        is ParseResult.Step -> step(result)
        is ParseResult.Media -> media(result)
        ParseResult.Music, is ParseResult.PlayMusic -> Frame(setOf("obj.music", "act.play"))
        is ParseResult.AppAction -> CommandShape.switch(result)
        else -> null
    }

    private fun media(result: ParseResult.Media): Frame {
        val act = if (result.key == "pause") "stop" else result.key
        return Frame(setOf("obj.track", "act.$act"))
    }

    private fun commands(commands: List<String>): Frame? {
        val frames = commands.mapNotNull(CommandShape::frame)
        val first = frames.firstOrNull() ?: return null
        val alike = frames.filter { it.objects == first.objects }
        return first.copy(places = alike.flatMap { it.places }.distinct())
    }

    private fun step(step: ParseResult.Step): Frame {
        val cmp = if (step.delta > 0) "cmp.stronger" else "cmp.weaker"
        return when (step.target) {
            StepTarget.FAN -> Frame(setOf("obj.fan", cmp))
            StepTarget.WHEEL_HEAT -> Frame(setOf("obj.wheel", "obj.heat", cmp))
            StepTarget.SEAT_HEAT_DRIVER -> Frame(setOf("obj.seat", "obj.heat", cmp), listOf(setOf("at.driver")))
            StepTarget.SEAT_HEAT_PASSENGER -> Frame(setOf("obj.seat", "obj.heat", cmp), listOf(setOf("at.passenger")))
            StepTarget.SEAT_VENT_DRIVER -> Frame(setOf("obj.seat", "obj.blow", cmp), listOf(setOf("at.driver")))
            StepTarget.SEAT_VENT_PASSENGER -> Frame(setOf("obj.seat", "obj.blow", cmp), listOf(setOf("at.passenger")))
        }
    }

    /** One more step of [result] the same way ([way] 1) or back (-1); [by]: how much, when said. */
    fun again(result: ParseResult, way: Int, by: Int = 1): ParseResult? = when (result) {
        is ParseResult.RelativeTemp -> ParseResult.RelativeTemp((if (result.sign < 0) -1 else 1) * way * by)
        is ParseResult.Volume -> volume(result.payload, way, by)
        is ParseResult.Step -> result.copy(delta = result.delta * way)
        is ParseResult.Media -> result.takeIf { way > 0 && (it.key == "next" || it.key == "prev") }
        is ParseResult.Sequence -> result.parts.asReversed().firstNotNullOfOrNull { again(it, way, by) }
        is ParseResult.Command -> stepFrom(result.commands, way, by)
        else -> null
    }

    fun volume(payload: String, way: Int, by: Int): ParseResult? {
        val up = when {
            payload.startsWith("+") -> way
            payload.startsWith("-") -> -way
            payload.first().isDigit() -> way
            else -> return null
        }
        return ParseResult.Volume(if (up > 0) "+$by" else "-$by")
    }

    private fun stepFrom(commands: List<String>, way: Int, by: Int): ParseResult? {
        val last = commands.last()
        return when {
            last.startsWith("设置温度") -> ParseResult.RelativeTemp(way * by)
            last.startsWith("风量") || last.startsWith("吹") -> ParseResult.Step(StepTarget.FAN, way)
            last.startsWith("方向盘加热") -> ParseResult.Step(StepTarget.WHEEL_HEAT, way)
            commands.all(SEAT_LEVEL::matches) -> Results.join(commands.mapNotNull { seatStep(it, way) })
            else -> windows(commands, way)
        }
    }

    private fun seatStep(command: String, way: Int): ParseResult? {
        val (seat, kind) = SEAT_LEVEL.matchEntire(command)?.destructured ?: return null
        val id = (if (kind == "加热") "seat_heat:" else "seat_vent:") + seat
        return ParseResult.Step(StepTarget.entries.first { it.id == id }, way)
    }

    /** From ajar to half open and back. */
    private fun windows(commands: List<String>, way: Int): ParseResult? {
        val moved = commands.map { c ->
            when {
                c.endsWith("通风") && way > 0 -> c.removeSuffix("通风") + "半开"
                c.endsWith("半开") && way < 0 -> c.removeSuffix("半开") + "通风"
                else -> return null
            }
        }
        return ParseResult.Command(moved)
    }
}
