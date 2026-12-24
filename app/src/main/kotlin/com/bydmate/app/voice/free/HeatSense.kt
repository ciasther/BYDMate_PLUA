package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget

internal val STRONGER = setOf("cmp.stronger", "cmp.more", "act.more", "act.up", "cmp.warmer", "is.again")
internal val WEAKER = setOf("cmp.weaker", "cmp.less", "act.less", "act.down", "cmp.colder")
internal val TURN_OFF = setOf("act.off", "act.quit", "act.close", "act.stop", "act.hide", "st.off")

internal val WARMING = setOf("obj.heat", "act.heat", "cmp.warmer")
internal val AIRING = setOf("obj.blow", "act.cool", "act.air", "cmp.colder", "act.aim")

/** What "mocno" sets. */
internal const val STRONG = 3

/** The level said, 1 when none was; null when it is not one of 1..[levels]. [top]: what "na maksa" sets. */
internal fun Frame.level(levels: Int, top: Int): Int? = when {
    percent || delta || half -> null
    number != null -> number.takeIf { it in 1..levels }
    "amt.max" in this -> top
    any("amt.much", "cmp.stronger") -> minOf(STRONG, levels)
    "amt.half" in this -> 2
    else -> 1
}

/** Heating and cooling beside the seats: the wheel, the mirrors, the battery, the fridge. */
internal object HeatSense {
    private const val LEVELS = 5
    private val WARMERS = listOf("主驾座椅加热", "方向盘加热")

    fun read(f: Frame): Sense? = when {
        "obj.wheel" in f -> wheel(f)
        "obj.mirrors" in f -> mirrors(f)
        "obj.battery" in f -> if (f.only("obj.battery", "obj.heat") && f.any(WARMING)) pair(f, "打开电池预热", "关闭电池预热") else null
        "obj.fridge" in f -> fridge(f)
        else -> null
    }

    /** "grzałki włącz", "обігрів вимкни": of the seat or of the wheel. */
    fun heater(f: Frame, names: Map<String, List<String>>): Sense? {
        val off = f.any("act.off", "act.quit", "act.stop", "st.off")
        val on = f.any("act.on", "act.set", "act.more", "act.run")
        val alone = f.only("obj.heat") && !f.hasDegree && f.places.isEmpty()
        if ("obj.heat" !in f || !alone || on == off) return null
        return Sense.Pick(WARMERS.map { id ->
            val command = if (id == WARMERS[0]) id + (if (off) "关闭" else "1档") else if (off) "关闭$id" else id
            ChoiceOption(names.getValue(id), listOf(command))
        })
    }

    private fun pair(f: Frame, on: String, off: String): Sense = run(if (f.any(TURN_OFF)) off else on)

    private fun mirrors(f: Frame): Sense? = when {
        !f.only("obj.mirrors", "obj.heat", "obj.glass") || !f.any("obj.heat", "act.heat", "act.defog") -> null
        "obj.glass" !in f -> pair(f, "后视镜加热", "关闭后视镜加热")
        f.any(TURN_OFF) -> null
        else -> ask("后视镜加热", "吹前挡")
    }

    private fun wheel(f: Frame): Sense? {
        val moved = "obj.heat" !in f && f.any("act.up", "act.down")
        if (!f.only("obj.wheel", "obj.heat") || f.any("act.open", "act.cool", "act.air") || moved) return null
        if (f.any(TURN_OFF)) return run("关闭方向盘加热")
        val way = f.direction(if (f.any("obj.heat", "act.heat")) STRONGER - "cmp.warmer" else STRONGER, WEAKER)
        if (f.delta && way != 0) return Sense.Do(ParseResult.Step(StepTarget.WHEEL_HEAT, way * (f.number ?: 1)))
        val plain = f.number == null && f.ids.none { it.startsWith("amt.") && it != "amt.little" }
        val level = f.level(LEVELS, LEVELS) ?: return null
        return if (plain) warmer(f, way) else run("方向盘加热${level}档")
    }

    /** No level was said: a step the way it was asked for, or simply on. */
    private fun warmer(f: Frame, way: Int): Sense =
        if (way != 0) Sense.Do(ParseResult.Step(StepTarget.WHEEL_HEAT, way))
        else Sense.Do(ParseResult.Command(listOf("方向盘加热")), ask = !f.hasAct && "obj.heat" !in f)

    private fun fridge(f: Frame): Sense? = when {
        !f.only("obj.fridge", "obj.heat", "obj.blow", "obj.temp") -> null
        f.any("act.off", "act.quit", "act.stop", "st.off") -> run("冰箱关闭")
        f.any("act.open", "act.close") || f.half -> null
        f.number == null -> Sense.Do(ParseResult.Command(listOf(if (f.any(WARMING)) "冰箱制热" else "冰箱制冷")), ask = !f.hasAct && !f.any("obj.heat", "obj.blow"))
        else -> degrees(f, if ("unit.minus" in f) -f.number else f.number)
    }

    private fun degrees(f: Frame, degrees: Int): Sense? = when {
        degrees in -6..6 && !f.any(WARMING) -> run("冰箱制冷${degrees}度")
        degrees in 35..50 && !f.any(AIRING) -> run("冰箱制热${degrees}度")
        else -> null
    }
}
