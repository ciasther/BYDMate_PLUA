package com.bydmate.app.voice.free

/**
 * The verbs are read in their plain form, but the sentence is judged as it was said: a time, a condition, a question
 * or somebody else in it hold whatever came of the plain words. Pure.
 */
internal class AsSaid(private val lexicon: Lexicon, private val plea: Plea, private val reader: WordReader) {

    /** [said] came of [tokens]; at most a question when they give no order. */
    fun kept(said: Understanding, tokens: List<String>): Understanding {
        val told = plea.of(tokens)
        val words = reader.words(told)
        val lexemes = reader.read(words)
        val verbs = told.indices.filter { plea.turns(told[it]) || lexemes.any { l -> l.from == it && l.any("act.") } }
            .ifEmpty { told.indices.filter { told[it] in WISHED } }
        val clear = Exit.answers(said) || verbs.isEmpty() || plea.orders(told)
        return if (clear) said else judged(said, told, NamedWords(words, lexemes, lexicon.named, lexicon.pack), verbs)
    }

    private fun judged(said: Understanding, told: List<String>, s: NamedWords, verbs: List<Int>): Understanding =
        when {
            putsOff(s, verbs.last()) -> if (said == Understanding.None) said else Exit.unsupported("later")
            Exit.goal(said) -> said
            plea.wonders(told) -> Exit.asked(said)
            plea.itself(told) || s.lexemes.any { it.from < verbs.first() && "is.q" in it } || tells(s, verbs.first()) -> Exit.offered(said)
            else -> said
        }

    /** Another time than now is named for the last verb, at [verb]. */
    private fun putsOff(s: NamedWords, verb: Int): Boolean =
        !s.any("now") && (s.lexemes.any { "is.cond" in it } || OtherTime(s, Verbs(s, lexicon.pack)).named(verb))

    /** Somebody else or an old story stands before the word [until]. */
    private fun tells(s: NamedWords, until: Int): Boolean =
        (0 until until).any { s.names(it) || "is.third" in s.lexeme(it) || s.has(it, "say") || s.has(it, "story") }

    private companion object {
        /** "щоб ти підігрів": the verb looks like a thing. */
        val WISHED = setOf("би", "б", "щоб", "żebyś", "abyś")
    }
}
