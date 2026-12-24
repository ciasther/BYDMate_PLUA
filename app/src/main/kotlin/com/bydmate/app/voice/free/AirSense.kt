package com.bydmate.app.voice.free

import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget

/** The air of the cabin: the fan, where it blows and the windshield defrost. */
internal object AirSense {
    private const val FAN_TOP = 7
    private const val FAN_HALF = 4
    private val AT = setOf("obj.face", "obj.feet", "obj.glass")
    private val AIMED = setOf("obj.face", "obj.feet", "obj.glass", "obj.fan", "obj.blow", "obj.heat", "obj.ac", "obj.window", "obj.temp")
    private val BLOWS = setOf("act.aim", "act.heat", "act.set", "act.on", "act.more", "act.cool", "obj.fan", "obj.blow", "obj.heat")
    private val FANS = setOf("obj.fan", "obj.blow", "obj.ac", "obj.car")

    /** "ustaw nadmuch na dół": down is where the feet are. */
    private fun levelled(f: Frame): Frame {
        val turned = f.any("obj.fan", "obj.blow") && f.any("act.set", "act.aim", "act.on", "act.show") && !f.hasDegree && !f.any(AT)
        return if (!turned || f.any("act.down") == f.any("act.up")) f else f.with(if ("act.down" in f) "obj.feet" else "obj.face")
    }

    fun airflow(said: Frame): Sense? {
        val f = levelled(said)
        val (face, feet, glass) = listOf("obj.face", "obj.feet", "obj.glass").map { it in f }
        val aimed = f.any(AT) && f.only(AIMED) && f.any(BLOWS)
        return when {
            !aimed || (glass && face) -> null
            // "zabierz nawiew z twarzy": the legs are the other way.
            f.any(TURN_OFF) -> if (face && !feet) ask("吹脚") else null
            else -> withFan(f, direction(face, feet, glass))
        }
    }

    private fun direction(face: Boolean, feet: Boolean, glass: Boolean): String = when {
        face && feet -> "吹面吹脚"
        face -> "吹面"
        feet && glass -> "吹脚除霜"
        feet -> "吹脚"
        else -> "除霜"
    }

    /** "na nogi, mocniej": the direction and the fan in one clause. */
    private fun withFan(f: Frame, command: String): Sense? {
        val way = f.direction(setOf("cmp.stronger", "act.more", "cmp.more"), setOf("cmp.weaker", "act.less", "cmp.less"))
        if ("unit.degree" in f) return null
        if (f.number != null || "amt.max" in f) {
            val level = level(f) ?: return null
            return run(command, "风量$level")
        }
        if (way == 0) return run(command)
        return Sense.Do(ParseResult.Sequence(listOf(ParseResult.Command(command), ParseResult.Step(StepTarget.FAN, way))))
    }

    fun fan(f: Frame): Sense? {
        val named = f.any("obj.fan", "obj.blow") || ("act.aim" in f && !f.hasObject)
        return when {
            !named || !f.only(FANS) || f.places.isNotEmpty() -> null
            f.any(TURN_OFF - "st.off") -> run("关闭空调")
            f.number != null || f.any("amt.max", "amt.min", "amt.half") -> steps(f) ?: level(f)?.let { run("风量$it") }
            else -> inWords(f)
        }
    }

    /** "o dwa mocniej" */
    private fun steps(f: Frame): Sense? {
        val way = f.direction(STRONGER, WEAKER)
        val by = f.number?.takeIf { f.delta && way != 0 && it in 1 until FAN_TOP } ?: return null
        return Sense.Do(ParseResult.Step(StepTarget.FAN, way * by))
    }

    private fun inWords(f: Frame): Sense? {
        val way = f.direction(STRONGER, WEAKER)
        return when {
            way != 0 -> Sense.Do(ParseResult.Step(StepTarget.FAN, way))
            "amt.much" in f -> Sense.Do(ParseResult.Step(StepTarget.FAN, 1))
            "amt.little" in f -> Sense.Do(ParseResult.Step(StepTarget.FAN, -1), ask = true)
            f.any("act.on", "act.open", "act.aim") -> run("打开空调通风")
            "act.set" in f -> Sense.Number(NumberSlot.FAN)
            else -> null
        }
    }

    private fun level(f: Frame): Int? = when {
        f.number != null -> f.number.takeIf { it in 1..FAN_TOP && !f.percent && !f.half && !f.delta }
        "amt.max" in f -> FAN_TOP
        "amt.min" in f -> 1
        else -> FAN_HALF
    }
}
