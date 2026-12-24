package com.bydmate.app.voice.session

import com.bydmate.app.voice.ParseResult
import java.util.concurrent.atomic.AtomicReference

/** What takes back the last thing done. Outlives the conversation; good for one use within [MAX_AGE_MS]. */
internal class UndoSlot(private val clock: () -> Long) {
    class Kept(val back: ParseResult, val atMs: Long)

    private val kept = AtomicReference<Kept?>(null)

    /** Something new was done; [back]: null when it cannot be taken back, so an older undo is gone too. */
    fun keep(back: ParseResult?) = kept.set(back?.let { Kept(it, clock()) })

    val isKept: Boolean get() = kept.get()?.isFresh() == true

    fun take(): ParseResult? = kept.getAndSet(null)?.takeIf { it.isFresh() }?.back

    /** Takes the undo off while something new is done: cut short, that must not leave the older thing to take back. */
    fun lift(): Kept? = kept.getAndSet(null)

    /** Nothing was done after all: what [lift] took is back, as old as it was. */
    fun restore(lifted: Kept?) {
        kept.compareAndSet(null, lifted)
    }

    private fun Kept.isFresh(): Boolean = clock() - atMs <= MAX_AGE_MS

    private companion object {
        const val MAX_AGE_MS = 5 * 60_000L
    }
}
