package com.bydmate.app.voice

/** The word-level edit budget of the ASR-error tolerant match: both words of a pair need 5+ letters
 *  for one edit and 8+ for two; a shorter word, a number slot or a protected word never changes. */
internal object FuzzyWords {
    const val MAX_EDITS = 2
    const val NONE = MAX_EDITS + 1
    private const val MAX_INPUT_CHARS = 200
    private const val MAX_INPUT_WORDS = 20

    /** Longer input skips the fuzzy match and the suggestion: the edit distance costs grow with it. */
    fun withinInputLimit(words: List<String>): Boolean =
        words.size <= MAX_INPUT_WORDS && words.sumOf { it.length + 1 } - 1 <= MAX_INPUT_CHARS

    /** Edits turning [word] into [key] chars [from, to) within that pair's budget, else [NONE]. */
    fun edits(word: String, key: String, from: Int, to: Int, rows: EditRows): Int {
        val len = to - from
        if (word.length == len && word.regionMatches(0, key, from, len)) return 0
        val shorter = minOf(word.length, len)
        val budget = if (shorter >= 8) 2 else if (shorter >= 5) 1 else 0
        if (budget == 0 || Math.abs(word.length - len) > budget) return NONE
        val other = key.substring(from, to)
        if (word in rows.protectedWords || other in rows.protectedWords) return NONE
        return rows.distance(word, other, budget).takeIf { it <= budget } ?: NONE
    }
}

/** Levenshtein rows reused across calls (one instance per search, never shared between threads);
 *  [protectedWords] never change in a word-level match. */
internal class EditRows(val protectedWords: Set<String> = emptySet()) {
    private var prev = IntArray(MIN_SIZE)
    private var cur = IntArray(MIN_SIZE)

    /** Distance of [a] and [b], or [limit] + 1 as soon as it must exceed [limit]; no allocation once sized. */
    fun distance(a: String, b: String, limit: Int): Int {
        if (Math.abs(a.length - b.length) > limit) return limit + 1
        if (b.length >= prev.size) {
            prev = IntArray(b.length + 1)
            cur = IntArray(b.length + 1)
        }
        for (j in 0..b.length) prev[j] = j
        for (i in 1..a.length) {
            cur[0] = i
            var rowMin = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                if (cur[j] < rowMin) rowMin = cur[j]
            }
            if (rowMin > limit) return limit + 1
            val swap = prev
            prev = cur
            cur = swap
        }
        return minOf(prev[b.length], limit + 1)
    }

    private companion object {
        const val MIN_SIZE = 64
    }
}

/** The language of one utterance for PL/UK users: the script with more letters wins (Cyrillic UK,
 *  Latin PL); a tie or no letters, and every other [default], keeps [default]. */
fun detectLocalLanguage(command: String, default: VoiceLanguage): VoiceLanguage {
    if (!default.localOnly) return default
    val letters = command.filter(Char::isLetter)
    val cyrillic = letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
    val latin = letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
    return when {
        cyrillic > latin -> VoiceLanguage.UK
        latin > cyrillic -> VoiceLanguage.PL
        else -> default
    }
}
