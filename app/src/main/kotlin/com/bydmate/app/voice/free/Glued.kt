package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** Verbs the recognizer writes as one word with their "nie", or as the window they sound like. Pure. */
internal class Glued(private val lexicon: Lexicon, private val reader: WordReader, private val known: (String) -> Boolean) {

    /** "niewłączaj", "невмикай": a ban written as one word is still a ban. */
    fun apart(tokens: List<String>): List<String> = tokens.flatMap { token ->
        val verb = NOT.firstOrNull { token.startsWith(it) }?.let(token::removePrefix).orEmpty()
        if (verb.length >= MIN_VERB && !known(token) && acts(verb)) listOf(token.dropLast(verb.length), verb) else listOf(token)
    }

    /** "вікне кондиціонер" is "увімкни кондиціонер"; null when no thing to switch on is named, or the verb is said. */
    fun switchedOn(tokens: List<String>): List<String>? {
        if (lexicon.pack != VoiceLangPack.UK || ON_HEARD !in tokens) return null
        val rest = reader.read(reader.words(tokens - ON_HEARD))
        val thing = rest.any { it.any("obj.") } && rest.none { l -> l.any("act.") || l.any(WINDOWS) }
        return if (thing) tokens.map { if (it == ON_HEARD) "увімкни" else it } else null
    }

    private fun acts(token: String): Boolean {
        val word = listOf(lexicon.word(token))
        return lexicon.startingWith(word[0].folded).any { it.id.startsWith("act.") && it.at(word, 0) }
    }

    private companion object {
        const val MIN_VERB = 5
        const val ON_HEARD = "вікне"
        val NOT = listOf("nie", "не")
        val WINDOWS = setOf("obj.window", "obj.windows")
    }
}
