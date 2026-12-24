package com.bydmate.app.voice

import com.bydmate.app.voice.free.LocalUnderstanding

/** The word-level edit budget of the automation near-miss match ([VoicePhrase.isNear]): both words
 *  of a pair need 5+ letters for one edit and 8+ for two; a shorter word never changes. */
internal object FuzzyWords {
    const val MAX_EDITS = 2
    const val NONE = MAX_EDITS + 1
    private const val MAX_INPUT_CHARS = 200
    private const val MAX_INPUT_WORDS = 20
    private const val PHRASE_ONE_EDIT = 5
    private const val PHRASE_TWO_EDITS = 10

    /** Longer input skips every near match: the edit distance costs grow with it. */
    fun withinInputLimit(words: List<String>): Boolean =
        words.size <= MAX_INPUT_WORDS && words.sumOf { it.length + 1 } - 1 <= MAX_INPUT_CHARS

    /** Edits a whole phrase of [letters] letters (spaces not counted) may differ in: none under 5, one up to 9, else two. */
    fun phraseBudget(letters: Int): Int = if (letters >= PHRASE_TWO_EDITS) 2 else if (letters >= PHRASE_ONE_EDIT) 1 else 0

    /** Edits turning [word] into [key] chars [from, to) within that pair's budget, else [NONE]. */
    fun edits(word: String, key: String, from: Int, to: Int, rows: EditRows): Int {
        val len = to - from
        if (word.length == len && word.regionMatches(0, key, from, len)) return 0
        val shorter = minOf(word.length, len)
        val budget = if (shorter >= 8) 2 else if (shorter >= 5) 1 else 0
        if (budget == 0 || Math.abs(word.length - len) > budget) return NONE
        return rows.distance(word, key.substring(from, to), budget).takeIf { it <= budget } ?: NONE
    }
}

/** Levenshtein over text without its spaces (gluing or splitting words costs nothing), computed in
 *  the band [limit] around the diagonal. Buffers are reused across calls: one instance per search,
 *  never shared between threads; nothing is allocated once they are sized. */
internal class EditRows {
    private var prev = IntArray(MIN_SIZE)
    private var cur = IntArray(MIN_SIZE)
    private var left = CharArray(MIN_SIZE)
    private var right = CharArray(MIN_SIZE)
    private var leftSize = 0

    /** Fixes [text] as the left side of the following [distanceTo] calls. */
    fun query(text: String) {
        if (text.length > left.size) left = CharArray(text.length)
        leftSize = compact(text, left)
    }

    fun distance(a: String, b: String, limit: Int): Int {
        query(a)
        return distanceTo(b, limit)
    }

    /** Distance of the [query] text and [key], or [limit] + 1 as soon as it must exceed [limit]. */
    fun distanceTo(key: String, limit: Int): Int {
        if (key.length > right.size) right = CharArray(key.length)
        val m = compact(key, right)
        val n = leftSize
        val over = limit + 1
        if (Math.abs(n - m) > limit) return over
        if (m >= prev.size) {
            prev = IntArray(m + 1)
            cur = IntArray(m + 1)
        }
        for (j in 0..minOf(m, over)) prev[j] = j
        for (i in 1..n) {
            val lo = maxOf(1, i - limit)
            val hi = minOf(m, i + limit)
            cur[lo - 1] = if (lo == 1) i else over
            var rowMin = cur[lo - 1]
            for (j in lo..hi) {
                val v = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (left[i - 1] == right[j - 1]) 0 else 1)
                cur[j] = v
                if (v < rowMin) rowMin = v
            }
            if (hi < m) cur[hi + 1] = over
            if (rowMin > limit) return over
            val swap = prev
            prev = cur
            cur = swap
        }
        return minOf(prev[m], over)
    }

    private fun compact(text: String, into: CharArray): Int {
        var size = 0
        for (c in text) if (c != ' ') into[size++] = c
        return size
    }

    private companion object {
        const val MIN_SIZE = 64
    }
}

/** The language of one utterance for PL/UK users: an understood Cyrillic word next to a name in Latin letters makes it
 *  Ukrainian ("закрий Spotify"), else the script with more letters wins; a tie or no letters, and every other [default], keeps [default]. */
fun detectLocalLanguage(command: String, default: VoiceLanguage): VoiceLanguage {
    if (!default.localOnly) return default
    val letters = command.filter(Char::isLetter)
    val cyrillic = letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.CYRILLIC }
    val latin = letters.count { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
    return when {
        cyrillic > latin -> VoiceLanguage.UK
        cyrillic in 1 until latin && ukrainianAround(command) -> VoiceLanguage.UK
        latin > cyrillic -> VoiceLanguage.PL
        else -> default
    }
}

private fun ukrainianAround(command: String): Boolean =
    LocalUnderstanding.knowsWord(command, VoiceLanguage.UK) && !LocalUnderstanding.knowsWord(command, VoiceLanguage.PL, verb = true)
