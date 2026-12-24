package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** Which way a result moves the things of the car: 1 on or open, -1 off or closed. Pure. */
internal object Moves {
    private val MUTE = ParseResult.Volume("mute")
    private val UNMUTE = ParseResult.Volume("unmute")
    private val PLAYED = setOf(ParseResult.Media("play"), ParseResult.Music)
    private val STARTS = setOf("act.on", "act.set", "act.aim", "act.open")

    fun parts(result: ParseResult): List<ParseResult> = when (result) {
        is ParseResult.Sequence -> result.parts.flatMap(::parts)
        is ParseResult.Command -> result.commands.map { ParseResult.Command(listOf(it)) }
        else -> listOf(result)
    }

    /** Which way [result] moves something that is named; 0 when it moves nothing like that. */
    fun way(result: ParseResult, ids: Set<String>): Int = when (result) {
        ParseResult.Music, is ParseResult.PlayMusic, is ParseResult.Media -> if (ids.any { it in Direction.MUSIC }) played(result) else 0
        is ParseResult.Volume -> if ("act.mute" in ids) muted(result) else 0
        is ParseResult.Command -> result.command?.let(CommandShape::frame)?.let { switched(it, ids) } ?: 0
        is ParseResult.AppAction -> CommandShape.switch(result)?.let { switched(it, ids) } ?: 0
        else -> 0
    }

    private fun played(result: ParseResult): Int = if (result == Direction.PAUSE) -1 else if (result is ParseResult.PlayMusic || result in PLAYED) 1 else 0

    private fun muted(result: ParseResult): Int = if (result == MUTE) 1 else if (result == UNMUTE) -1 else 0

    fun switched(f: Frame, ids: Set<String>): Int {
        val same = f.objects.any { it in ids && it != "obj.mode" } || (f.any(Direction.AIR) && ids.any { it in Direction.AIR })
        return when {
            !same || f.any("obj.manual", "obj.auto") -> 0
            // "zamknij obieg" is the inner one.
            f.any("obj.inner", "obj.outer") && ids.none { it == "act.off" || it == "act.quit" } -> 0
            f.any("act.off", "act.close") -> -1
            f.any(STARTS) -> 1
            else -> 0
        }
    }
}
