package com.bydmate.app.voice.session

import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.voice.CommandSpeech
import com.bydmate.app.voice.NluOutcome
import com.bydmate.app.voice.NluParser
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceAutomationResolver
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceRefusal
import com.bydmate.app.voice.answers.VehicleAnswer
import com.bydmate.app.voice.answers.VehicleAnswers
import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.free.LocalUnderstanding
import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.free.Understanding
import com.bydmate.app.voice.free.Via
import com.bydmate.app.voice.free.WeakSign
import com.bydmate.app.voice.guess.OfferTexts

/** Finds out what one phrase asks for; carries nothing out. */
internal class PhraseResolver(
    private val automations: VoiceAutomationResolver,
    private val agent: AgentOrchestrator,
    private val aliases: () -> VoiceAliasStore?,
    private val answers: () -> VehicleAnswers?,
    names: () -> KnownNames,
) {
    private val understanding = LocalUnderstanding(names)

    /** Side-effect-free resolution of a transcript to an actionable command. Precedence:
     *  1. an unanswered clarifying question from the cloud agent outranks every local resolver: the
     *     phrase is the ANSWER ("водителя", "закрой все окна" to "что выполнять?") and must reach
     *     ask() verbatim. A question the agent asked after acting is not a clarification, see
     *     AgentOrchestrator.expectsFollowUp;
     *  2. an automation phrase equal to the whole utterance, word for word after normalization;
     *  3. PL/UK: [LocalUnderstanding]; other languages: the built-in NluParser on the full utterance;
     *  4. the agent (Resolution.None, with the parser's reason).
     *  An automation phrase goes first so the user can take over a phrase the parser gets wrong;
     *  it never fires from inside a longer utterance, so «открой окно» never swallows
     *  «открой окно наполовину», «не открывай окно» or «открой окно на палец». */
    suspend fun resolve(spoken: String, lang: VoiceLanguage, memory: TurnMemory? = null): Resolution {
        val followUp = !lang.localOnly && runCatching { agent.expectsFollowUp() }.getOrDefault(false)
        if (followUp) return Resolution.None(VoiceRefusal.AGENT_FOLLOWUP_WINDOW)
        val text = aliases()?.substitute(spoken, lang) ?: spoken
        automations.match(text)?.let { return Resolution.Auto(it) }
        if (lang.localOnly) return resolveLocally(text, spoken, lang, memory)
        return when (val o = NluOutcome.of(NluParser.parse(text, lang))) {
            is NluOutcome.Refused -> Resolution.None(o.reason)
            is NluOutcome.Understood -> (o.result as? ParseResult.Ask)?.let { answered(it, lang) } ?: Resolution.Do(o.result)
        }
    }

    /** A value the car does not report goes to the agent, never a made-up answer. */
    private suspend fun answered(ask: ParseResult.Ask, lang: VoiceLanguage): Resolution =
        when (val answer = answers()?.answer(ask.question, lang)) {
            is VehicleAnswer.Text -> Resolution.Answer(ask.question, answer.text)
            else -> Resolution.None(VoiceRefusal.VALUE_UNKNOWN)
        }

    private suspend fun resolveLocally(text: String, spoken: String, lang: VoiceLanguage, memory: TurnMemory?): Resolution =
        when (val meaning = understanding.understand(text, lang, memory)) {
            is Understanding.Run -> if (mayRun(meaning, spoken)) {
                Resolution.Do(meaning.result, meaning.via.takeIf { text == spoken })
            } else {
                confirm(meaning.result, meaning.via, text, lang)
            }
            is Understanding.Confirm -> confirm(meaning.result, meaning.via, text, lang)
            is Understanding.Which -> choice(meaning, lang)
            is Understanding.HowMuch -> Resolution.Ask(PendingKind.Number(meaning.slot))
            Understanding.None -> Resolution.None(VoiceRefusal.UNRECOGNIZED)
        }

    /** A near miss of a phrase of the driver's own automation is probably that phrase misheard: anything
     *  but the exact words of a command is asked about first. An answer to a question changes nothing. */
    private suspend fun mayRun(meaning: Understanding.Run, spoken: String): Boolean =
        meaning.via == Via.EXACT || meaning.via == Via.CONTEXT || meaning.result is ParseResult.Ask || !automations.isNear(spoken)

    /** "Włączyć" or "wyłączyć" is no choice while the thing has no name. */
    private fun choice(meaning: Understanding.Which, lang: VoiceLanguage): Resolution =
        if (WeakSign.bothWays(meaning.options) && OfferTexts.bothWays(meaning.options, lang) == null) Resolution.None(VoiceRefusal.UNRECOGNIZED)
        else Resolution.Ask(PendingKind.Choice(meaning.options, lang), guess = meaning.via == Via.NEAR)

    /** Asks only about what can be put into words; a courtesy changes nothing and is never asked about. */
    private fun confirm(result: ParseResult, via: Via, text: String, lang: VoiceLanguage): Resolution = when {
        result is ParseResult.Courtesy -> Resolution.Do(result)
        CommandSpeech.question(result, lang) == null -> Resolution.None(VoiceRefusal.UNRECOGNIZED)
        else -> Resolution.Ask(PendingKind.Suggest(text, result, lang), guess = via == Via.NEAR)
    }
}
