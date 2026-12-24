package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.ParseResult

/** What is only on or off: lights, HUD, sentry, screen, hotspot, the map on the instruments, split screen. */
internal object SwitchSense {
    /** [askOn], [askOff]: the driver confirms that direction whatever the words. */
    class Switch(on: String, off: String, val askOn: Boolean = false, val askOff: Boolean = false) {
        val on: ParseResult = ResultCode.parse(on)
        val off: ParseResult = ResultCode.parse(off)

        fun turned(on: Boolean): ParseResult = if (on) this.on else off
    }

    val ALL: Map<String, Switch> = linkedMapOf(
        "obj.hazard" to Switch("双闪打开", "双闪关闭"),
        "obj.hud" to Switch("打开抬头显示", "关闭抬头显示"),
        "obj.sentry" to Switch("ACTION:sentry_on", "ACTION:sentry_off", askOff = true),
        "obj.cluster" to Switch("ACTION:cluster_on", "ACTION:cluster_off"),
        "obj.split" to Switch("ACTION:split_toggle", "ACTION:split_close"),
        "obj.screen" to Switch("ACTION:screen_on", "ACTION:screen_off"),
        "obj.hotspot" to Switch("ACTION:hotspot_on", "ACTION:hotspot_off"),
        "obj.logo" to Switch("后车标灯打开", "后车标灯关闭"),
        "obj.drl" to Switch("打开日行灯", "关闭日行灯", askOff = true),
        "obj.ambient" to Switch("氛围灯打开", "氛围灯关闭"),
        "obj.beam" to Switch("UNSUPPORTED:high_beam", "UNSUPPORTED:high_beam"),
        "obj.lowbeam" to Switch("UNSUPPORTED:low_beam", "UNSUPPORTED:low_beam"),
        "obj.fog" to Switch("UNSUPPORTED:fog_light", "UNSUPPORTED:fog_light"),
        "obj.cabin" to Switch("打开车内灯", "关闭车内灯"),
    )
    private val LIGHTS = listOf("obj.cabin", "obj.ambient", "obj.drl")

    /** What a driver asks for by name alone: "awaryjne!", "światła dzienne poproszę". */
    private val BARE = setOf("obj.hazard", "obj.drl", "obj.cabin", "obj.ambient", "obj.hud")
    private val AMBIENT_LEVELS = 1..3

    /** Words that may stand next to a switch without naming another one. */
    private val COMPANIONS = setOf("obj.lights", "obj.lamp", "obj.nav", "obj.car", "obj.mode", "obj.here")

    fun read(f: Frame, names: Map<String, List<String>>): Sense? {
        val bare = !f.hasAct && (f.ids - "obj.lights").singleOrNull() in BARE
        val on = turned(f, bare)
        val named = ALL.keys.filter { it in f && !(it == "obj.ambient" && "obj.logo" in f) }
        return when {
            named.isEmpty() -> if (on == null || f.hasDegree) null else unnamed(f, on, names)
            !f.only(COMPANIONS + named + "obj.ambient") -> null
            f.hasDegree -> if (named.singleOrNull() == "obj.ambient" && on != false) brightness(f) else null
            on == null -> null
            else -> switched(named.map { ALL.getValue(it) }, on, ask = bare && "obj.hazard" !in f)
        }
    }

    /** On, off, or null when the words say neither or both. */
    private fun turned(f: Frame, bare: Boolean): Boolean? {
        val off = f.any("act.off", "act.close", "act.hide", "act.quit", "st.off")
        val on = bare || f.any("act.on", "act.set", "act.show", "act.open", "act.run", "act.play", "st.on", "act.aim")
        return on.takeIf { on != off }
    }

    private fun switched(parts: List<Switch>, on: Boolean, ask: Boolean): Sense {
        val results = parts.map { it.turned(on) }
        return Sense.Do(results.singleOrNull() ?: Results.join(results), ask || parts.any { if (on) it.askOn else it.askOff })
    }

    private fun unnamed(f: Frame, on: Boolean, names: Map<String, List<String>>): Sense? = when {
        "obj.lamp" in f && f.only("obj.lamp", "obj.car", "obj.here") && "is.many" !in f -> Sense.Do(ALL.getValue("obj.cabin").turned(on))
        f.any("obj.lights", "obj.lamp") && f.only("obj.lights", "obj.lamp", "obj.car", "obj.all") -> Sense.Pick(LIGHTS.map { id ->
            ChoiceOption(names.getValue(id), Results.commands(ALL.getValue(id).turned(on)))
        })
        "obj.nav" in f && f.only("obj.nav") -> Sense.Do(if (on) ParseResult.OpenNavigator else ParseResult.CloseNavigator)
        else -> null
    }

    private fun brightness(f: Frame): Sense? {
        val level = f.number ?: if ("amt.max" in f) AMBIENT_LEVELS.last else if ("amt.min" in f) AMBIENT_LEVELS.first else return null
        return if (level in AMBIENT_LEVELS && !f.percent) run("氛围灯亮度${level}档") else null
    }
}
