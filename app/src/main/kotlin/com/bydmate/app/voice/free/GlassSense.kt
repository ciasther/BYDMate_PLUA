package com.bydmate.app.voice.free

/** The heated windows: the windshield defrost and the rear one. */
internal object GlassSense {
    private const val DEFROST = "吹前挡"
    private val SWITCHES = setOf("act.on", "act.set", "act.off", "act.quit", "act.stop")

    /** The rear window is heated together with the mirrors. */
    fun rearWindow(f: Frame): Sense? {
        val window = (f.any(Rear.GLASS) || "act.defog" in f) && f.places.isNotEmpty() && f.places.all { "at.rear" in it } && f.number == null && !(f.any(MOVES) && f.any("obj.windows"))
        val warmed = f.any(WARMING) || "act.defog" in f
        if (!window || !warmed || !f.only(Rear.GLASS + "obj.heat" + "obj.mirrors")) return null
        return run(if (f.any(TURN_OFF)) Rear.OFF else Rear.ON)
    }

    /** Heating or drying the windshield is the defrost button; only "blowing at it" is a direction. */
    fun defrost(f: Frame): Sense? {
        val misted = "act.defog" in f && f.number == null && f.only("obj.glass", "obj.window", "obj.windows") && f.places.none { "at.rear" in it }
        val heated = "obj.glass" in f && f.any("act.heat", "obj.heat", "act.on", "act.off", "act.quit") &&
            f.only("obj.glass", "obj.heat") && "act.aim" !in f || panes(f)
        val stopped = "obj.glass" in f && f.any(TURN_OFF) && f.only("obj.glass", "obj.fan", "obj.blow", "obj.heat")
        if (!misted && !heated && !stopped) return null
        return run(if (f.any(TURN_OFF)) "关闭$DEFROST" else DEFROST)
    }

    /** "włącz ogrzewanie szyb", "увімкни обдув вікон" */
    private fun panes(f: Frame): Boolean = f.any("obj.window", "obj.windows") && f.any("obj.heat", "obj.fan") && f.places.isEmpty() && !f.hasDegree &&
        f.only("obj.window", "obj.windows", "obj.heat", "obj.fan") && f.hasAct && f.acts.all { it in SWITCHES }
}
