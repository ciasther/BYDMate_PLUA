package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** Volume and the player. */
internal object SoundSense {
    private const val SCALE = 100
    private const val QUIET = 10
    private val LOUDER = setOf("cmp.louder", "act.more", "act.up", "cmp.more", "cmp.stronger")
    private val QUIETER = setOf("cmp.quieter", "act.less", "act.down", "cmp.less", "cmp.weaker")

    fun volume(f: Frame): Sense? {
        val way = f.direction(LOUDER, QUIETER)
        val music = f.any("obj.music", "obj.track") && (way != 0 || f.any("amt.max", "amt.min", "amt.half"))
        val sound = music || f.any("obj.volume", "cmp.louder", "cmp.quieter", "act.mute", "act.unmute")
        return when {
            !sound || !f.only("obj.volume", "obj.music", "obj.track", "obj.all") || f.places.isNotEmpty() -> null
            f.number != null -> byNumber(f, way)
            else -> (if (f.hasDegree && "act.mute" !in f) null else switched(f)) ?: inWords(f, way)
        }
    }

    private fun switched(f: Frame): Sense? {
        val named = "obj.volume" in f
        return when {
            "act.unmute" in f -> volume("unmute")
            "act.mute" in f || (named && f.any("act.off", "act.quit")) -> volume("mute")
            named && "act.on" in f -> volume("unmute")
            else -> null
        }
    }

    private fun inWords(f: Frame, way: Int): Sense? = when {
        "amt.half" in f -> volume("50%")
        "amt.max" in f -> Sense.Do(ParseResult.Volume("$SCALE%"), ask = true)
        "amt.min" in f -> Sense.Do(ParseResult.Volume("$QUIET%"), ask = true)
        way != 0 -> volume(signed(if ("amt.much" in f) 3 * way else way))
        else -> null
    }

    private fun volume(payload: String): Sense = Sense.Do(ParseResult.Volume(payload))

    private fun signed(n: Int): String = if (n > 0) "+$n" else "$n"

    /** "o pięć" and a bare "głośniej pięć" change the volume, "na pięć" sets it. */
    private fun byNumber(f: Frame, way: Int): Sense? {
        val n = requireNotNull(f.number)
        return when {
            n > SCALE || f.half || "unit.minus" in f -> null
            f.delta || (way != 0 && !f.percent && (stepped(f) || !f.any("unit.to", "is.over"))) -> volume(signed(n * way)).takeIf { way != 0 && n > 0 }
            f.percent -> volume("$n%")
            else -> volume("$n")
        }
    }

    /** "na cztery kreski w dół", "plus dziesięć do dźwięku" */
    private fun stepped(f: Frame): Boolean = ("unit.level" in f && f.any("act.down", "act.up")) || "cmp.more" in f

    fun player(f: Frame): Sense? {
        if (!f.only("obj.music", "obj.track") || f.places.isNotEmpty() || f.number != null) return null
        val named = f.any("obj.music", "obj.track")
        return when {
            "act.next" in f -> media("next")
            "act.prev" in f -> media("prev")
            !named -> if ("act.stop" in f && f.acts.size == 1) media("pause") else null
            f.any("act.stop", "act.off", "act.quit") -> media("pause")
            "obj.music" in f && f.any("act.play", "act.on", "act.set", "act.run") -> Sense.Do(ParseResult.Music)
            else -> null
        }
    }

    private fun media(name: String): Sense = Sense.Do(ParseResult.Media(name))
}
