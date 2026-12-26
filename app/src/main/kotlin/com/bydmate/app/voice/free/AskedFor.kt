package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** "chcę, żebyś zamknął okna", "хочу, щоб ти закрив вікна": the past tense there is a wish, "zamknąć okna". Whatever stands before stays. Pure. */
internal object AskedFor {
    private val PL_THAT = setOf("żebyś", "żebyście", "abyś", "abyście", "byś", "byście")
    private val UK_YOU = setOf("ти", "ви")
    private val NOT = setOf("nie", "не")
    private const val UK_THAT = "щоб"
    private val PL_PAST = Regex("(.*?)(ęła|ęli|ęły|ął|ł|ła|li|ły)$")
    private val UK_PAST = Regex("(.*?)(в|ла|ли)$")
    private const val MIN = 5

    fun infinitive(tokens: List<String>, pack: VoiceLangPack, ordered: (List<String>) -> Boolean, thing: (String) -> Boolean): List<String> {
        val polish = pack == VoiceLangPack.PL
        val at = if (polish) tokens.indexOfFirst { it in PL_THAT } else tokens.zipWithNext().indexOfFirst { (a, b) -> a == UK_THAT && b in UK_YOU }
        // "nie chcę, żebyś otwierał okno" stays what it is.
        if (at < 0 || tokens.take(at).any { it in NOT }) return tokens
        val behind = tokens.drop(at + if (polish) 1 else 2)
        val verbs = behind.map { if (it.length < MIN || thing(it)) it else if (polish) named(it, PL_PAST, "ć") else named(it, UK_PAST, "ти") }
        val ahead = tokens.take(at)
        // "włącz ogrzewanie, żebyś nie zmarzła" says what for.
        return if (ordered(ahead)) ahead else if (verbs == behind) tokens else ahead + verbs
    }

    /** "zamknąć" of "zamknęła"; null when [word] is no past. */
    fun named(word: String, pack: VoiceLangPack): String? =
        (if (pack == VoiceLangPack.PL) named(word, PL_PAST, "ć") else named(word, UK_PAST, "ти")).takeIf { it != word }

    private fun named(word: String, past: Regex, ending: String): String {
        val (stem, end) = past.matchEntire(word)?.destructured ?: return word
        return stem + (if (end.startsWith("ę") || end == "ął") "ą" else "") + ending
    }
}
