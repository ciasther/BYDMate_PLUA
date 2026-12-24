package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VehicleQuestion

/** "wszystko zamknięte", "klima włączona": how things are, never a wish to change them. Pure. */
internal object StateSense {
    private val STATES = setOf("st.open", "st.closed", "st.on", "st.off")
    private val WISHES = setOf("is.wish", "is.want", "is.rather", "is.keep")

    /** True when [f] only tells a state; [lexemes] are its words. */
    fun tells(f: Frame, lexemes: List<Lexeme>): Boolean =
        !f.hasAct && f.any(STATES) && (lexemes.any { "is.if" in it || "is.q" in it } || (!f.hasDegree && lexemes.none { it.any(WISHES) }))

    /** The answer about what [f] names; null when the car cannot tell. */
    fun read(f: Frame): Sense? = question(f)?.let { Sense.Do(ParseResult.Ask(it)) }

    private fun question(f: Frame): VehicleQuestion? = when {
        f.any("st.open", "st.closed") -> opened(f)
        "obj.wheel" in f -> VehicleQuestion.WHEEL_HEAT_STATE
        f.any("obj.seat", "obj.seats") -> VehicleQuestion.SEATS_STATE
        "obj.ac" in f -> VehicleQuestion.CLIMATE_STATE
        f.any("obj.lights", "obj.lamp", "obj.drl", "obj.cabin", "obj.ambient") -> VehicleQuestion.LIGHTS_STATE
        else -> null
    }

    private fun opened(f: Frame): VehicleQuestion? = when {
        f.any("obj.car", "obj.door", "obj.lock") -> VehicleQuestion.LOCKED
        f.any("obj.window", "obj.windows") && "obj.roof" !in f -> VehicleQuestion.WINDOWS_STATE
        f.any("obj.all", "obj.roof", "obj.trunk", "obj.frunk") -> VehicleQuestion.ALL_CLOSED
        else -> null
    }
}
