package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.ParseResult

/** Names the driver gave: saved places, automations and installed apps. */
data class KnownNames(
    val places: List<String> = emptyList(),
    val rules: List<String> = emptyList(),
    val apps: List<String> = emptyList(),
) {
    companion object {
        val NONE = KnownNames()
    }
}

/** What the previous turn of the session did ([result]) and the words that asked for it. */
data class TurnMemory(val result: ParseResult, val heard: String)

/** What the assistant makes of one utterance ([LocalUnderstanding.understand]). */
internal sealed interface Understanding {
    /** Clear enough to do at once. */
    data class Run(val result: ParseResult, val via: Via) : Understanding

    /** Probably this, or risky: ask first, "yes" runs [result]. */
    data class Confirm(val result: ParseResult, val via: Via) : Understanding

    data class Which(val options: List<ChoiceOption>, val via: Via) : Understanding

    data class HowMuch(val slot: NumberSlot) : Understanding

    data object None : Understanding
}

/** How the meaning was found; the code goes to the voice journal. */
enum class Via(val code: String) { EXACT("nlu"), NEAR("near"), FREE("free"), CONTEXT("context") }
