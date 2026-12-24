package com.bydmate.app.voice.guess

import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.ActionDispatcher.BlockReason
import com.bydmate.app.data.automation.AppActions
import com.bydmate.app.voice.CommandSpeech
import com.bydmate.app.voice.NEVER_SUGGESTED_COMMANDS
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.free.LocalUnderstanding
import com.bydmate.app.voice.free.Results
import com.bydmate.app.voice.free.Understanding

/** One thing the driver may have meant: [label] names it, choosing it runs [result], the meaning of [phrase]. */
internal class Offer(
    val label: String,
    val phrase: String,
    val result: ParseResult,
    val share: Float,
    /** The choice may be remembered: the next time it is done without asking. */
    val learnable: Boolean,
)

/** Turns guesses into offers. The rules say what a guessed phrase means, never the guesser. */
internal class OfferMaker(private val guesser: () -> PhraseGuesser) {
    private val understanding = LocalUnderstanding()

    /** At most [MAX_OFFERS] different things, best first; empty when nothing sensible comes to mind. Never throws. */
    fun offers(text: String, language: VoiceLanguage): List<Offer> = runCatching {
        val nothingSaid = VoiceLangPack.of(language)?.takeIf { language.localOnly }?.words(text).isNullOrEmpty()
        if (nothingSaid) return emptyList()
        guesser().guess(text, language).asSequence().mapNotNull { offer(it, language) }
            .distinctBy { it.result }.distinctBy { it.label }.take(MAX_OFFERS).toList()
    }.getOrDefault(emptyList())

    private fun offer(guess: Guess, language: VoiceLanguage): Offer? {
        val meaning = understanding.understand(guess.phrase, language)
        val result = when (meaning) {
            is Understanding.Run -> meaning.result
            is Understanding.Confirm -> meaning.result
            else -> return null
        }
        if (isNeverOffered(result)) return null
        val label = CommandSpeech.offer(result, language) ?: return null
        return Offer(label, guess.phrase, result, guess.share, meaning is Understanding.Run && !isAskedEachTime(result))
    }

    /** What the dispatcher forbids and what is never a "did you mean": unlocking, trunks, drive modes, the
     *  spoiler, daytime lights off, the sentry off. The driver has to ask for these in words the rules know. */
    private fun isNeverOffered(result: ParseResult): Boolean =
        result == SENTRY_OFF || (result as? ParseResult.Sequence)?.parts.orEmpty().any(::isNeverOffered) ||
            Results.commands(result).any { it in NEVER_OFFERED || isForbidden(it) }

    private fun isForbidden(command: String): Boolean =
        ActionDispatcher.speedOnlyBlockReason(command, speed = 0) == BlockReason.Forbidden

    /** Offered but not remembered: opening several windows at once, and an undo, which would take back the lesson itself. */
    private fun isAskedEachTime(result: ParseResult): Boolean =
        result == ParseResult.Undo || (result as? ParseResult.Sequence)?.parts.orEmpty().any(::isAskedEachTime) ||
            Results.commands(result).any { WINDOWS in it && !it.endsWith(CLOSED) }

    private companion object {
        const val MAX_OFFERS = 3
        const val WINDOWS = "车窗"
        const val CLOSED = "关闭"
        val NEVER_OFFERED = NEVER_SUGGESTED_COMMANDS + "尾翼自动模式"
        val SENTRY_OFF = AppActions.voice("sentry_off")?.let { ParseResult.AppAction(it) }
    }
}
