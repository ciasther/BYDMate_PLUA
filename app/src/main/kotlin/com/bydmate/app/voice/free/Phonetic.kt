package com.bydmate.app.voice.free

/** One written form for what a name sounds like in Latin, Polish or Cyrillic letters: "Spotify" and "Спотіфай" are "sptf". Pure. */
internal object Phonetic {
    private val CYRILLIC = mapOf(
        'б' to "b", 'в' to "v", 'г' to "g", 'ґ' to "g", 'д' to "d", 'ж' to "z", 'з' to "z", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'ф' to "f", 'х' to "h", 'ц' to "s", 'ч' to "s", 'ш' to "s",
        'щ' to "s", 'й' to "j", 'ю' to "ju", 'я' to "ja", 'є' to "je", 'ї' to "ji",
    )
    private val LATIN = listOf(
        "tch" to "s", "sch" to "s", "ch" to "s", "sh" to "s", "sz" to "s", "cz" to "s", "rz" to "z", "ph" to "f", "th" to "t", "ck" to "k",
        "oo" to "u", "qu" to "kv", "x" to "ks", "w" to "v", "ł" to "v", "q" to "k", "y" to "j", "ż" to "z", "ź" to "z", "ś" to "s", "ń" to "n",
        "ć" to "s",
    )
    private val SOFT_C = Regex("c(?=[eiyj])")
    private val INNER_VOWELS = Regex("(?<=.)[aeiouójąęаеиіоуєьъэыё'’]")
    private val INNER_J = Regex("(?<=.)j")
    private val DOUBLED = Regex("(.)\\1+")

    /** The consonants of [word] and its first letter; words alike in them are the same name spelled another way. */
    fun skeleton(word: String): String {
        val latin = if (cyrillic(word)) word.map { CYRILLIC[it] ?: it.toString() }.joinToString("") else latin(word)
        return latin.replace(INNER_VOWELS, "").replace(INNER_J, "").replace(DOUBLED, "$1").replace(FIRST_VOWEL, "a")
    }

    private fun latin(word: String): String =
        LATIN.fold(word.replace(SOFT_C, "s")) { w, (from, to) -> w.replace(from, to) }.replace('c', 'k')

    fun cyrillic(word: String): Boolean = word.any { it in 'а'..'ґ' }

    private val FIRST_VOWEL = Regex("^[aeiouаеиіоуєэ]")
}
