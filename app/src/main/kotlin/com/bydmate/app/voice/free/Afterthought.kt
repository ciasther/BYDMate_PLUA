package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** What is added to a whole command and changes it: whom it leaves out, that it waits, what is wanted instead. Pure. */
internal class Afterthought(private val lexicon: Lexicon, private val reader: WordReader) {

    private val driver = if (lexicon.pack == VoiceLangPack.UK) "водія" else "kierowcy"

    /** "otwórz okna, a tylnych nie" is "otwórz okna oprócz tylnych", "podgrzej fotel, a pasażerowi nie" only the first half. */
    fun except(tokens: List<String>): List<String>? {
        besides(tokens)?.let { return it }
        val at = tokens.lastIndexOfAny(AND)?.takeIf { it > 1 && tokens.last() in NOT && tokens.lastIndex - it in 2..MAX } ?: return null
        val out = tokens.subList(at + 1, tokens.lastIndex)
        val s = named(tokens)
        val place = (at + 1 until tokens.lastIndex).flatMap { s.lexeme(it).ids }.filter { it.startsWith("at.") }
        val many = (0 until at).any { s.lexeme(it).any(MANY) }
        return when {
            place.isEmpty() || (0 until at).none { s.commands(it, lexicon.pack) } -> null
            (0 until at).any { "obj.seats" in s.lexeme(it) } -> (tokens.take(at) + driver).takeIf { place.all { it == "at.passenger" } }
            many -> tokens.take(at) + (if (tokens.last() == "nie") "oprócz" else "крім") + out
            place.any { it in OWN } -> null
            else -> tokens.take(at)
        }
    }

    /** "podgrzej fotele oprócz pasażera" leaves the driver's. */
    private fun besides(tokens: List<String>): List<String>? {
        val at = tokens.lastIndexOfAny(BUT)?.takeIf { it > 1 } ?: return null
        val s = named(tokens)
        val passenger = (at + 1..tokens.lastIndex).run { !isEmpty() && all { "at.passenger" in s.lexeme(it) } }
        return (tokens.take(at) + driver).takeIf { passenger && (0 until at).any { "obj.seats" in s.lexeme(it) } }
    }

    /** "jak będzie gorąco to włącz klimę", "włącz ogrzewanie, jak zimno mi będzie": the command that has to wait. */
    fun waits(tokens: List<String>): List<String>? {
        val at = tokens.indices.firstOrNull { Condition.at(tokens, it) } ?: return null
        val s = named(tokens)
        val from = if (at > 0) 0 else (1..tokens.lastIndex).firstOrNull { s.commands(it, lexicon.pack) } ?: return null
        val wish = if (at > 0) tokens.take(at) else tokens.drop(from)
        return wish.takeIf { w -> named(w).let { it.whole(w.indices, lexicon.pack) } && w.none(SONG::matches) }
    }

    /** "wyłącz muzykę, albo jednak ściszaj": the last word counts. */
    fun instead(tokens: List<String>): List<String>? {
        val at = tokens.lastIndexOfAny(OR)?.takeIf { it > 0 } ?: return null
        val rest = tokens.drop(at + 1)
        return rest.dropWhile { it in RATHER }.takeIf { it.isNotEmpty() && it.size < rest.size && named(tokens).commands(tokens.size - it.size, lexicon.pack) }
    }

    private fun named(tokens: List<String>): NamedWords {
        val words = reader.words(tokens)
        return NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
    }

    private fun List<String>.lastIndexOfAny(of: Set<String>): Int? = indexOfLast { it in of }.takeIf { it >= 0 }

    private companion object {
        const val MAX = 5
        val AND = setOf("a", "ale", "а", "але")
        val NOT = setOf("nie", "ні")
        val MANY = setOf("obj.windows", "at.all", "at.front", "at.rear")
        val BUT = setOf("oprócz", "prócz", "poza", "крім", "окрім")
        val OWN = setOf("at.driver", "at.me")
        val OR = setOf("albo", "або")
        val RATHER = setOf("jednak", "lepiej", "może", "raczej", "краще", "може", "все", "ж", "таки", "радше")
        val SONG = Regex("piosenk.*|utw.*|пісн.*|трек.*")
    }
}
