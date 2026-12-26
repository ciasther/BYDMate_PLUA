package com.bydmate.app.voice.free

/** What belongs to a row of things though it stands apart from it: how far they go, or whose they are. Pure. */
internal class Tail(private val s: NamedWords, private val at: Pauses, private val rows: Rows) {

    /** How far the things of the verb [v] go when it is said last: "okna i dach do połowy", "okna i dach otwórz, tylko trochę". */
    fun measure(v: Int): IntRange? {
        val own = s.lexeme(v).to
        val to = (own until s.words.size).firstOrNull { !s.lexeme(it).names() && !at.joins(it) } ?: return null
        val from = (to until s.words.size).firstOrNull { "is.only" !in s.lexeme(it) } ?: return null
        val how = s.degree(from, at)?.takeIf { rows.ends(it.last + 1) } ?: return null
        val row = if (to > own) own until to else rows.start(v) until v
        val things = rows.things(row.first, row.last + 1)
        val joins = row.filter(at::joins)
        // "okna, a dach trochę", "okna, potem dach do połowy": only the roof.
        val together = joins.isNotEmpty() && joins.all { s.words[it].raw in ROW } && !(to > own && own in at)
        return how.takeIf { together && things.size > 1 && things.all { part -> part.any { it.any(OPENS) } && rows.governs(v, part) } }
    }

    /** The pause at [i] stands within one name: "okno, pasażera", "jej, fotel", "ogrzewanie, fotela". */
    fun torn(i: Int): Boolean {
        val v = verb(i) ?: return false
        val from = rows.start(v)
        val cuts = (from + 1 until v).filter { it in at || at.joins(it) }
        val within = i in cuts && !at.joins(i)
        if (!within || (rows.owned(from) && i == cuts[0])) return false
        val ahead = ((cuts.lastOrNull { it < i } ?: from) until i).map(s::lexeme).filter(Lexeme::names)
        val behind = (i until (cuts.firstOrNull { it > i } ?: v)).map(s::lexeme)
        return ahead.isNotEmpty() && (places(ahead, behind) || places(behind, ahead) || (ahead.last().any(OF_WHAT) && behind[0].any(HEATED)))
    }

    /** The verb behind the row from [i] on, unlike "wszystko, dach zostaw". */
    private fun verb(i: Int): Int? =
        (i until s.words.size).firstOrNull { !s.lexeme(it).names() && !at.joins(it) }?.takeIf { at.verb(it) && "is.keep" !in s.lexeme(it) }

    /** Only the first verb stands ahead of the pause at [i], and its things right behind: "zamknij, okna oprócz mojego". */
    fun led(i: Int): Boolean {
        val next = (i until s.words.size).firstOrNull { !s.lexeme(it).names() && !at.joins(it) }
        val alone = s.lexeme(0).let { it.any("act.") && it.to == 1 && i == 1 }
        return alone && s.lexeme(i).names() && (next == null || !at.verb(next) || next in at || at.joins(next - 1))
    }

    /** [place] says only where, and [thing] does not say it. */
    private fun places(place: List<Lexeme>, thing: List<Lexeme>): Boolean =
        place.none { l -> l.any("obj.") && "obj.all" !in l } && thing.any { it.any(PLACED) } && thing.none { it.any("at.") }
}

/** "do połowy", "na 30 procent" from the word [from] up to the next pause. */
internal fun NamedWords.degree(from: Int, at: Pauses): IntRange? {
    val to = (from until words.size).firstOrNull { i -> (i > from && i in at) || !lexeme(i).let { it.any("amt.") || it.number != null || "unit.percent" in it || "unit.to" in it || "prep" in it } } ?: words.size
    val said = (from until to).map(::lexeme)
    return (from until to).takeIf { said.any { it.any("amt.") } || said.any { "unit.percent" in it } }
}

/** "i", unlike "a" and "a potem": one row for one verb. */
private val ROW = setOf("i", "oraz", "і", "й", "та")
private val PLACED = setOf("obj.window", "obj.windows", "obj.seat", "obj.seats")

/** "zamknij okna, klima", "wyłącz klimę, mapa": the only verb of [tokens] says nothing of a thing behind the first one. */
internal fun WordReader.strays(tokens: List<String>, paused: Set<String>): Boolean {
    val said = read(words(tokens))
    val verb = said.singleOrNull { it.any("act.") } ?: return false
    // "klima, ciszej" has one more command behind it, "muzykę ciszej" is one itself.
    val more = said.firstOrNull { it.any("cmp.") && it.from > verb.from }
    if (more != null && tokens[more.from] !in paused) return false
    val things = said.takeWhile { it !== more }.filter { it.any("obj.") }.drop(1)
    return if (verb.any(MOVES)) !things.all { it.any(OPENS + SHUT) } else verb.any(SWITCHES) && things.any { it.any(OPENS + "obj.nav") }
}

private val SHUT = setOf("obj.mirrors", "obj.all", "obj.car")
