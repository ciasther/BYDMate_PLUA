package com.bydmate.app.voice.run

import com.bydmate.app.voice.CommandSpeech
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceJournalEntry.Route
import com.bydmate.app.voice.VoiceLanguage

/** What came of one thing the driver asked for. [label] is its journal command, [text] what to say about it. */
internal sealed class Outcome(val label: String, val text: String?, val route: Route) {
    /** [did]: what was carried out, exactly; it also words the sentence unless [text] is given.
     *  [closes]: the conversation has to end after the reply, or it would duck the music just started. */
    class Done(label: String, val did: ParseResult, text: String? = null, val closes: Boolean = false, route: Route = Route.NLU) :
        Outcome(label, text, route)

    /** Nothing was changed: an answer, or it is already so. */
    class Told(label: String, text: String) : Outcome(label, text, Route.NLU)
    class NoData(label: String, text: String) : Outcome(label, text, Route.NLU)

    /** [code]: a VoiceRefusal code; [reason]: the dispatcher's own words, for the journal. */
    class Refused(label: String, text: String, val code: String, val reason: String?, route: Route = Route.NLU) : Outcome(label, text, route)
}

/** The one sentence about everything a phrase came to. */
internal object OutcomeSpeech {
    fun one(outcome: Outcome, language: VoiceLanguage): String =
        outcome.text ?: (outcome as? Outcome.Done)?.let { CommandSpeech.doing(it.did, language) } ?: LocalTexts.done(language)

    fun all(outcomes: List<Outcome>, language: VoiceLanguage): String {
        outcomes.singleOrNull()?.let { return one(it, language) }
        val (plain, worded) = outcomes.partition { it is Outcome.Done && it.text == null }
        val done = plain.filterIsInstance<Outcome.Done>()
        val together = CommandSpeech.doing(ParseResult.Sequence(done.map { it.did }), language)
        val sentences = (together?.let(::listOf) ?: done.map { one(it, language) }) + worded.map { one(it, language) }
        return sentences.map { it.trimEnd('.') }.distinct().joinToString(". ")
    }
}
