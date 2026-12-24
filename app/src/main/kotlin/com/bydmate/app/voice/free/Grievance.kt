package com.bydmate.app.voice.free

/**
 * Cuts off why the driver wants something: "zimno mi, włącz ogrzewanie", "otwórz okna, bo duszno". The words of a
 * complaint next to a command could turn it around. Pure.
 */
internal class Grievance(private val lexicon: Lexicon, private val reader: WordReader) {

    /** The command alone; null when there is no complaint beside it, or when the complaint says of what it is. */
    fun without(tokens: List<String>): List<String>? {
        val words = reader.words(tokens)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        val (reason, wish) = behind(s) ?: ahead(s) ?: return null
        val felt = reason.firstOrNull { s.has(it, "grievance") } ?: return null
        // "zimno jak diabli" compares, "jak będzie zimno" is about later.
        val held = reason.any { s.lexeme(it).any(ELSE) } || (reason.first until felt).any { "is.q" in s.lexeme(it) || s.has(it, "when") }
        val open = wish.last.let { s.lexeme(it).any(LATER) || s.has(it, "when") }
        val cut = !held && !open && !(vague(s, wish) && reason.any { specific(s, it) })
        return if (cut) wish.map { tokens[it] } else null
    }

    /** "..., bo jest mi zimno": the reason up to the end, unless another command follows. */
    private fun behind(s: NamedWords): Pair<IntRange, IntRange>? {
        val at = s.words.indices.firstOrNull { it > 0 && (s.has(it, "because") || felt(s, it)) } ?: return null
        val reason = at..s.words.lastIndex
        return if (reason.any { s.commands(it, lexicon.pack) } || (0 until at).none { s.commands(it, lexicon.pack) }) null else reason to (0 until at)
    }

    /** "zimno mi, ...": everything before the first command. */
    private fun ahead(s: NamedWords): Pair<IntRange, IntRange>? {
        val first = s.words.indices.firstOrNull { s.has(it, "grievance") } ?: return null
        val verb = (first + 1 until s.words.size).firstOrNull { s.commands(it, lexicon.pack) } ?: return null
        val last = (first until verb).last { s.has(it, "grievance") }
        // "zimno mi, nie włączaj klimy": the "nie" belongs to the command, "dlaczego" makes it a question.
        val at = (last + 1 until verb).firstOrNull { "is.not" in s.lexeme(it) || "act.quit" in s.lexeme(it) || s.words[it].raw in NOT } ?: verb
        val asks = (last + 1 until verb).any { s.words[it].raw !in LIKE && ("is.q" in s.lexeme(it) || s.has(it, "when")) }
        return if (asks || (0 until first).any { s.commands(it, lexicon.pack) }) null else (0 until at) to (at..s.words.lastIndex)
    }

    /** "włącz ogrzewanie, zimno mi" */
    private fun felt(s: NamedWords, i: Int): Boolean = s.has(i, "grievance") && s.words.getOrNull(i + 1)?.raw in ME

    /** "zrób cieplej": of what, only the complaint may say. */
    private fun vague(s: NamedWords, wish: IntRange): Boolean = wish.none { i -> s.lexeme(i).let { it.any("obj.") || it.any("mode.") || it.number != null } }

    private fun specific(s: NamedWords, i: Int): Boolean = s.lexeme(i).let { l -> l.any(PARTS) || (l.any("at.") && "at.me" !in l) }

    private companion object {
        val ELSE = setOf("later", "is.cond", "is.third", "is.tell")
        val LATER = setOf("is.q", "is.cond")
        val NOT = setOf("nie", "не")
        val LIKE = setOf("jak", "як")
        val ME = setOf("mi", "nam", "tu", "мені", "нам", "тут")
        val PARTS = setOf("obj.feet", "obj.face", "obj.seat", "obj.seats", "obj.wheel", "obj.body")
    }
}
