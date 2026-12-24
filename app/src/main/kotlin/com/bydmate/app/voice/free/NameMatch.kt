package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** Finds a name the driver gave ("Działka") in an inflected mention of it ("na działkę"). Pure. */
internal class NameMatch(private val pack: VoiceLangPack) {

    /** The one of [names] that [spoken] mentions; null when none or several do. */
    fun find(spoken: List<String>, names: List<String>): String? {
        if (spoken.isEmpty() || names.isEmpty()) return null
        val said = pack.digits(spoken).map { Spelling.folded(it, pack) }
        val split = names.map { it to folded(it) }
        split.filter { it.second == said }.singleOrNull()?.let { return it.first }
        val inflected = split.filter { (_, own) -> own.size == said.size && own.indices.all { alike(own[it], said[it]) } }.map { it.first }.distinct()
        return if (inflected.isEmpty()) spelled(spoken, names) else inflected.singleOrNull()
    }

    /** The one of [names] that is [spoken] in other letters: "Спотіфай" is "Spotify", "Гугл Мапс" is "Google Maps". */
    private fun spelled(spoken: List<String>, names: List<String>): String? {
        val said = spoken.joinToString("", transform = Phonetic::skeleton)
        return names.filter { name ->
            val own = pack.tokens(name)
            val foreign = own.any(Phonetic::cyrillic) != spoken.any(Phonetic::cyrillic)
            said.length >= (if (foreign) MIN_FOREIGN else MIN_SPELLED) && own.joinToString("", transform = Phonetic::skeleton) == said
        }.singleOrNull()
    }

    private fun folded(name: String): List<String> = pack.digits(pack.tokens(name)).map { Spelling.folded(it, pack) }

    /** The same word in another case: the stem is shared, only a short ending differs. */
    fun alike(own: String, said: String): Boolean {
        val common = own.commonPrefixWith(said).length
        // "Trasa 1001" is not "Trasa 1002".
        return own == said || own.none(Char::isDigit) &&
            (common >= maxOf(MIN_PREFIX, own.length - MAX_ENDING) && maxOf(own.length, said.length) - common <= MAX_ENDING)
    }

    private companion object {
        const val MIN_PREFIX = 3
        const val MAX_ENDING = 3
        const val MIN_FOREIGN = 2
        const val MIN_SPELLED = 4
    }
}
