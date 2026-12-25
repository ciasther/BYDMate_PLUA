package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** Clauses that name something to start or stop: a song, an automation, an app. Pure. */
internal class Titles(private val match: NameMatch, private val names: KnownNames) {

    fun read(words: List<Word>, lexemes: List<Lexeme>): ParseResult? {
        val rest = lexemes.filter { l -> !l.soft && !l.any("act.") && !l.any(KINDS) }
        val name = raw(words, rest)
        val whole = name.isNotEmpty() && rest.last().to - rest.first().from == name.size
        val thing = thing(words, rest, lexemes)
        return song(words, rest, lexemes) ?: when {
            !whole -> null
            rest.none { it.known } && name.size > 1 && lexemes.any { "is.put" in it } -> ParseResult.PlayMusic(name.joinToString(" "))
            lexemes.any { it.any(STARTS) } -> started(name, lexemes, thing)
            lexemes.any { it.any(STOPS) } -> stopped(name, lexemes, rest)
            else -> null
        }
    }

    /** "rozszczelnij okna" means the windows even when an app is called "Okna", "uruchom okna" the app. */
    private fun thing(words: List<Word>, rest: List<Lexeme>, lexemes: List<Lexeme>): Boolean =
        rest.size == 1 && rest[0].any("obj.") && lexemes.none { it.any(APPS) } && words.none { RUN.containsMatchIn(it.raw) }

    /** "zapodaj piosenkę Małomiasteczkowy": what follows the word for a song is its name. */
    private fun song(words: List<Word>, rest: List<Lexeme>, lexemes: List<Lexeme>): ParseResult? {
        val title = rest.drop(1)
        val named = "obj.track" in (rest.firstOrNull() ?: return null) && title.isNotEmpty() && (!title.first().known || title.all { "join" in it })
        val played = lexemes.any { "act.play" in it || "act.on" in it }
        return if (named && played) ParseResult.PlayMusic(raw(words, title).joinToString(" ")) else null
    }

    private fun started(name: List<String>, lexemes: List<Lexeme>, thing: Boolean): ParseResult? =
        match.find(name, names.rules)?.let(ParseResult::RunRule)
            ?: name.joinToString(" ").takeIf { lexemes.any { l -> "obj.rule" in l } }?.let(ParseResult::RunRule)
            ?: match.find(name, names.apps)?.takeIf { !thing }?.let(ParseResult::AppLaunch)

    /** "zamknij okna wtedy" closes no app called "Okna". */
    private fun stopped(name: List<String>, lexemes: List<Lexeme>, rest: List<Lexeme>): ParseResult? =
        match.find(name, names.apps)?.takeIf { rest.none { it.any("obj.") } || lexemes.any { it.any(APPS) } }?.let(ParseResult::CloseApp)
            ?: name.joinToString(" ").takeIf { lexemes.any { it.any(APPS) } }?.let(ParseResult::CloseApp)

    private companion object {
        val RUN = Regex("^(uruch|запус)")
        val KINDS = setOf("obj.rule", "obj.app", "is.leave")
        val STARTS = setOf("act.on", "act.run", "act.set", "act.open")
        val STOPS = setOf("act.close", "act.off", "act.quit")
        val APPS = setOf("obj.app", "is.leave")
    }
}
