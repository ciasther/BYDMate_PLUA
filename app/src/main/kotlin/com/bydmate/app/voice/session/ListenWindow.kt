package com.bydmate.app.voice.session

import com.bydmate.app.voice.VoiceLanguage

/**
 * How long the session waits in silence for the driver. PL/UK wait differently for the first
 * phrase, a follow-up and an answer, and noise without words only pauses the count: without
 * recognized words the wait never exceeds twice the window. Other languages keep one long window
 * that speech starts over. Counted in captured sound, so a frame that waited for a decode still
 * counts once. Not thread-safe: the session's collector only.
 */
internal class ListenWindow(private val language: VoiceLanguage) {
    enum class Kind(val localMs: Long) { FIRST(12_000L), FOLLOW_UP(10_000L), ANSWER(15_000L) }

    var windowMs: Long = lengthOf(Kind.FIRST)
        private set
    private var silentMs = 0L
    private var heardMs = 0L
    private var lastTickMs = 0L

    val remainingMs: Long get() = (windowMs - silentMs).coerceAtLeast(0L)
    val isOver: Boolean get() = silentMs >= windowMs || (language.localOnly && heardMs >= windowMs * MAX_WINDOWS)

    /** A full window of [kind] from now. */
    fun restart(kind: Kind) {
        windowMs = lengthOf(kind)
        silentMs = 0L
        heardMs = 0L
    }

    /** Words were recognized. */
    fun words() {
        silentMs = 0L
        heardMs = 0L
    }

    /** Cloud sessions can report speech on noise that turns out to hold no words, so only
     *  recognized words start their count over. */
    fun speechStart() {
        lastTickMs = 0L
        if (language.offline && !language.localOnly) silentMs = 0L
    }

    /** [frameMs] of sound reached the recognizer. */
    fun frame(frameMs: Long) {
        heardMs += frameMs
    }

    /** The recognizer's tick, cumulative since the last speech; [counts]: false while a turn is being carried out. */
    fun tick(cumulativeMs: Long, counts: Boolean) {
        val stepMs = if (cumulativeMs >= lastTickMs) cumulativeMs - lastTickMs else cumulativeMs
        lastTickMs = cumulativeMs
        if (counts) silentMs += stepMs
    }

    private fun lengthOf(kind: Kind): Long = if (language.localOnly) kind.localMs else OTHER_LANGUAGES_MS

    private companion object {
        const val OTHER_LANGUAGES_MS = 30_000L
        const val MAX_WINDOWS = 2
    }
}
