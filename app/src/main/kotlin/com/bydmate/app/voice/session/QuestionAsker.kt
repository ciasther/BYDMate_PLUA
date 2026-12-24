package com.bydmate.app.voice.session

import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceEarcon
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceRefusal
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.guess.OfferTexts

/** Puts the assistant's questions to the driver, Polish and Ukrainian. */
internal class QuestionAsker(
    private val host: TurnHost,
    private val desk: QuestionDesk,
    private val gate: VoiceGate,
    private val earcon: VoiceEarcon,
    private val base: () -> VoiceLanguage,
) {
    /** Numbers in a row the car cannot be set to, given to the open question. */
    private var outOfRangeCount = 0

    /** The last question and what was said about it last: that may name more than the card. */
    private var last: Asked? = null
    private var spoken = ""

    /** [text]: the question when it is not the usual one of its kind. */
    suspend fun ask(kind: PendingKind, said: Said, text: String? = null) {
        outOfRangeCount = 0
        val lang = host.language
        val usual = SessionTexts.question(kind, requireNotNull(VoiceLangPack.of(lang)), gate.vehicleSnapshot()?.acTemp)
        val wording = if (text == null) usual else QuestionWording(text, usual.kind, usual.options)
        val asked = desk.ask(kind, wording, lang, base())
        host.record(said.entry(VoiceJournalEntry.Route.NLU, VoiceJournalEntry.Outcome.NOT_UNDERSTOOD)
            .copy(refusal = VoiceRefusal.ASKED, answer = wording.spoken),
            "Question asked: ${wording.kind} transcript=\"${said.text}\"")
        say(asked, wording.spoken)
    }

    /** The driver did not catch [asked]: the same once more, which is no failed answer. The text said. */
    suspend fun repeat(asked: Asked): String {
        host.replyIn(asked.language)
        say(desk.askAgain(asked, asked.repeated), spoken)
        return spoken
    }

    /** The last question if it is no longer open but nothing was said after it: it ran out of time or ended in silence. */
    fun expired(): Asked? = last?.takeIf { it.base == base() && host.lastReply?.spoken == spoken }

    /** The answer to [asked] was not understood, or is a number the car cannot be set to: after [MAX_OUT_OF_RANGE] of
     *  those in a row the question is given up. */
    suspend fun again(asked: Asked, outOfRange: Boolean = false) {
        outOfRangeCount = if (outOfRange) outOfRangeCount + 1 else 0
        if (outOfRangeCount >= MAX_OUT_OF_RANGE) return decline(asked.kind)
        val slot = (asked.kind as? PendingKind.Number)?.slot?.takeIf { outOfRange }
        val text = if (slot == null) SessionTexts.askAgain(asked) else SessionTexts.range(slot, asked.language)
        say(desk.askAgain(asked, repeated = asked.repeated || !outOfRange), text)
    }

    /** The buttons are up before the question is spoken. */
    private suspend fun say(asked: Asked, text: String) {
        last = asked
        spoken = text
        host.show(VoiceUiState.Asking(asked.question))
        earcon.ask()
        host.announce(text, text)
    }

    /** [kind]: what was refused. After offers the driver still wants something: the conversation goes on. */
    suspend fun decline(kind: PendingKind? = null) {
        desk.clear()
        host.showWaiting()
        val offers = kind is PendingKind.Offers
        val text = if (offers) OfferTexts.declined(host.language) else SessionTexts.declined(host.language)
        host.announce(text, text, done = !offers)
    }

    private companion object {
        const val MAX_OUT_OF_RANGE = 3
    }
}
