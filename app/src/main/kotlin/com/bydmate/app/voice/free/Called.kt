package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceTailCommands

/**
 * Names the driver gave, compared whole before their words are read as wishes: an automation may be called
 * "Zamknij okna", a place "Dom i ogród". Pure.
 */
internal class Called(lexicon: Lexicon, private val names: KnownNames) {
    private val pack = lexicon.pack
    private val head = NameHead(lexicon)
    private val reader = head.reader
    private val rule = CalledRule(lexicon, names.rules)

    /** What the words before a known name ask to do with it; null when they do not or the name is not known. */
    fun named(words: List<Word>): Understanding? =
        rule.known(words) ?: (place(words) ?: savePlace(words) ?: app(words, spelledOut = true))?.let { Understanding.Run(it, Via.FREE) }

    /** "otwórz Mapy i nawigacja": without the word "aplikacja" only a name of several words is one. */
    fun app(words: List<Word>, spelledOut: Boolean = false): ParseResult? {
        if (names.apps.isEmpty()) return null
        return head.heads(words) { l -> l.soft || l.any(STARTS) || l.any(STOPS) || "obj.app" in l || "is.leave" in l }
            .firstNotNullOfOrNull { at -> app(reader.read(words.take(at)), words.drop(at), spelledOut) }
    }

    private fun app(lead: List<Lexeme>, name: List<Word>, spelledOut: Boolean): ParseResult? {
        val asked = if (spelledOut) lead.any { "obj.app" in it || "is.leave" in it } else name.size > 1
        val known = (if (asked) head.find(name, names.apps) else null)?.takeIf { spelledOut || ' ' in it }
        return when {
            known == null -> null
            lead.any { it.any(STOPS) || "is.leave" in it } -> ParseResult.CloseApp(known)
            lead.any { it.any(STARTS) } -> ParseResult.AppLaunch(known)
            else -> null
        }
    }

    private fun place(words: List<Word>): ParseResult? {
        if (names.places.isEmpty()) return null
        return head.heads(words) { l -> l.soft || l.any(TOWARDS) || l.any(PLACE_HEAD) }
            .firstNotNullOfOrNull { at -> place(words.take(at), words.drop(at)) }
    }

    private fun place(lead: List<Word>, name: List<Word>): ParseResult? {
        val read = reader.read(lead)
        // "do domu" is Home, whether or not a place is called so.
        if (read.none { it.any(TOWARDS) } || (name.size == 1 && reader.read(name).any { it.any(HOME_WORK) })) return null
        val known = head.find(name, names.places) ?: return null
        val shown = VoiceTailCommands.parse(lead.map { it.raw } + "x", pack, emptySet()) as? ParseResult.NavigateSearch
        return ParseResult.Place(known, go = shown?.go ?: read.none { "act.route" in it })
    }

    /** [read], or the automation asked for by a name nobody knows. */
    fun orUnknownRule(words: List<Word>, read: Understanding): Understanding = rule.orUnknown(words, read)

    /** "nie uruchamiaj automatyzacji zamknij okna" */
    fun refused(words: List<Word>): Boolean = rule.refused(words)

    /** "zapisz to miejsce jako Dom i ogród": all of it is the name, unless a joiner starts another wish. */
    private fun savePlace(words: List<Word>): ParseResult? {
        val at = head.heads(words) { l -> l.soft || "act.save" in l || "obj.here" in l || "is.as" in l }.firstOrNull { n ->
            val lead = reader.read(words.take(n))
            "is.as" in lead.last() && lead.any { "act.save" in it } && lead.any { "obj.here" in it }
        } ?: return null
        val rest = head.trimmed(words.drop(at))
        val read = reader.read(rest)
        val another = read.zipWithNext().any { (a, b) -> "join" in a && b.any("act.") }
        return head.find(rest, names.places)?.let(ParseResult::SavePlace)
            ?: ParseResult.SavePlace(rest.joinToString(" ") { it.raw }).takeIf { rest.isNotEmpty() && !another }
    }

    private companion object {
        val STOPS = setOf("act.close", "act.off", "act.quit")
        val TOWARDS = setOf("act.go", "act.route")
        val PLACE_HEAD = setOf("prep", "unit.to", "obj.nav", "act.on", "act.set", "act.show", "is.again")
        val HOME_WORK = setOf("obj.home", "obj.work")
    }
}
