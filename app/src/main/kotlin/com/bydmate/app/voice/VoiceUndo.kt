package com.bydmate.app.voice

import com.bydmate.app.data.remote.DiParsData

/**
 * What brings back the state read just before a command ran. Only settings the car reports are
 * undone; locks, trunks, sentry and terrain modes never are, and windows and the sunroof are the
 * only things an undo may open (the dispatcher's speed gates still hold it). A route that was started
 * is taken back by closing the navigation; one only shown on the map stays. Pure.
 */
internal object VoiceUndo {

    /** The result that brings back what [result] changed, read from [before] (the snapshot taken just before
     *  it ran) and [volume] (the level heard then); null = cannot be undone honestly. Several commands are
     *  undone all or not at all, last first. */
    fun inverse(result: ParseResult, before: DiParsData?, volume: Int? = null): ParseResult? = when (result) {
        is ParseResult.Command -> commands(result.commands, before)
        is ParseResult.RelativeTemp -> before?.let(UndoClimate::temp)?.let { ParseResult.Command(it) }
        is ParseResult.Step -> before?.let { step(result.target, it) }?.let { ParseResult.Command(it) }
        is ParseResult.Volume -> volume(result.payload, volume)
        is ParseResult.Media -> if (result.key == "next") ParseResult.Media("prev") else null
        is ParseResult.Sequence -> sequence(result.parts, before, volume)
        else -> ParseResult.CloseNavigator.takeIf { startsGuidance(result) }
    }

    /** True when undoing [result] takes the seat levels, which some cars tell only when asked separately. */
    fun needsSeats(result: ParseResult): Boolean = when (result) {
        is ParseResult.Command -> result.commands.any { "座椅" in it }
        is ParseResult.Step -> result.target != StepTarget.FAN && result.target != StepTarget.WHEEL_HEAT
        is ParseResult.Sequence -> result.parts.any(::needsSeats)
        else -> false
    }

    private fun startsGuidance(result: ParseResult): Boolean = when (result) {
        is ParseResult.Navigate -> result.go
        is ParseResult.Place -> result.go
        is ParseResult.NavigateSearch -> result.go
        else -> false
    }

    private fun commands(commands: List<String>, before: DiParsData?): ParseResult? {
        if (before == null || commands.isEmpty()) return null
        val back = commands.asReversed().map { restore(it, before) ?: return null }
        return ParseResult.Command(back.flatten().distinct())
    }

    /** A question changed nothing, so it does not stand in the way. */
    private fun sequence(parts: List<ParseResult>, before: DiParsData?, volume: Int?): ParseResult? {
        val back = parts.filter { it !is ParseResult.Ask }.asReversed().map { inverse(it, before, volume) ?: return null }
        if (back.isEmpty()) return null
        val commands = back.filterIsInstance<ParseResult.Command>()
        if (commands.size == back.size) return ParseResult.Command(commands.flatMap { it.commands }.distinct())
        return back.singleOrNull() ?: ParseResult.Sequence(back)
    }

    private fun restore(command: String, before: DiParsData): List<String>? =
        UndoApertures.restore(command, before)
            ?: (UndoClimate.restore(command, before) ?: seat(command, before) ?: other(command, before))?.let(::listOf)

    /** Back to the level itself, not by a step: at the end of the scale a step moved less than it said.
     *  The sound is switched back only when the command really switched it: a muted stream reads 0. */
    private fun volume(payload: String, before: Int?): ParseResult? = when (payload) {
        "mute" -> if (before == 0) null else ParseResult.Volume("unmute")
        "unmute" -> if (before == 0) ParseResult.Volume("mute") else null
        else -> before?.let { ParseResult.Volume("$it") }
    }

    private fun step(target: StepTarget, before: DiParsData): String? = when (target) {
        StepTarget.FAN -> UndoClimate.fan(before)
        StepTarget.SEAT_HEAT_DRIVER -> seat("主驾座椅加热", before)
        StepTarget.SEAT_HEAT_PASSENGER -> seat("副驾座椅加热", before)
        StepTarget.SEAT_VENT_DRIVER -> seat("主驾座椅通风", before)
        StepTarget.SEAT_VENT_PASSENGER -> seat("副驾座椅通风", before)
        StepTarget.WHEEL_HEAT -> null // its level is not in the snapshot
    }

    private fun seat(command: String, before: DiParsData): String? {
        val prefix = command.take(SEAT_PREFIX)
        val level = when (prefix) {
            "主驾座椅加热" -> before.seatHeatDriver
            "副驾座椅加热" -> before.seatHeatPassenger
            "主驾座椅通风" -> before.seatVentDriver
            "副驾座椅通风" -> before.seatVentPassenger
            else -> null
        }
        return when (level) {
            0 -> "${prefix}关闭"
            in 1..5 -> "$prefix${level}档"
            else -> null
        }
    }

    /** Lights and the road modes. Snow, sand, mud and the rest are neither left nor entered by an undo. */
    private fun other(command: String, before: DiParsData): String? = when (command) {
        "打开日行灯", "关闭日行灯" -> when (before.drl) {
            1 -> "打开日行灯"
            2 -> "关闭日行灯"
            else -> null
        }
        "双闪打开", "双闪关闭" -> when (before.turnSignal) {
            HAZARD_ON -> "双闪打开"
            1, 2, 4 -> "双闪关闭"
            else -> null
        }
        "ECO模式", "普通模式", "运动模式" -> ROAD_MODES[before.driveModeTarget]
        else -> null
    }

    private val ROAD_MODES = mapOf(1 to "普通模式", 2 to "ECO模式", 3 to "运动模式")
    private const val SEAT_PREFIX = 6
    private const val HAZARD_ON = 6
}

/** Windows and the sunroof: back to the opening they were read at. */
private object UndoApertures {
    // The noise a standing pane shows between two reads (WINDOW_POSITION_TOLERANCE_PCT of VehicleApiImpl).
    private const val NOISE_PCT = 2
    private const val FULL = 100
    private const val ROOF_VENT_PCT = 7
    private const val ROOF_HALF_PCT = 50
    private val WINDOW = Regex("""(车窗|前排车窗|后排车窗)(?:全开|关闭|半开|通风)|(主驾|副驾|后左|后右)(?:打开\d+|半开|通风)""")
    private val ROOF = setOf("天窗打开100", "天窗打开50", "天窗打开0", "天窗通风", "天窗舒适打开")

    fun restore(command: String, before: DiParsData): List<String>? {
        if (command in ROOF) return roof(before.sunroof)?.let(::listOf)
        val match = WINDOW.matchEntire(command) ?: return null
        val doors = when (val name = match.groupValues.drop(1).first { it.isNotEmpty() }) {
            "车窗" -> listOf("主驾", "副驾", "后左", "后右")
            "前排车窗" -> listOf("主驾", "副驾")
            "后排车窗" -> listOf("后左", "后右")
            else -> listOf(name)
        }
        return doors.map { window(it, before) ?: return null }
    }

    private fun window(door: String, before: DiParsData): String? {
        val pct = when (door) {
            "主驾" -> before.windowFL
            "副驾" -> before.windowFR
            "后左" -> before.windowRL
            else -> before.windowRR
        }
        return when (pct) {
            in 0..NOISE_PCT -> "${door}打开0"
            in FULL - NOISE_PCT..FULL -> "${door}打开100"
            in 1 until FULL -> "${door}打开$pct"
            else -> null
        }
    }

    /** The roof takes named positions only: one it cannot be sent back to is not undone. */
    private fun roof(pct: Int?): String? = when (pct) {
        in 0..NOISE_PCT -> "天窗打开0"
        ROOF_VENT_PCT -> "天窗通风"
        ROOF_HALF_PCT -> "天窗打开50"
        in FULL - NOISE_PCT..FULL -> "天窗打开100"
        else -> null
    }
}

private object UndoClimate {
    private val TEMP = Regex("""设置温度\d+""")
    private val FAN = Regex("""风量\d+""")

    /** The blow directions in the order of the car's 1..5 enum. */
    private val BLOW = listOf("吹面", "吹面吹脚", "吹脚", "吹脚除霜", "除霜")

    fun temp(before: DiParsData): String? = before.acTemp?.takeIf { it in 16..33 }?.let { "设置温度$it" }

    /** A manual change of the fan or the blow direction leaves the automatic mode: going back means the mode itself. */
    fun fan(before: DiParsData): String? = auto(before) ?: before.fanLevel?.takeIf { it in 1..7 }?.let { "风量$it" }

    private fun blow(before: DiParsData): String? = auto(before) ?: before.acWindMode?.let { BLOW.getOrNull(it - 1) }

    private fun auto(before: DiParsData): String? = "空调自动".takeIf { before.acCtrlMode == 0 }

    fun restore(command: String, before: DiParsData): String? = when {
        TEMP.matches(command) -> temp(before)
        FAN.matches(command) -> fan(before)
        else -> switch(command, before)
    }

    private fun switch(command: String, before: DiParsData): String? = when (command) {
        "自动空调", "关闭空调" -> pick(before.acStatus, off = "关闭空调", on = "自动空调")
        // With the climate already on, what it did before the plain airflow is not in the snapshot.
        "打开空调通风" -> "关闭空调".takeIf { before.acStatus == 0 }
        "空调自动", "空调手动" -> pick(before.acCtrlMode, off = "空调自动", on = "空调手动") // 0 = auto
        "内循环", "外循环" -> pick(before.acCirc, off = "外循环", on = "内循环")
        "吹前挡", "关闭吹前挡" -> pick(before.acDefrostFront, off = "关闭吹前挡", on = "吹前挡")
        in BLOW -> blow(before)
        else -> null
    }

    private fun pick(state: Int?, off: String, on: String): String? = when (state) {
        0 -> off
        1 -> on
        else -> null
    }
}
