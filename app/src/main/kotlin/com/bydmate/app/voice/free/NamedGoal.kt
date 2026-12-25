package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** Where to: home and work, an address, a town after "kurs na", the nearest place of a kind. Pure. */
internal object NamedGoal {
    private const val MAX_GOAL = 7
    private const val MAX_KIND = 2
    private const val MAX_ASIDE = 6
    private val HOME_WORK = setOf("obj.home", "obj.work")
    private val NO_GOAL = setOf("is.q", "is.not", "obj.mode", "obj.home", "obj.work", "is.tell", "obj.here")
    private val INTO = setOf("w", "przy", "na", "koło", "pod", "біля", "у", "в", "на", "під", "коло")
    private val FROM = setOf("z", "ze", "від", "із")

    /** "wylicz dojazd do domu bez autostrady": whatever else is said about the way changes nothing. */
    fun home(s: NamedWords): NamedHit? {
        val way = s.first("way")
        if (!asks(s, way) || s.any("close")) return null
        // "przed wyjściem z domu" is not where to.
        val places = s.lexemes.filter { l -> l.any(HOME_WORK) && l.from > 0 && s.words[l.from - 1].raw !in FROM && !flat(s, l.from) }
        val place = (places.firstOrNull { way != null && it.from > way.first } ?: places.lastOrNull())?.takeUnless { named(s, it) } ?: return null
        if (s.lexemes.any { "is.not" in it && it.from < place.from }) return null
        // "nie przez centrum" is about the way, "i nie wracaj" about something else.
        val clear = way != null || !s.told("is.not")
        return NamedHit(to(place, go = !s.any("look")), if (clear) Trust.SURE else Trust.ASKED)
    }

    fun to(place: Lexeme, go: Boolean) = ParseResult.Navigate(if ("obj.home" in place) "home" else "work", go)

    fun read(s: NamedWords): NamedHit? = street(s) ?: bound(s) ?: aim(s) ?: kind(s)

    /** "aleje jerozolimskie sto dwa", "мені потрібна вулиця сагайдачного". */
    private fun street(s: NamedWords): NamedHit? {
        val at = s.first("street") ?: return null
        val end = s.trimmed(at.first until s.reason(at.last + 1), "noise", "go", "polite", "bound", "way", "seek") ?: return null
        // "на вулиці холодно" is the weather.
        val outside = at.first > 0 && s.has(at.first - 1, "toward") && !s.any("go", "bound", "way")
        val name = cut(s, end)?.takeIf { it.count() > 1 && !outside && !s.has(at.first - 1, "past") } ?: return null
        val clear = name.any { s.lexeme(it).number != null } || s.any("go", "bound", "way")
        return if (!clear && at.first > 0 && !s.has(at.first - 1, "seek")) null else NamedHit(ParseResult.NavigateSearch(s.text(name), go = true), if (clear) Trust.SURE else Trust.ASKED)
    }

    /** "kurs na zakopane", "запусти навігацію на львів". */
    private fun bound(s: NamedWords): NamedHit? {
        val lead = s.words.indices.firstNotNullOfOrNull { i ->
            s.span(i, "bound")?.takeIf { it.last + 2 < s.words.size && s.has(it.last + 1, "toward") }
        } ?: return null
        val from = lead.last + 2
        val name = s.trimmed(from until s.reason(from + 1), "noise", "go", "polite", "way", "look", "put")?.let { cut(s, it) } ?: return null
        val said = name.map(s::lexeme)
        if (said.any { it.any(NO_GOAL) } || (said.all { it.known } && said.none { it.any("mode.") })) return null
        val clear = lead.first == 0 || s.trimmed(0 until lead.first, "noise", "polite") == null
        return NamedHit(ParseResult.NavigateSearch(s.text(name), go = true), if (clear) Trust.SURE else Trust.ASKED)
    }

    /** "mój cel to kraków": where to, though nobody said to go. */
    private fun aim(s: NamedWords): NamedHit? {
        val lead = s.first("aim")?.takeIf { it.last < s.words.lastIndex } ?: return null
        if (s.trimmed(0..lead.first, "noise", "polite") != lead.first..lead.first) return null
        val from = lead.last + 1
        val name = s.trimmed(from until s.reason(from + 1), "noise", "toward", "polite")?.let { cut(s, it) } ?: return null
        return if (name.any { s.known(it) && s.lexeme(it).number == null }) null else NamedHit(ParseResult.NavigateSearch(s.text(name), go = true), Trust.ASKED)
    }

    /** The place ends where another wish or question starts. */
    private fun cut(s: NamedWords, name: IntRange): IntRange? {
        val end = name.drop(1).firstOrNull { i -> s.lexeme(i).run { any("act.") || "join" in this || "is.not" in this } } ?: (name.last + 1)
        return s.trimmed(name.first until end, "noise", "toward")?.takeIf { it.count() <= MAX_GOAL }
    }

    /** "jest tu gdzieś całodobowa apteka", "паркінг біля театру": a place of a kind with what is said of it. */
    private fun kind(s: NamedWords): NamedHit? {
        val at = s.first("kind") ?: return null
        val asks = s.words.indices.any { it !in at && s.has(it, "seek") }
        val other = s.lexemes.any { it.from !in at && ("is.not" in it || (it.any("obj.") && "obj.here" !in it && "obj.car" !in it)) }
        if (!asks || other) return null
        val name = described(s, at)
        if (s.words.size - name.count() > MAX_ASIDE && s.any("noise") && s.lexemes.count { !it.known } > name.count() + MAX_KIND) return null
        val left = between(0 until s.reason(name.last + 1), listOf(name)).mapNotNull { s.trimmed(it, "noise", "seek", "polite", "find") }
        val clear = left.isEmpty() && !s.told("is.if")
        return NamedHit(ParseResult.NavigateSearch(s.text(name), go = false), if (clear) Trust.SURE else Trust.ASKED)
    }

    /** The place at [at] with the words that describe it: "parking strzeżony", "parkingu w centrum". */
    private fun described(s: NamedWords, at: IntRange): IntRange {
        val from = (at.first downTo maxOf(0, at.first - MAX_KIND)).takeWhile { it == at.first || plain(s, it) }.last()
        // Two strange words behind the place tell why: "аптека, дитина хворіє".
        val right = (at.last + 1).takeIf { plain(s, it) && !plain(s, it + 1) }
        val near = at.last + 1
        val where = near + 1
        val placed = right == null && where < s.words.size && s.words[near].raw in INTO && plain(s, where)
        return from..(right ?: if (placed) (if (plain(s, where + 1)) where + 1 else where) else at.last)
    }

    /** A word that can describe a place: unknown and none of those around a name. */
    private fun plain(s: NamedWords, i: Int): Boolean = i in s.words.indices && !s.known(i) && NamedWords.AROUND.none { s.has(i, it) }
}

/** "dom babci", "дім культури": another place than home. */
private fun named(s: NamedWords, place: Lexeme): Boolean =
    place.to < s.words.size && !s.known(place.to) && NamedWords.AROUND.none { s.has(place.to, it) }

/** "długą 15 mieszkania 3": the number of a flat at an address, not home. */
private fun flat(s: NamedWords, i: Int): Boolean =
    FLAT.matches(s.words[i].raw) && s.lexeme(i - 1).let { it.number != null || !it.known } && !NamedWords.AROUND.any { s.has(i - 1, it) }

private val FLAT = Regex("mieszkan.*|квартир.*")

/** "o której będziemy w domu" asks for no way there. */
private fun asks(s: NamedWords, way: IntRange?): Boolean =
    if (way == null) s.any("go") && !s.any("eta") else !s.any("eta") || s.any("look")

/** "a teraz maanam", "nie, jednak do pracy": the last wish with another name. Pure. */
internal object NamedNext {
    private const val MAX_NAME = 4

    fun read(s: NamedWords, last: ParseResult): NamedHit? {
        val turn = s.first("turn")?.takeIf { it.first <= 1 } ?: return null
        val rest = s.trimmed(turn.last + 1 until s.reason(turn.last + 1), "turn", "noise", "polite", "put", "play", "track") ?: return null
        val result = when (last) {
            is ParseResult.PlayMusic -> title(s, rest)?.let { ParseResult.PlayMusic(it, last.app) }
            ParseResult.Music -> title(s, rest)?.let { ParseResult.PlayMusic(it, null) }
            is ParseResult.YouTube -> title(s, rest)?.let(ParseResult::YouTube)
            is ParseResult.NavigateSearch, is ParseResult.Navigate, is ParseResult.Place -> goal(s, rest)
            else -> null
        }
        return result?.let { NamedHit(it, Trust.ASKED) }
    }

    private fun title(s: NamedWords, at: IntRange): String? =
        s.text(at).takeIf { at.count() <= MAX_NAME && at.any { !s.known(it) } && at.none { s.lexeme(it).any("act.") } }

    private fun goal(s: NamedWords, rest: IntRange): ParseResult? {
        val place = s.lexemes.firstOrNull { it.to > rest.first && ("obj.home" in it || "obj.work" in it) }
        if (place != null) return NamedGoal.to(place, go = true)
        val at = s.trimmed(rest, "toward", "go", "seek", "noise") ?: return null
        val led = at.first > 0 && s.has(at.first - 1, "toward")
        val meant = at.count() <= MAX_NAME && at.none { s.lexeme(it).any("act.") } && (led || at.any { s.has(it, "kind") })
        return if (meant) ParseResult.NavigateSearch(s.text(at), go = led) else null
    }
}
