package com.bydmate.app.voice.session

import com.bydmate.app.voice.free.TurnMemory

/** The last thing the assistant did, so that "a bit more" or "the back one too" has something to refer to.
 *  Outlives the conversation; only another thing done replaces it. */
internal class TurnRecall(private val clock: () -> Long) {
    private class Kept(val memory: TurnMemory, val atMs: Long)

    @Volatile private var kept: Kept? = null

    fun keep(memory: TurnMemory) {
        kept = Kept(memory, clock())
    }

    fun recall(): TurnMemory? = kept?.takeIf { clock() - it.atMs <= MAX_AGE_MS }?.memory

    private companion object {
        const val MAX_AGE_MS = 60_000L
    }
}
