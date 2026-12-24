package com.bydmate.app.voice.session

import com.bydmate.app.voice.VoiceEarcon
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceRefusal
import com.bydmate.app.voice.VoiceRefusalText
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.run.LocalTexts
import com.bydmate.app.voice.run.Outcome
import com.bydmate.app.voice.run.OutcomeSpeech

/** Tells the driver what came of a phrase: one sound, one state and one sentence; the journal gets every part. */
internal class LocalReport(private val host: TurnHost, private val earcon: VoiceEarcon, clock: () -> Long) {
    private val hints = VoiceRefusalText.HintGate(clock)

    /** [text]: the sentence when it is not the usual one about [outcomes]. */
    suspend fun tell(outcomes: List<Outcome>, said: Said, canUndo: Boolean, text: String = OutcomeSpeech.all(outcomes, host.language)) {
        val refused = outcomes.any { it is Outcome.Refused }
        val noData = outcomes.any { it is Outcome.NoData }
        val failed = refused || noData
        if (failed) earcon.fail() else earcon.ok()
        host.show(when {
            refused -> VoiceUiState.Blocked(text, said.text)
            noData && outcomes.all { it is Outcome.NoData } -> VoiceUiState.NoData(said.text, text)
            else -> VoiceUiState.Done(said.text, text, canUndo)
        })
        record(outcomes, said, host.language, sentence = text)
        host.announce(text, text, done = !failed)
        if (outcomes.any { it is Outcome.Done && it.closes }) host.endAfterReply(SessionStop.PLAY_MUSIC)
    }

    /** [sentence]: what was said about all of them. */
    fun record(outcomes: List<Outcome>, said: Said, language: VoiceLanguage, sentence: String) {
        for (outcome in outcomes) {
            val answer = if (outcomes.size == 1) sentence else OutcomeSpeech.one(outcome, language)
            host.record(entry(outcome, said).copy(answer = answer), "Local: cmd=${outcome.label} transcript=\"${said.text}\"")
        }
    }

    private fun entry(outcome: Outcome, said: Said): VoiceJournalEntry {
        val entry = said.entry(outcome.label, when (outcome) {
            is Outcome.Done, is Outcome.Told -> VoiceJournalEntry.Outcome.OK
            is Outcome.NoData -> VoiceJournalEntry.Outcome.NOT_UNDERSTOOD
            is Outcome.Refused -> VoiceJournalEntry.Outcome.BLOCKED
        }).copy(route = outcome.route)
        return when (outcome) {
            is Outcome.Refused -> entry.copy(reason = outcome.reason ?: outcome.text, refusal = outcome.code)
            is Outcome.NoData -> entry.copy(refusal = VoiceRefusal.VALUE_UNKNOWN)
            else -> entry
        }
    }

    /** [aloud]: the driver was surely talking to the assistant; otherwise it may be the radio, and only the card tells.
     *  [again]: it is what the driver said when asked to say it another way. */
    suspend fun notUnderstood(said: Said, aloud: Boolean, again: Boolean) {
        host.show(VoiceUiState.NotUnderstood(said.text))
        val lang = host.language
        val nothingSaid = VoiceLangPack.of(lang)?.words(said.text).isNullOrEmpty()   // fillers alone
        val text = when {
            again -> LocalTexts.stillNotUnderstood(lang)
            aloud && hints.take() -> "${lang.notUnderstood}. ${VoiceRefusalText.hint(lang)}"
            else -> LocalTexts.sayAgain(lang)
        }
        host.record(said.entry(VoiceJournalEntry.Route.REFUSED, VoiceJournalEntry.Outcome.NOT_UNDERSTOOD)
            .copy(refusal = if (nothingSaid) VoiceRefusal.ASR_EMPTY else VoiceRefusal.UNRECOGNIZED),
            "Not understood: aloud=$aloud")
        if (!aloud) return earcon.missed()
        earcon.fail()
        host.announce(text, text)
    }
}
