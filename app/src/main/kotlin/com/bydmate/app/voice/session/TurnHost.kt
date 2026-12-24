package com.bydmate.app.voice.session

import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceUiState

/** What the driver said, or touched ([touched]), and how long it took to recognize. */
internal class Said(val text: String, val decodeMs: Long, val touched: Boolean = false) {
    /** The journal detail; the decode latency is measured on the car from it. */
    val detail: String get() = "$text decodeMs=$decodeMs"

    fun entry(route: VoiceJournalEntry.Route, outcome: VoiceJournalEntry.Outcome) =
        VoiceJournalEntry(transcript = text, route = route, detail = detail, outcome = outcome, asrMs = decodeMs)

    /** Journal entry of a built-in command outcome. */
    fun entry(command: String, outcome: VoiceJournalEntry.Outcome) = entry(VoiceJournalEntry.Route.NLU, outcome).copy(command = command)
}

/** What was shown and said last, and the language it was said in. */
internal class LastReply(val overlay: String, val spoken: String, val language: VoiceLanguage)

/** The voice session as those who carry out its turns see it. */
internal interface TurnHost {
    /** The language of this turn's replies. */
    val language: VoiceLanguage

    /** The last thing said in this conversation, null when nothing was. */
    val lastReply: LastReply?

    /** From now on this turn replies in [language]: a text said again needs the voice it had. */
    fun replyIn(language: VoiceLanguage)

    fun show(state: VoiceUiState)

    /** Shows what the session waits for now: a phrase, or the answer to the open question. */
    fun showWaiting()

    /** Trace event of the phrase: where it went (never what was said); the cause of the turn. */
    fun heard(decodeMs: Long, route: String, why: String? = null)

    fun record(entry: VoiceJournalEntry, logMsg: String)

    /** Shows [overlay] and says [spoken]; [done]: the conversation may close after it. */
    suspend fun announce(overlay: String, spoken: String, done: Boolean = false)

    /** Ends the conversation at once. */
    fun end(stop: SessionStop)

    /** Ends the conversation once the reply is heard. */
    fun endAfterReply(stop: SessionStop)
}
