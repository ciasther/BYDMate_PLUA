package com.bydmate.app.voice.free

import com.bydmate.app.voice.EditRows
import com.bydmate.app.voice.Near
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceDictionary
import com.bydmate.app.voice.VoiceNormalizer
import com.bydmate.app.voice.near

/** The dictionary phrase next to a garbled utterance, and whether the words really can stand for it. Pure. */
internal class Nearest(private val lexicon: Lexicon, private val dictionary: VoiceDictionary, private val reader: WordReader) {

    fun of(spoken: List<String>, words: List<Word>, lexemes: List<Lexeme>): Near {
        // So long a sentence is a speech, not one dictionary phrase with a slip in it.
        if (spoken.size > MAX_PHRASE) return Near.None
        // A sentence of known words is no slip of the recognizer: "голосно" is not "холодно".
        val heardWell = lexemes.any { !it.soft } && lexemes.all { it.known || words[it.from].folded in lexicon.spoken }
        return dictionary.near(spoken, lexicon.pack).let { if (it is Near.Run && heardWell) Near.None else it }
    }

    /** True when the driver may be asked for [near]: nothing said is about something else or the other way round. */
    fun offers(near: Near.Ask, words: List<Word>, lexemes: List<Lexeme>): Boolean {
        val phrase = reader.words(lexicon.pack.tokens(near.phrase))
        // "lusterka" alone is no "usterka".
        if (lexemes.filterNot { it.soft }.let { it.size == 1 && it[0].known }) return false
        val foreign = lexemes.any { !it.known && !slip(words[it.from].folded, phrase) }
        return !foreign && fits(near, phrase, lexemes) && !turned(Frame.of(lexemes).ids, Frame.of(reader.read(phrase)).ids)
    }

    private fun fits(near: Near.Ask, phrase: List<Word>, lexemes: List<Lexeme>): Boolean = when {
        lexemes.any { it.number != null } && phrase.none { VoiceNormalizer.number(it.raw) != null } -> false
        // A question is not answered by doing something.
        lexemes.any { "is.q" in it } && near.result !is ParseResult.Ask -> false
        lexemes.any { "is.keep" in it } -> false
        // "zamknij ją" is no word misheard.
        else -> lexemes.any { !it.known } || lexemes.none { "is.pron" in it || "act.quit" in it }
    }

    private fun turned(said: Set<String>, offered: Set<String>): Boolean = OPPOSITES.any { (a, b) -> flips(a, b, said, offered) || flips(b, a, said, offered) }

    private fun flips(from: String, to: String, said: Set<String>, offered: Set<String>): Boolean = from in said && to in offered && to !in said

    /** An unknown [word] must be a garbled word of [phrase], not a word about something else. */
    private fun slip(word: String, phrase: List<Word>): Boolean {
        val rows = EditRows()
        return word.length < MIN_SLIP || phrase.map { it.folded }.any { own ->
            val limit = maxOf(1, maxOf(word.length, own.length) * SLIP_PERCENT / 100)
            (own.length >= MIN_SLIP && own in word) || word in own || rows.distance(word, own, limit) <= limit
        }
    }

    private companion object {
        const val MAX_PHRASE = 8
        const val MIN_SLIP = 4
        const val SLIP_PERCENT = 40
    }
}
