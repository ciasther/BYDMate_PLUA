package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** One spelling for what sounds or is typed alike: Polish without diacritics, Ukrainian with Russian vowels. */
internal object Spelling {
    private const val PL_FROM = "ąćęłńóśźż"
    private const val PL_TO = "acelnoszz"
    private const val UK_FROM = "іїєґ"
    private const val UK_TO = "ииег"
    private const val PL_ALIKE = "ybdgwzj"
    private const val PL_AS = "iptkfs'"
    private const val UK_ALIKE = "ебджзй"
    private const val UK_AS = "иптшс'"
    private const val SILENT = "ь'’"
    private val PL_SOUNDS = listOf("ch" to "h", "rz" to "z", "sz" to "s", "cz" to "c", "ó" to "u").map { (from, to) -> Regex(from) to to } +
        listOf(Regex("(ą|om)$") to "o", Regex("(ę|em)$") to "e")
    private const val MIN_PAST_LETTERS = 5
    private val AWAY = listOf("wyl", "zam", "zga", "вимк", "вимик", "викл", "зач", "закр", "замк", "пога")
    private val PL_PAST = Regex(".*(ł|ła|ło|łem|łam|łeś|łaś|li|ły|liśmy|łyśmy|liście|łyście)$")
    private val UK_PAST = Regex(".*(ав|яв|ив|ів|їв|ла|ло|ли|лася|лось|лися|вся|лась|лись)$")

    fun folded(word: String, pack: VoiceLangPack): String {
        val (from, to) = if (pack == VoiceLangPack.PL) PL_FROM to PL_TO else UK_FROM to UK_TO
        if (word.none { it in from }) return word
        return buildString(word.length) { word.forEach { c -> from.indexOf(c).let { append(if (it < 0) c else to[it]) } } }
    }

    /** What the ear cannot tell apart in [word]: voiced and voiceless letters, letters of one sound, a lost "j". */
    fun sound(word: String, pack: VoiceLangPack): String {
        val plain = if (pack == VoiceLangPack.PL) PL_SOUNDS.fold(word) { w, (from, to) -> w.replace(from, to) } else word
        val (from, to) = if (pack == VoiceLangPack.PL) PL_ALIKE to PL_AS else UK_ALIKE to UK_AS
        return buildString(word.length) {
            for (c in folded(plain, pack)) {
                val same = from.indexOf(c).let { if (it < 0) c else to[it] }
                if (same !in SILENT && same != lastOrNull()) append(same)
            }
        }
    }

    /** An unknown word that starts like "wyłącz", "вимкни" or "zamknij": whatever it is, it does not repeat an "on". */
    fun undoes(folded: String): Boolean = folded.length >= MIN_PAST_LETTERS && AWAY.any(folded::startsWith)

    /** A word shaped like a verb in the past: a story, not a request. */
    fun looksPast(word: String, pack: VoiceLangPack): Boolean =
        word.length >= MIN_PAST_LETTERS && (if (pack == VoiceLangPack.PL) PL_PAST else UK_PAST).matches(word)
}
