package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption

/** What is wrong and with what part of the car: a remedy is offered, never applied at once. */
internal class SymptomSense(private val names: Map<String, List<String>>) {
    /** [parts]: any of them must be named; none: whatever is. Two [remedies] are a question which. */
    private class Remedy(val symptom: String, val parts: Set<String>, vararg val remedies: String)

    /** The remedy for what [lexemes] complain about; null when they ask for something themselves or complain of nothing here. */
    fun read(lexemes: List<Lexeme>): Sense? {
        val f = Frame.of(lexemes)
        if (!complains(f) || lexemes.any(::asks) || lexemes.count { !it.known } > MAX_UNKNOWN) return null
        val named = f.ids + f.places.flatten()
        window(f, named)?.let { return it }
        others(f, named)?.let { return offer(listOf(it)) }
        val remedy = TABLE.firstOrNull { it.symptom in f && (it.parts.isEmpty() || it.parts.any { p -> p in named }) } ?: return null
        return offer(remedy.remedies.toList())
    }

    private fun complains(f: Frame): Boolean =
        f.any(SYMPTOMS) || (f.any("st.cold", "st.hot") && f.places.any { it.any(OTHERS::contains) })

    /** "dzieciaki z tyłu marzną", "żona się poci": warmer or cooler for them. */
    private fun others(f: Frame, named: Set<String>): String? {
        val (cold, hot) = f.any("sym.numb", "sym.ice", "st.cold") to f.any("sym.sweat", "st.hot")
        if (cold == hot || f.any("obj.wheel", "obj.window", "obj.windows", "obj.glass", "obj.mirrors", "part.road")) return null
        return when {
            named.any { it in REAR } -> if (cold) "后左座椅加热1档+后右座椅加热1档" else "后排车窗通风"
            "at.passenger" in named -> if (cold) "副驾座椅加热1档" else "副驾座椅通风1档"
            else -> null
        }
    }

    /** A wish of its own or a question, not a complaint; "zapięte" is no "spięte", none is guessed from a slip. */
    private fun asks(l: Lexeme): Boolean =
        (if (l.any("sym.")) l.approx else l.any("act.") || l.any(WISHES)) || "is.if" in l || l.number != null

    private fun offer(codes: List<String>): Sense {
        if (codes.size == 1) return Sense.Do(ResultCode.parse(codes[0]), ask = true)
        return Sense.Pick(codes.map { ChoiceOption(names.getValue(it), it.split('+')) })
    }

    /** "ciągnie od okna pasażera": the window that is named is the one to close. */
    private fun window(f: Frame, named: Set<String>): Sense? {
        val airy = f.any("sym.noise", "sym.draft", "sym.wet") && f.any("obj.window", "obj.windows") && "obj.roof" !in named
        if (!airy) return null
        val place = f.places.singleOrNull()
        val doors = if (place == null) listOf(Doors.ALL) else Doors.of(place, plural = "obj.windows" in f).names
        return ask(doors.map { if (it in Doors.EACH) it + Opening.CLOSE.door else it + Opening.CLOSE.group })
    }

    private companion object {
        const val MAX_UNKNOWN = 4
        val REAR = setOf("at.rear", "at.rl", "at.rr")
        val OTHERS = REAR + "at.passenger"
        const val AIR = "主驾通风"
        const val FRESH = "外循环"
        const val DEFROST = "吹前挡"
        const val MIRRORS = "后视镜加热"
        val WISHES = setOf("is.wish", "is.want", "is.rather", "is.may")
        val SYMPTOMS = setOf(
            "sym.fog", "sym.ice", "sym.blind", "sym.smoke", "sym.smell", "sym.dark", "sym.glare", "sym.noise", "sym.draft", "sym.wet",
            "sym.sweat", "sym.numb", "sym.burn", "sym.blown", "sym.sleepy", "sym.bored", "sym.slippery", "sym.ache", "sym.stuffy", "sym.asleep",
            "sym.unheard", "sym.loud", "sym.sunk", "sym.low", "sym.unsafe",
        )

        // The first that fits: a named part before the symptom alone.
        val TABLE = listOf(
            Remedy("sym.fog", setOf("obj.mirrors"), MIRRORS),
            Remedy("sym.ice", setOf("obj.mirrors"), MIRRORS),
            Remedy("sym.blind", setOf("obj.mirrors"), MIRRORS),
            Remedy("sym.ice", setOf("part.road"), "雪地模式"),
            Remedy("sym.numb", setOf("obj.wheel"), "方向盘加热"),
            Remedy("sym.ice", setOf("obj.wheel"), "方向盘加热"),
            Remedy("sym.numb", setOf("obj.feet"), "吹脚"),
            Remedy("sym.ice", setOf("obj.feet"), "吹脚"),
            Remedy("sym.numb", setOf("obj.seat", "obj.body"), "主驾座椅加热1档"),
            Remedy("sym.ice", setOf("obj.seat", "obj.body"), "主驾座椅加热1档"),
            Remedy("sym.low", setOf("obj.battery"), "ECO模式"),
            Remedy("sym.unsafe", emptySet(), "ACTION:sentry_on"),
            Remedy("sym.fog", emptySet(), DEFROST),
            Remedy("sym.ice", setOf("obj.glass", "obj.window", "obj.windows"), DEFROST),
            Remedy("sym.dark", emptySet(), "打开车内灯"),
            Remedy("sym.sunk", setOf("mode.sand"), "沙地模式"),
            Remedy("sym.sunk", setOf("mode.mud"), "泥地模式"),
            Remedy("sym.slippery", emptySet(), "雪地模式"),
            Remedy("sym.glare", setOf("obj.lamp", "obj.lights", "obj.cabin"), "关闭车内灯"),
            Remedy("sym.glare", emptySet(), "遮阳帘关闭"),
            Remedy("sym.blind", emptySet(), DEFROST),
            Remedy("sym.smoke", emptySet(), "内循环"),
            Remedy("sym.smell", setOf("part.outside", "part.road"), "内循环"),
            Remedy("sym.smell", emptySet(), AIR, FRESH),
            Remedy("sym.stuffy", emptySet(), AIR, FRESH),
            Remedy("sym.noise", setOf("obj.roof"), "天窗打开0"),
            Remedy("sym.draft", setOf("obj.roof"), "天窗打开0"),
            Remedy("sym.wet", setOf("obj.roof"), "天窗打开0"),
            Remedy("sym.noise", setOf("obj.fan", "obj.ac"), "STEP:fan:-1"),
            Remedy("sym.noise", setOf("obj.music", "obj.volume"), "VOL:-1"),
            Remedy("sym.loud", emptySet(), "VOL:-1"),
            Remedy("sym.unheard", emptySet(), "VOL:+1"),
            Remedy("sym.asleep", emptySet(), "VOL:-1"),
            Remedy("sym.blown", setOf("obj.fan"), "吹脚"),
            Remedy("sym.sweat", setOf("obj.seat", "obj.body"), "主驾座椅通风1档"),
            Remedy("sym.sweat", emptySet(), "TEMP:-1"),
            Remedy("sym.burn", setOf("obj.wheel"), "关闭方向盘加热"),
            Remedy("sym.burn", setOf("obj.seat", "obj.body"), "主驾座椅加热关闭"),
            Remedy("sym.blown", setOf("obj.face"), "吹脚"),
            Remedy("sym.ache", emptySet(), "主驾按摩1档"),
            Remedy("sym.sleepy", emptySet(), AIR),
            Remedy("sym.bored", emptySet(), "MUSIC"),
            Remedy("sym.noise", setOf("part.outside", "part.road"), "车窗关闭"),
            Remedy("sym.wet", setOf("part.outside", "part.road"), "车窗关闭"),
        )
    }
}
