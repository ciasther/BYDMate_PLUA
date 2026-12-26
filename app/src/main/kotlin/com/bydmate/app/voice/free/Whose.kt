package com.bydmate.app.voice.free

/** "mama, otwórz okna", "zamknij moje okna": who is called or whose they are says nothing of which windows. Pure. */
internal class Whose(private val lexicon: Lexicon, private val reader: WordReader) {

    /** [tokens] without that word when all the windows are meant; "moje okno" and "okna pasażera" keep it. */
    fun without(tokens: List<String>): List<String> {
        if (tokens.size < 2) return tokens
        val words = reader.words(tokens)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        val mine = tokens.indices.filter { tokens[it] in MINE && !apart(s, it) }
        val called = listOf(0, tokens.lastIndex).filter { tokens[it] in YOURS || (s.names(it) && (s.lexeme(it).any("at.") || !s.known(it)) && !ASKED.matches(tokens[1])) }
        val out = (mine + called).toSet()
        val rest = tokens.indices - out
        val bound = rest.any { s.lexeme(it).any("at.") || s.lexeme(it).any(SPARES) }
        val windows = s.lexemes.any { "obj.windows" in it } && s.lexemes.none { it.any("obj.") && "obj.windows" !in it }
        val meant = windows && !bound && rest.any { s.ordered(it, lexicon.pack) }
        return if (meant) rest.map(tokens::get) else tokens
    }

    /** "zamknij okna, moje otwórz", "zawieź mnie na dworzec": the word stands for a window of its own, or for no window. */
    private fun apart(s: NamedWords, i: Int): Boolean =
        (i < s.words.lastIndex && s.ordered(i + 1, lexicon.pack) && s.whole(0 until i, lexicon.pack)) || (i > 0 && "act.go" in s.lexeme(i - 1))

    private companion object {
        val SPARES = setOf("is.not", "is.except", "is.only", "is.instead")
        /** "żona zamkniesz okna" */
        val ASKED = Regex(".*(?:sz|cie|byś|ш|єте|ите|би)")
        /** "otwórz okna, twoja" */
        val YOURS = setOf("twój", "twoja", "twoje", "твій", "твоя", "твоє", "твої")
        val MINE = setOf("mnie", "moje", "swoje", "мене", "мої", "свої", "моі", "своі")
    }
}

internal val THEIRS = setOf("jej", "jego", "jemu", "mu", "im", "їй", "його", "йому", "її", "їм")

/** Says where somebody else sits: whoever is in front but the driver is the passenger anyway. */
internal fun Lexeme.seats(): Boolean = any("at.") && ids.none { it in setOf("at.passenger", "at.me", "at.front") }

/** "підігрій йому сидіння ззаду зліва": the place said beside the thing wins over "йому", unlike one only told or meant for another command. */
internal fun WordReader.placed(tokens: List<String>): List<String> {
    if (tokens.none(THEIRS::contains)) return tokens
    val said = read(words(tokens))
    val whose = said.indexOfFirst { l -> "at.passenger" in l && (l.from until l.to).any { tokens[it] in THEIRS } }
    if (whose < 0 || said.count { it.any("act.") } > 1) return tokens
    val ahead = said.take(whose).takeIf { all -> all.all { it.any("act.") || it.seats() } }.orEmpty()
    val behind = said.drop(whose + 1).firstOrNull { "obj.seat" !in it || it.any("at.") }
    val at = (said[whose].from until said[whose].to).first { tokens[it] in THEIRS }
    return if ((ahead + listOfNotNull(behind)).any(Lexeme::seats)) tokens.filterIndexed { i, _ -> i != at } else tokens
}
