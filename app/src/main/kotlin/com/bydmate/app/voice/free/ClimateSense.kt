package com.bydmate.app.voice.free

import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget

/** Temperature and the climate itself. */
internal object ClimateSense {
    private val DEGREES = 16..33
    private const val MAX_DELTA = 10
    private val UP = setOf("cmp.warmer", "act.more", "act.up", "cmp.more", "cmp.stronger", "act.heat")
    private val DOWN = setOf("cmp.colder", "act.less", "act.down", "cmp.less", "cmp.weaker", "act.cool")

    private val WHERE = setOf("obj.temp", "obj.ac", "obj.heat", "obj.blow", "obj.car", "obj.all")
    private val OTHERWISE = setOf("act.off", "act.quit", "act.close", "act.open", "act.lock", "act.unlock")

    /** On, off, automatic, manual and where the air comes from. */
    fun mode(f: Frame): Sense? = when {
        "obj.inner" in f -> if (f.only("obj.inner", "obj.ac")) run(if (f.any("act.off", "act.quit")) "外循环" else "内循环") else null
        "obj.outer" in f -> if (f.only("obj.outer", "obj.ac") && !f.any("act.off", "act.quit")) run("外循环") else null
        f.hasDegree || f.places.isNotEmpty() -> null
        "obj.ac" in f && f.any("obj.auto", "obj.manual") -> control(f)
        else -> power(f)
    }

    private fun control(f: Frame): Sense? {
        val off = f.any(TURN_OFF)
        return when {
            f.only("obj.auto", "obj.ac") -> if (off) run("空调手动") else run("自动空调", "空调自动")
            f.only("obj.manual", "obj.ac") && !off -> run("空调手动")
            else -> null
        }
    }

    private fun power(f: Frame): Sense? {
        val named = f.any("obj.ac", "obj.heat", "obj.blow") && f.only(WHERE - "obj.temp")
        // "przestań grzać": the seat or the wheel spoken of before is tried first.
        val done = !f.hasObject && f.any("act.quit", "act.stop") && f.any("act.heat", "act.cool")
        return when {
            done || (named && f.any(TURN_OFF)) -> run("关闭空调")
            !named -> null
            f.any("act.on", "act.open", "act.play", "st.on") -> run("自动空调")
            "act.set" in f -> ask("自动空调")
            else -> null
        }
    }

    fun temperature(f: Frame): Sense? = when {
        !f.aboutWarmth(DEGREES) || !f.only(WHERE) || f.percent || f.any(OTHERWISE) -> null
        // "z tyłu zimno" is a feeling, "z tyłu zimniej" a request.
        !f.hasAct && !f.hasObject && f.any("st.cold", "st.hot") -> null
        f.number != null -> byNumber(f, f.number)
        "obj.ac" in f && "obj.temp" !in f -> strength(f) ?: inWords(f)
        else -> inWords(f)
    }

    /** Up or down; "mocniej chłodź" is colder. */
    private fun way(f: Frame): Int {
        val strength = f.direction(setOf("cmp.stronger"), setOf("cmp.weaker"))
        return if (strength == 0 || !f.any("act.cool", "act.heat")) f.direction(UP, DOWN) else if ("act.cool" in f) -strength else strength
    }

    /** "klima mocniej", "klima na maksa": more likely its fan than its temperature. */
    private fun strength(f: Frame): Sense? {
        val way = f.direction(setOf("cmp.stronger"), setOf("cmp.weaker"))
        val alone = f.only("obj.ac") && f.acts.all { it == "act.on" || it == "act.set" }
        return when {
            way != 0 && alone -> Sense.Do(ParseResult.Step(StepTarget.FAN, way), ask = true)
            "amt.max" in f -> ask("风量7")
            "amt.min" in f -> ask("风量1")
            else -> null
        }
    }

    private fun byNumber(f: Frame, n: Int): Sense? {
        val way = way(f)
        if (f.delta || (way != 0 && n <= MAX_DELTA)) return Sense.Do(ParseResult.RelativeTemp(n * way)).takeIf { way != 0 && n in 1..MAX_DELTA }
        val degrees = if (f.half) n + 1 else n
        if (degrees !in DEGREES || "unit.minus" in f) return null
        val unsure = f.half || (!f.hasObject && "unit.degree" !in f)
        return if (unsure) ask(set(f, degrees)) else run(set(f, degrees))
    }

    private fun set(f: Frame, degrees: Int): List<String> = when {
        f.places.any { "at.passenger" in it || "at.right" in it } -> listOf("设置副驾温度$degrees")
        "obj.ac" in f && "act.on" in f -> listOf("自动空调", "设置温度$degrees")
        else -> listOf("设置温度$degrees")
    }

    private fun inWords(f: Frame): Sense? {
        val way = way(f)
        return extreme(f, way) ?: when {
            way != 0 -> Sense.Do(ParseResult.RelativeTemp(if ("amt.much" in f) 2 * way else way), ask = f.places.any { "at.passenger" in it })
            f.any("is.again") || f.places.isNotEmpty() -> null
            "act.set" in f && f.objects.singleOrNull() == "obj.temp" -> Sense.Number(NumberSlot.TEMP)
            else -> null
        }
    }

    /** "temperatura na maksa", "maksymalne ciepło", "maksymalny chłód" */
    private fun extreme(f: Frame, way: Int): Sense? {
        val hot = if ("obj.temp" in f) "amt.max" in f else way > 0
        val named = "obj.temp" in f && f.any("amt.max", "amt.min")
        val felt = "amt.max" in f && way != 0 && !f.any("act.heat", "act.cool")
        return if (named || felt) ask("设置温度" + if (hot) DEGREES.last else DEGREES.first) else null
    }
}

private val CHANGES = setOf("act.set", "act.on", "act.up", "act.down", "act.more", "act.less", "act.show")

private fun Frame.aboutWarmth(degrees: IntRange): Boolean {
    val climate = any("obj.temp", "obj.ac", "unit.degree") || (any("obj.heat", "obj.blow", "obj.car") && !any("act.open", "act.close"))
    // "ustaw dwadzieścia dwa": nothing else in the car takes such a number.
    val bare = number in degrees && !hasObject && any(CHANGES) && !percent
    return climate || bare || any("cmp.warmer", "cmp.colder", "act.heat", "act.cool")
}
