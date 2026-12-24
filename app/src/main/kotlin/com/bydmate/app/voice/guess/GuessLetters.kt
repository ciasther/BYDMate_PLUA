package com.bydmate.app.voice.guess

import java.text.Normalizer

/** What a sentence looks like to the guesser: pieces of words, both languages written in one small alphabet. Pure. */
internal object GuessLetters {
    private const val APOSTROPHES = "'\u2019\u2018\u02bc\u02bb`\u00b4"
    private val SIZES = 3..5
    private const val FNV_START = 0x811C9DC5.toInt()
    private const val FNV_PRIME = 16777619

    private val LETTERS: Map<Char, String> = buildMap {
        for (own in ('a'..'z') + ('0'..'9')) put(own, own.toString())
        "ąćęłńóśźż".zip("acelnoszz").forEach { (from, to) -> put(from, to.toString()) }
        ("а:a б:b в:w г:h ґ:g д:d е:e є:je ж:z з:z и:y і:i ї:ji й:j к:k л:l м:m н:n о:o п:p р:r с:s т:t у:u ф:f " +
            "х:ch ц:c ч:cz ш:sz щ:szcz ь: ю:ju я:ja ё:jo ы:y э:e ъ:").split(' ').forEach { put(it[0], it.drop(2)) }
        APOSTROPHES.forEach { put(it, "") }
    }

    /** The numbers of the buckets a sentence falls into, each once; [size] is a power of two. */
    fun buckets(text: String, size: Int): Set<Int> {
        val found = HashSet<Int>()
        for (word in words(text)) {
            val framed = "<$word>"
            for (n in SIZES) for (start in 0..framed.length - n) found.add(hash(framed, start, start + n) and (size - 1))
            found.add(hash(framed, 0, framed.length) and (size - 1))
        }
        return found
    }

    /** Words in the small alphabet; one of digits alone is "0", whatever number it is. */
    private fun words(text: String): List<String> =
        buildString { small(text).forEach { append(LETTERS[it] ?: " ") } }
            .split(' ').filter(String::isNotEmpty).map { word -> if (word.all { it in '0'..'9' }) "0" else word }

    /** Words in their own letters, for reading numbers: "piec" is not "pięć". */
    fun ownWords(text: String): List<String> =
        buildString { small(text).forEach { if (it !in APOSTROPHES) append(if (it.isLetterOrDigit()) it else ' ') } }
            .split(' ').filter(String::isNotEmpty)

    private fun small(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase()

    /** FNV-1a, 32 bits; the letters are ASCII by now, one byte each. */
    private fun hash(s: String, from: Int, to: Int): Int {
        var h = FNV_START
        for (i in from until to) h = (h xor s[i].code) * FNV_PRIME
        return h
    }
}
