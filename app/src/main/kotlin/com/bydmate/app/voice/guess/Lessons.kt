package com.bydmate.app.voice.guess

import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceLanguage

/** Remembers what the driver meant by the phrase an offer was chosen for, and forgets it again on an undo. */
internal class Lessons(private val store: () -> VoiceAliasStore?, private val clock: () -> Long) {
    private class Kept(val alias: VoiceAliasStore.Alias, val done: Boolean, val atMs: Long)

    private var fresh: VoiceAliasStore.Alias? = null
    @Volatile private var kept: Kept? = null

    /** The last thing done was a choice remembered not long ago: an undo forgets it too. */
    val isKept: Boolean get() = current() != null

    /** Saves [heard] as another way to say what [offer] does; without a word when the store refuses. */
    suspend fun learn(heard: String, offer: Offer, language: VoiceLanguage) {
        fresh = null
        kept = null
        val aliases = store()?.takeIf { offer.learnable } ?: return
        val saved = runCatching { aliases.add(heard, offer.phrase, language) == null }.getOrDefault(false)
        if (saved) fresh = VoiceAliasStore.Alias(heard.trim(), offer.phrase.trim(), language)
    }

    /** Something was carried out ([done]: it changed something). True when its phrase has just been remembered. */
    fun settle(done: Boolean): Boolean {
        kept = fresh?.let { Kept(it, done, clock()) }
        fresh = null
        return kept != null
    }

    /** The turn that made the choice is over: a phrase it did not get to [settle] is not the next command's. */
    fun drop() {
        fresh = null
    }

    /** Takes the last lesson back; null when there is none, else whether the choice had changed something. */
    suspend fun forget(): Boolean? {
        val last = current()
        kept = null
        if (last == null) return null
        runCatching { store()?.remove(last.alias) }
        return last.done
    }

    private fun current(): Kept? = kept?.takeIf { clock() - it.atMs <= MAX_AGE_MS }

    private companion object {
        /** As long as an undo is good for. */
        const val MAX_AGE_MS = 5 * 60_000L
    }
}
