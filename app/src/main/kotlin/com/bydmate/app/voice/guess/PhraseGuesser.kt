package com.bydmate.app.voice.guess

import com.bydmate.app.voice.VoiceLanguage

/** A phrase the assistant knows, as a guess at what an unknown one meant; [share] 0..1. */
internal data class Guess(val phrase: String, val share: Float)

internal interface PhraseGuesser {
    /** Reads what guessing needs; takes a while, so off the main thread. */
    fun prepare() = Unit

    /** Best first; empty when it is probably just talk. */
    fun guess(text: String, language: VoiceLanguage): List<Guess>
}

/** Guesses nothing: the assistant then only says that it did not understand. */
internal object NoGuesses : PhraseGuesser {
    override fun guess(text: String, language: VoiceLanguage): List<Guess> = emptyList()
}
