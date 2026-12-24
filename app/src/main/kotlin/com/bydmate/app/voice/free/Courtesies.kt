package com.bydmate.app.voice.free

import com.bydmate.app.voice.CourtesyKind
import com.bydmate.app.voice.ParseResult

/** Words to the assistant itself: "dzięki", "słyszysz mnie?", "nie o to mi chodziło"; a wish beside them comes first. */
internal object Courtesies {
    private const val NOT_THIS = "notthis"
    private val ORDER = listOf(CourtesyKind.REPEAT, CourtesyKind.WRONG, CourtesyKind.WHO, CourtesyKind.HELLO, CourtesyKind.THANKS, CourtesyKind.FINE)
    private val ROLES = ORDER.mapTo(HashSet()) { role(it) }

    fun read(words: List<Word>, lexemes: List<Lexeme>, lexicon: Lexicon): ParseResult? {
        val notThis = lexicon.named.at(words, 0).any { it.id == NOT_THIS }
        // "nie to okno": wrong, unless what is wanted instead is said too.
        val kinds = lexicon.named.roles(words, ROLES) { i ->
            lexemes.first { i in it.from until it.to }.let { it.soft || (notThis && it.any("obj.") && !it.any("act.")) }
        } ?: return null
        return ORDER.firstOrNull { role(it) in kinds }?.let(ParseResult::Courtesy)
    }

    private fun role(kind: CourtesyKind): String = "courtesy." + kind.id
}
