package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceTailCommands

/** Clauses that hold a name or free text: a destination, a song, an automation, an app. Pure. */
internal class OwnWords(lexicon: Lexicon, private val vocabulary: Set<String>, private val names: KnownNames) {
    private val pack = lexicon.pack
    private val match = NameMatch(pack)
    private val reader = WordReader(lexicon)
    private val titles = Titles(match, names)
    private val clause = Named(lexicon, names, ::known)

    /** The clause [lexemes] of [words] as one of them, or null. */
    fun read(words: List<Word>, lexemes: List<Lexeme>): ParseResult? {
        if (lexemes.isEmpty()) return null
        return named(words, lexemes) ?: place(words, lexemes) ?: titles.read(words, lexemes) ?: tail(words, lexemes) ?: search(words, lexemes)
    }

    /** The free-text commands, a destination that is a saved place turned into it. */
    fun tail(words: List<Word>, lexemes: List<Lexeme>): ParseResult? {
        if (noPlace(lexemes)) return null
        val spoken = words.subList(lexemes.first().from, lexemes.last().to).map { it.raw }
        return VoiceTailCommands.parse(spoken, pack, vocabulary)?.let(::known)
    }

    /** [result] with the driver's own name for the destination, when it is one. */
    fun known(result: ParseResult): ParseResult = when (result) {
        is ParseResult.NavigateSearch -> goal(result) ?: errand(result)?.let(::goal) ?: result
        is ParseResult.AppLaunch -> match.find(result.name.split(' '), names.rules)?.let { ParseResult.RunRule(it) } ?: result
        else -> result
    }

    private fun goal(search: ParseResult.NavigateSearch): ParseResult? =
        shortcut(search) ?: match.find(search.query.split(' '), names.places)?.let { ParseResult.Place(it, search.go) }

    /** "na działkę podlać pomidory", "do firmy po papiery": the goal without what for; null when nothing says so. */
    private fun errand(search: ParseResult.NavigateSearch): ParseResult.NavigateSearch? {
        val said = search.query.split(' ')
        val at = said.withIndex().indexOfFirst { (i, w) -> i > 0 && (w in ERRAND || INFINITIVE.matches(w)) }
        return if (at < 0) null else ParseResult.NavigateSearch(said.take(at).joinToString(" "), search.go)
    }

    /** "do roboty", "do chaty": Home and Work under their other names. */
    private fun shortcut(search: ParseResult.NavigateSearch): ParseResult? {
        val place = reader.read(reader.words(search.query.split(' '))).filterNot { it.soft || "prep" in it }.singleOrNull() ?: return null
        val name = if ("obj.home" in place) "home" else if ("obj.work" in place) "work" else return null
        return ParseResult.Navigate(name, search.go)
    }

    /** A place to save, a song or an app inside a longer sentence; only what is sure. */
    private fun named(words: List<Word>, lexemes: List<Lexeme>): ParseResult? {
        val own = words.subList(lexemes.first().from, lexemes.last().to)
        val hit = clause.read(own, reader.read(own))?.takeIf { it.trust == Trust.SURE } ?: return null
        return hit.result.takeIf { it is ParseResult.SavePlace || it is ParseResult.PlayMusic || it is ParseResult.YouTube || it is ParseResult.AppLaunch || it is ParseResult.CloseApp }
    }

    /** "muszę znaleźć aptekę": a search on the map. */
    private fun search(words: List<Word>, lexemes: List<Lexeme>): ParseResult? {
        val at = lexemes.indexOfFirst { "act.find" in it }
        if (at < 0 || lexemes.take(at).any { !it.soft } || lexemes.any { it.any(NO_SEARCH) }) return null
        // "znajdziesz czas, zamknij okna"
        if (lexemes.drop(at + 1).run { any { it.any(MOVES) } && any { it.any("obj.") } }) return null
        val query = text(words, lexemes.drop(at + 1)) ?: return null
        return if (NO_PLACE.containsMatchIn(query)) null else known(ParseResult.NavigateSearch(query, go = false))
    }

    /** "wracamy na działkę", "na działkę": only a saved place. */
    private fun place(words: List<Word>, lexemes: List<Lexeme>): ParseResult? {
        if (names.places.isEmpty() || lexemes.none { it.any(TOWARDS) }) return null
        val from = lexemes.indexOfLast { it.any(TOWARDS) }
        val before = lexemes.take(from + 1)
        if (before.any { !it.soft && !it.any(PLACE_HEAD) }) return null
        val name = match.find(raw(words, lexemes.drop(from + 1)), names.places) ?: return null
        return ParseResult.Place(name, go = lexemes.none { "act.route" in it })
    }

    private fun text(words: List<Word>, lexemes: List<Lexeme>): String? =
        raw(words, lexemes.dropWhile { it.soft || "prep" in it || "at.me" in it }.dropLastWhile { it.soft || "is.near" in it }).joinToString(" ").ifEmpty { null }

    companion object {
        /** "dawaj na całość", "jedziemy na przełęcz, kręto i stromo": every word behind the verb is about driving or how much. */
        fun noPlace(lexemes: List<Lexeme>): Boolean {
            val rest = lexemes.drop(1).filterNot { it.soft || it.any(TOWARDS) || "join" in it }
            return rest.isNotEmpty() && rest.all { it.any("amt.") || it.any("mode.") || it.any("sym.") || it.number != null }
        }

        /** "na przełęcz, przełącz na górski": another wish or a question follows the place. */
        fun goesOn(lexemes: List<Lexeme>): Boolean = lexemes.dropWhile { it.soft || it.any("act.") || it.any(TOWARDS) }
            .any { (it.any("act.") && !it.any(TOWARDS)) || it.any(OTHER_GOAL) }

        private val OTHER_GOAL = setOf("is.q", "obj.home", "obj.work", "mode.eco")
        private val ERRAND = setOf("po", "przez", "z", "bez", "a", "через", "без", "за", "в")
        private val INFINITIVE = Regex(".{3,}(ać|ić|yć|eć|ąć|ати|ити|іти|яти)")
        private val NO_PLACE = Regex("youtub|jutub|spotif|ютуб|ютюб|спотіф|^sklepie|^магазині")
        private val TOWARDS = setOf("act.go", "act.route", "prep", "unit.to")
        private val MOVES = setOf("act.open", "act.close", "act.on", "act.off")
        private val NO_SEARCH = setOf("is.not", "is.q")
        private val PLACE_HEAD = setOf("act.go", "act.route", "prep", "unit.to", "obj.nav", "act.on", "act.set", "act.show", "is.again")
    }
}

/** The words of [lexemes] as heard, without politeness at the ends. */
internal fun raw(words: List<Word>, lexemes: List<Lexeme>): List<String> {
    val kept = lexemes.dropWhile { it.soft }.dropLastWhile { it.soft }
    return kept.flatMap { l -> (l.from until l.to).map { words[it].raw } }
}
