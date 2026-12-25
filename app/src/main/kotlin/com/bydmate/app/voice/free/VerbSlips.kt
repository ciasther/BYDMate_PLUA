package com.bydmate.app.voice.free

import com.bydmate.app.voice.EditRows
import com.bydmate.app.voice.VoiceLangPack

/**
 * A verb of turning or moving spelled wrong: "wyłoncz" is nearest to "wyłącz", "вмкни" to "увімкни". Dropping the word
 * would leave the bare name of the thing, which asks to switch it on. Pure.
 */
internal class VerbSlips(private val pack: VoiceLangPack, private val known: (String) -> Boolean) {
    private val verbs = VERBS.getValue(pack == VoiceLangPack.PL)

    private val bare = verbs.associateBy { Spelling.folded(it, pack) }

    /** [tokens] with the only slip put right; null when there is none. */
    fun mended(tokens: List<String>): List<String>? {
        val torn = (0 until tokens.lastIndex).firstOrNull { tokens[it] in TORN && (tokens[it] + tokens[it + 1]).let { verb -> verb in verbs || verb == APART } }
        if (torn != null) return tokens.take(torn) + (tokens[torn] + tokens[torn + 1]) + tokens.drop(torn + 2)
        val at = tokens.indices.singleOrNull { nearest(tokens[it]) != null } ?: return null
        return tokens.toMutableList().apply { set(at, nearest(tokens[at]).orEmpty()) }
    }

    /** [tokens] with the marks the Polish verbs lost: "otworz" is "otwórz". */
    fun marked(tokens: List<String>): List<String> =
        if (pack != VoiceLangPack.PL) tokens else tokens.map { token -> bare[token] ?: token }

    /** The verb [token] was meant to be; none when two are as near. */
    private fun nearest(token: String): String? {
        if (token.length < MIN || token in verbs) return null
        val said = Spelling.folded(token, pack)
        verbs.firstOrNull { Spelling.folded(it, pack) == said }?.let { return it }
        if (known(token) || Spelling.looksPast(token, pack)) return null
        START.firstOrNull { (start, _) -> start.containsMatchIn(token) }?.let { return it.second }
        val away = verbs.associateWith { EditRows().distance(said, Spelling.folded(it, pack), MAX) }
        val best = away.values.min()
        return away.filterValues { it == best }.keys.singleOrNull()?.takeIf { best <= MAX && best * SHARE <= it.length }
    }

    companion object {
        /** "роз блокуй", "від чини": torn off its verb, which it turns around. */
        val TORN = setOf("роз", "ро", "від", "ві", "ви", "за", "roz", "od", "ode", "wy", "za")
        private const val APART = "розчини"
        private const val MIN = 4
        private const val MAX = 2
        private const val SHARE = 3

        /** "вмкни" lost its vowel, and the prefix is that of "увімкни"; whatever starts like "wyłącz" switches off. */
        private val START = listOf(
            Regex("^у?вмкн") to "увімкни", Regex("^ви(мк|мик)") to "вимкни",
            Regex("^(wło[nń]|łąc)") to "włącz", Regex("^wył(o[nń]|ą)") to "wyłącz",
        )
        private val VERBS = mapOf(
            true to listOf("włącz", "wyłącz", "otwórz", "zamknij", "uruchom", "uchyl", "załącz", "odsuń", "zasuń", "wysuń", "odsłoń", "zasłoń", "włączyć", "wyłączyć", "otworzyć", "zamknąć"),
            false to listOf("увімкни", "вимкни", "відкрий", "закрий", "відчини", "зачини", "відсунь", "засунь", "висунь", "увімкнути", "вимкнути", "відкрити", "закрити", "вмикай", "вимикай"),
        )
    }
}
