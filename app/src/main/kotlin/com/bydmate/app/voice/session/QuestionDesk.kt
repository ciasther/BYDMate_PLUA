package com.bydmate.app.voice.session

import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceQuestion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/** An open question: what the driver sees ([question]) and what the answer does ([kind]). */
internal class Asked(
    val question: VoiceQuestion,
    val kind: PendingKind,
    /** The language it was asked in. */
    val language: VoiceLanguage,
    /** The settings language then: the question dies with it. */
    val base: VoiceLanguage,
    val atMs: Long,
    /** It was already asked again after an answer nobody could understand. */
    val repeated: Boolean = false,
)

/** The one question that waits for an answer. Only one [take] of a question succeeds, so voice and
 *  touch can never both answer it. */
internal class QuestionDesk(private val clock: () -> Long) {
    private val ids = AtomicLong()
    private val open = AtomicReference<Asked?>(null)
    private val _question = MutableStateFlow<VoiceQuestion?>(null)
    val question: StateFlow<VoiceQuestion?> = _question.asStateFlow()

    /** When a question was last kept open without a word: only the wait for its answer starts over. */
    @Volatile private var keptAtMs = Long.MIN_VALUE

    val current: Asked? get() = open.get()

    /** Replaces whatever was asked before. */
    fun ask(kind: PendingKind, wording: QuestionWording, language: VoiceLanguage, base: VoiceLanguage): Asked {
        val question = VoiceQuestion(ids.incrementAndGet(), wording.text, wording.kind, wording.options)
        return Asked(question, kind, language, base, clock()).also(::put)
    }

    /** The same question goes on waiting, from now. */
    fun askAgain(asked: Asked, repeated: Boolean): Asked =
        Asked(asked.question, asked.kind, asked.language, asked.base, clock(), repeated).also(::put)

    /** Puts [asked] back unspoken: it was heard when it was, so an answer begun in the meantime still counts. */
    fun keep(asked: Asked) {
        keptAtMs = clock()
        put(asked)
    }

    fun take(asked: Asked): Boolean = open.compareAndSet(asked, null).also { if (it) _question.value = null }

    fun clear() {
        open.set(null)
        _question.value = null
    }

    /** The question still waiting; one asked or last spoken ([spokenAtMs]) too long ago, or under
     *  another settings language than [base], is dropped here. */
    fun waiting(base: VoiceLanguage, spokenAtMs: Long): Asked? {
        val asked = open.get() ?: return null
        if (asked.base == base && clock() - maxOf(asked.atMs, spokenAtMs, keptAtMs) <= MAX_WAIT_MS) return asked
        take(asked)
        return null
    }

    private fun put(asked: Asked) {
        open.set(asked)
        _question.value = asked.question
    }

    private companion object {
        // Twice the answer window: the longest a session can wait with noise in between.
        const val MAX_WAIT_MS = 30_000L
    }
}
