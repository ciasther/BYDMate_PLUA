package com.bydmate.app.voice

import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.guess.Lessons
import com.bydmate.app.voice.guess.OfferTexts
import com.bydmate.app.voice.run.LocalNameTexts
import com.bydmate.app.voice.run.Outcome
import com.bydmate.app.voice.run.OutcomeSpeech
import com.bydmate.app.voice.session.LocalReport
import com.bydmate.app.voice.session.QuestionAsker
import com.bydmate.app.voice.session.Said
import com.bydmate.app.voice.session.SessionStop
import com.bydmate.app.voice.session.TurnHost

/** Does what a Polish or Ukrainian phrase was understood as, asking first where only the driver can decide, and reports it. */
internal class LocalDoer(
    private val host: TurnHost,
    private val asker: QuestionAsker,
    private val report: LocalReport,
    private val work: LocalWork,
    private val lessons: Lessons,
) {
    val courtesy = LocalCourtesy(host, asker, work, lessons)
    val memory: TurnMemory? get() = work.memory

    /** The button of a "which one?": an automation or vehicle commands. */
    suspend fun chosen(option: ChoiceOption, said: Said) {
        val rule = work.runner.rules.chosen(option)
        if (rule == null) perform(ParseResult.Command(option.commands), said) else fire(rule, said)
    }

    suspend fun fire(rule: VoiceAutomationMatch, said: Said) = finish(listOf(work.fire(rule, host.language, said.text)), said)

    /** False when there was nothing to carry out. [phrase]: the words that asked for it, when they came before a question; [confirmed]: the driver said yes to exactly this. */
    suspend fun perform(result: ParseResult, said: Said, phrase: String = said.text, confirmed: Boolean = false): Boolean {
        when (result) {
            ParseResult.Undo -> undo(said)
            ParseResult.Cancel -> asker.decline()
            ParseResult.End -> host.end(SessionStop.ASKED_TO)
            is ParseResult.Choice -> asker.ask(PendingKind.Choice(result.options, host.language), said)
            else -> return askedFirst(result, said, confirmed) || carryOut(result, said, phrase, confirmed)
        }
        return true
    }

    private suspend fun carryOut(result: ParseResult, said: Said, phrase: String, confirmed: Boolean): Boolean {
        host.show(VoiceUiState.Working(said.text))
        val outcomes = work.run(result, host.language, phrase, confirmed)
        if (outcomes.isEmpty()) return false
        finish(outcomes, said)
        if (result is ParseResult.Sequence && ParseResult.End in result.parts) host.endAfterReply(SessionStop.ASKED_TO)
        return true
    }

    /** What only the driver can decide: which of the automations of one name, or whether a saved place may be moved. */
    private suspend fun askedFirst(result: ParseResult, said: Said, confirmed: Boolean): Boolean {
        val lang = host.language
        if (result is ParseResult.RunRule) {
            val options = work.runner.rules.choice(result.name) ?: return false
            asker.ask(PendingKind.Choice(options, lang), said)
            return true
        }
        if (result !is ParseResult.SavePlace || confirmed || !work.placeExists(result.name)) return false
        ask(PendingKind.Suggest(said.text, result, lang), said)
        return true
    }

    /** A yes to moving a saved place counts only when that is what was asked. */
    suspend fun ask(kind: PendingKind, said: Said) {
        val place = ((kind as? PendingKind.Suggest)?.result as? ParseResult.SavePlace)?.name?.takeIf { work.placeExists(it) }
        asker.ask(kind, said, place?.let { LocalNameTexts.replacePlace(host.language, it) })
    }

    private suspend fun finish(outcomes: List<Outcome>, said: Said) {
        val done = outcomes.any { it is Outcome.Done }
        val learned = lessons.settle(done)
        val text = OutcomeSpeech.all(outcomes, host.language)
        report.tell(outcomes, said, canUndo = learned || (work.canUndo && done),
            text = if (learned) "${text.trimEnd('.')}. ${OfferTexts.willRemember(host.language)}" else text)
    }

    /** Takes back the last thing done, through the same gates as any command. */
    suspend fun undo(said: Said) {
        val (outcomes, text) = takeBack(host.language)
        report.tell(outcomes, said, canUndo = false, text = text)
    }

    /** What came of it and what to say. A phrase remembered with the last thing done is forgotten with it; when
     *  that thing changed nothing or cannot be undone, only the phrase goes and what was done before stays. */
    private suspend fun takeBack(language: VoiceLanguage): Pair<List<Outcome>, String> {
        val changed = lessons.forget()
        if (changed == false || (changed == true && !work.canUndo)) {
            val text = OfferTexts.forgotten(language)
            return listOf(Outcome.Told("forget_phrase", text)) to text
        }
        val outcomes = work.undo(language)
        return outcomes to work.undoText(outcomes, language)
    }

    /** The same by touch when no conversation is on: the text for the card, null when there is nothing to take back. */
    suspend fun undoQuietly(said: Said, language: VoiceLanguage): String? {
        if (!work.canUndo && !lessons.isKept) return null
        val (outcomes, text) = takeBack(language)
        report.record(outcomes, said, language, text)
        return text
    }
}
