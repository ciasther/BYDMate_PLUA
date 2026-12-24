package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** Reads a dispatched command back as concepts, so the next sentence can lean on it. */
internal object CommandShape {
    private val WINDOW = Regex("(主驾|副驾|后左|后右|车窗|前排车窗|后排车窗)(打开|全开|关闭|半开|通风)(\\d*)")
    private val SEAT = Regex("(主驾|副驾|后左|后右)(座椅加热|座椅通风|按摩)(\\d档|关闭)")
    private val LEVEL = Regex("(设置温度|设置副驾温度|风量|方向盘加热)(\\d+)档?")
    private val PLACE = mapOf(
        "主驾" to "at.driver", "副驾" to "at.passenger", "后左" to "at.rl", "后右" to "at.rr",
        "车窗" to "at.all", "前排车窗" to "at.front", "后排车窗" to "at.rear",
    )

    private val PLAIN: Map<String, Set<String>> = mapOf(
        "自动空调" to setOf("act.on", "obj.ac"), "关闭空调" to setOf("act.off", "obj.ac"),
        "空调自动" to setOf("act.on", "obj.ac", "obj.auto"), "空调手动" to setOf("act.on", "obj.ac", "obj.manual"),
        "打开空调通风" to setOf("act.on", "obj.fan"),
        "内循环" to setOf("act.on", "obj.inner"), "外循环" to setOf("act.on", "obj.outer"),
        "吹前挡" to setOf("act.on", "obj.glass"), "关闭吹前挡" to setOf("act.off", "obj.glass"),
        "吹面" to setOf("act.aim", "obj.fan", "obj.face"), "吹脚" to setOf("act.aim", "obj.fan", "obj.feet"),
        "吹面吹脚" to setOf("act.aim", "obj.fan", "obj.face", "obj.feet"),
        "吹脚除霜" to setOf("act.aim", "obj.fan", "obj.feet", "obj.glass"), "除霜" to setOf("act.aim", "obj.fan", "obj.glass"),
        "方向盘加热" to setOf("act.on", "obj.wheel", "obj.heat"), "关闭方向盘加热" to setOf("act.off", "obj.wheel", "obj.heat"),
        "后视镜加热" to setOf("act.on", "obj.mirrors", "obj.heat"), "关闭后视镜加热" to setOf("act.off", "obj.mirrors", "obj.heat"),
        "天窗打开100" to setOf("act.open", "obj.roof"), "天窗打开0" to setOf("act.close", "obj.roof"),
        "天窗打开50" to setOf("act.open", "amt.half", "obj.roof"), "天窗通风" to setOf("act.ajar", "obj.roof"),
        "遮阳帘打开" to setOf("act.open", "obj.shade"), "遮阳帘关闭" to setOf("act.close", "obj.shade"),
        "天窗停止" to setOf("act.stop", "obj.roof"), "遮阳帘停止" to setOf("act.stop", "obj.shade"),
        "车门上锁" to setOf("act.lock", "obj.car"), "车门解锁" to setOf("act.unlock", "obj.car"),
        "开后备箱" to setOf("act.open", "obj.trunk"), "关后备箱" to setOf("act.close", "obj.trunk"),
        "前备箱打开" to setOf("act.open", "obj.frunk"), "前备箱关闭" to setOf("act.close", "obj.frunk"),
        "冰箱制冷" to setOf("act.on", "obj.fridge"), "冰箱关闭" to setOf("act.off", "obj.fridge"),
        "打开尾翼" to setOf("act.up", "obj.spoiler"), "关闭尾翼" to setOf("act.down", "obj.spoiler"),
    )

    /** What [command] moves, whatever it does with it. */
    fun target(command: String): String {
        WINDOW.matchEntire(command)?.let { return "window:" + it.groupValues[1] }
        SEAT.matchEntire(command)?.let { return "seat:" + it.groupValues[1] + it.groupValues[2] }
        LEVEL.matchEntire(command)?.let { return it.groupValues[1] }
        val ids = frame(command)?.objects ?: return command
        return if ("obj.fan" in ids && ids.size > 1) "airflow" else ids.sorted().joinToString("+")
    }

    fun frame(command: String): Frame? = window(command) ?: seat(command) ?: level(command) ?: plain(command)

    private fun window(command: String): Frame? {
        val (door, how, n) = WINDOW.matchEntire(command)?.destructured ?: return null
        val act = when {
            how == "关闭" || n == "0" -> setOf("act.close")
            how == "半开" -> setOf("act.open", "amt.half")
            how == "通风" -> setOf("act.ajar")
            else -> setOf("act.open")
        }
        val number = n.toIntOrNull()?.takeIf { it in 1..99 }
        val percent = if (number != null) setOf("unit.percent") else emptySet()
        val noun = if (door in Doors.EACH) "obj.window" else "obj.windows"
        return Frame(act + percent + noun, listOf(setOf(PLACE.getValue(door))), number = number)
    }

    private fun seat(command: String): Frame? {
        val (seat, kind, how) = SEAT.matchEntire(command)?.destructured ?: return null
        val number = how.takeWhile(Char::isDigit).toIntOrNull()
        val act = if (number == null) "act.off" else "act.on"
        if (kind == "按摩") return Frame(setOf(act, "obj.massage"), listOf(setOf(PLACE.getValue(seat))), number = number)
        val ids = setOf(act, "obj.seat", if (kind == "座椅加热") "obj.heat" else "obj.blow")
        return Frame(ids, listOf(setOf(PLACE.getValue(seat))), number = number)
    }

    private fun level(command: String): Frame? {
        val (kind, n) = LEVEL.matchEntire(command)?.destructured ?: return null
        val ids = when (kind) {
            "风量" -> setOf("act.set", "obj.fan")
            "方向盘加热" -> setOf("act.on", "obj.wheel", "obj.heat")
            else -> setOf("act.set", "obj.temp")
        }
        val places = if (kind == "设置副驾温度") listOf(setOf("at.passenger")) else emptyList()
        return Frame(ids, places, number = n.toInt())
    }

    private fun plain(command: String): Frame? {
        PLAIN[command]?.let { return Frame(it) }
        DriveSense.MODES.entries.firstOrNull { it.value == command }?.let { return Frame(setOf("act.set", "obj.mode", it.component1())) }
        return switch(ParseResult.Command(command))
    }

    /** The clause of a lamp, a screen or another [SwitchSense] result. */
    fun switch(result: ParseResult): Frame? = SwitchSense.ALL.entries.firstOrNull { it.value.on == result || it.value.off == result }
        ?.let { (id, s) -> Frame(setOf(id, if (s.on == result) "act.on" else "act.off")) }
}
