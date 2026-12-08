package com.bydmate.app.voice

/**
 * Normalizes a spoken phrase for collision detection and matching.
 * Lowercase, ё→е, strip non-letter/digit, split, drop filler words, join with a single space.
 * No stemming: «открой окно» and «открой окна» are different phrases, for matching and for
 * collisions alike. Pure and deterministic.
 */
object VoicePhrase {
    // Politeness and address words that never change what the driver asked for.
    internal val FILLERS = setOf("пожалуйста", "можешь", "мне", "слушай", "эй")

    /** The key two phrases collide on: equal exactly when [isExact] holds between them. */
    fun normalize(phrase: String): String = words(phrase).joinToString(" ")

    /** The words of [phrase] as spoken, without stemming: script-safe folding, no punctuation, no
     *  fillers. Matching and collisions are judged on these, so «открой окна» is not «открой окно». */
    fun words(phrase: String): List<String> =
        VoiceText.fold(phrase)
            .split(' ')
            .filter { it.isNotEmpty() && it !in FILLERS }

    /** [phrase] is the whole of [heard], word for word after normalization. */
    fun isExact(heard: String, phrase: String): Boolean {
        val words = words(phrase)
        return words.isNotEmpty() && words == words(heard)
    }

    /** [heard] is not [phrase] but within the fuzzy budget of it ([FuzzyWords]): same word count,
     *  at most two edits in all. */
    fun isNear(heard: String, phrase: String): Boolean {
        val want = words(phrase)
        val got = words(heard)
        val sameShape = want.isNotEmpty() && want.size == got.size
        if (!sameShape || want == got || !FuzzyWords.withinInputLimit(got)) return false
        var total = 0
        val rows = EditRows()
        for (i in want.indices) {
            total += FuzzyWords.edits(got[i], want[i], 0, want[i].length, rows)
            if (total > FuzzyWords.MAX_EDITS) return false
        }
        return true
    }
}
