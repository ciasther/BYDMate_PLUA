package com.bydmate.app.voice.free

/** "mama, otwórz okna", "zamknij moje okna": who is called or whose they are says nothing of which windows. Pure. */
internal class Whose(private val lexicon: Lexicon, private val reader: WordReader) {

    /** [tokens] without that word when all the windows are meant; "moje okno" and "okna pasażera" keep it. */
    fun without(tokens: List<String>): List<String> {
        if (tokens.size < 2) return tokens
        val words = reader.words(tokens)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        val mine = tokens.indices.filter { tokens[it] in MINE }
        val called = listOf(0, tokens.lastIndex).filter { s.names(it) && (s.lexeme(it).any("at.") || !s.known(it)) && !ASKED.matches(tokens[1]) }
        val out = (mine + called).toSet()
        val rest = tokens.indices - out
        val bound = rest.any { s.lexeme(it).any("at.") || s.lexeme(it).any(SPARES) }
        val windows = s.lexemes.any { "obj.windows" in it } && s.lexemes.none { it.any("obj.") && "obj.windows" !in it }
        val meant = windows && !bound && rest.any { s.ordered(it, lexicon.pack) }
        return if (meant) rest.map(tokens::get) else tokens
    }

    private companion object {
        val SPARES = setOf("is.not", "is.except", "is.only", "is.instead")
        /** "żona zamkniesz okna" */
        val ASKED = Regex(".*(?:sz|cie|byś|ш|єте|ите|би)")
        val MINE = setOf("mnie", "moje", "swoje", "мене", "мої", "свої", "моі", "своі")
    }
}
