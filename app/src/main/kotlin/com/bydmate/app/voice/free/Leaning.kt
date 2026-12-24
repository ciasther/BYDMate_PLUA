package com.bydmate.app.voice.free

/** Completes a clause with what the one before it said: "a pasażera", "mocniej", "na trzy". Pure. */
internal object Leaning {
    val HEATING = setOf("obj.heat", "obj.blow")
    private val BLOWN = setOf("obj.feet", "obj.face", "obj.glass")

    /** [frame] and [frame] leaning on [base], the likelier first. */
    fun candidates(frame: Frame, base: Frame?): List<Frame> {
        val complete = frame.hasAct && frame.hasObject && !frame.only(HEATING)
        val bare = !frame.hasAct && !frame.hasObject && frame.places.isEmpty()
        val leaned = base?.let { lean(frame, it) }
        return (if (complete || bare) listOf(frame, leaned) else listOf(leaned, frame)).filterNotNull()
    }

    /** [frame] with what it lacks taken from [base]. */
    fun lean(frame: Frame, base: Frame): Frame? = when {
        "is.also" in frame && frame.hasObject && "obj.fan" in base && frame.only(BLOWN) -> base.copy(ids = base.ids + frame.ids)
        // "grzanie" alone is the grzanie of what was just spoken of.
        frame.hasObject && frame.only(HEATING) && base.any(HEATING) && !base.only(HEATING) -> filled(frame, base, ownObject = false)
        frame.hasAct && frame.hasObject -> null
        // Nothing of its own: the last request is not to be repeated.
        empty(frame) -> null
        else -> filled(frame, base, ownObject = frame.hasObject)
    }

    private fun empty(f: Frame): Boolean = !f.hasAct && !f.hasObject && !f.hasDegree && f.places.isEmpty() && f.spared.isEmpty()

    private fun filled(frame: Frame, base: Frame, ownObject: Boolean): Frame {
        val taken = taken(frame, base, ownObject)
        // "відкрий моє вікно ... тепер запри"
        val shut = "act.shut" in frame && taken.any { it in Frame.CLOSED }
        return frame.copy(
            ids = if (shut) frame.ids - "act.lock" - "act.shut" + taken + "act.close" else frame.ids + taken,
            places = frame.places.ifEmpty { if (ownObject || frame.spared.isNotEmpty()) emptyList() else base.places },
            number = frame.number ?: base.number.takeIf { keepsAmount(frame) && it != 1 },
        )
    }

    private fun keepsAmount(f: Frame): Boolean = !f.hasDegree && !f.hasAct

    /** The concepts of [base] that [frame] lacks. */
    private fun taken(frame: Frame, base: Frame, ownObject: Boolean): Set<String> {
        val taken = LinkedHashSet<String>()
        val stops = base.any(TURN_OFF) && frame.hasDegree
        if (!frame.hasAct && !stops) taken += acts(frame, base, ownObject)
        // "włącz klimatyzację ... dwadzieścia jeden" sets, it does not switch on again.
        if (frame.number != null && "obj.ac" in base && taken.remove("act.on")) taken += "act.set"
        if (!ownObject) taken += base.objects
        if (keepsAmount(frame)) taken += base.ids.filter { it.startsWith("amt.") || it.startsWith("cmp.") || it.startsWith("unit.") }
        if (!frame.hasObject && "unit.degree" in base) taken += "unit.degree"
        return taken
    }

    /** "zamknij auto i bagażnik": the car is locked, the trunk is closed. */
    private fun acts(frame: Frame, base: Frame, ownObject: Boolean): Set<String> =
        if (ownObject && "act.lock" in base && frame.any(Frame.CLOSED)) base.acts - "act.lock" + "act.close" else base.acts
}
