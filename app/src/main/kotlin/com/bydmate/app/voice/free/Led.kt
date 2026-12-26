package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** A sentence with each verb ahead of its things; [unsure]: a thing in the middle may belong to the verb on either side. */
internal class Led(val tokens: List<String>, val paused: Set<String>, private val unsure: Boolean = false, private val changed: Boolean = false) {

    /** "zamknij okna, szyberdach otwórz bagażnik": put right, nothing risky is done at once. */
    fun settled(said: Understanding): Understanding =
        if (unsure || (changed && Exit.result(said)?.let(Caution::risky) == true)) Exit.asked(said) else said

    fun with(tokens: List<String>, paused: Set<String>): Led = Led(tokens, paused, unsure, changed = true)
    fun doubted(): Led = Led(tokens, paused, unsure = true, changed)
}

/**
 * "otwórz okna, szyberdach i roletę zamknij" as "otwórz okna, zamknij szyberdach i roletę"; and what stands ahead of a verb
 * with a thing of its own goes with the verb before: "zamknij okna, szyberdach otwórz bagażnik" closes the roof. Pure.
 */
internal class Leading(private val s: NamedWords, private val paused: Set<String>, pack: VoiceLangPack, private val and: String) {
    private val said = s.words.map { it.raw }
    private val at = Pauses(s, paused, pack)
    private val rows = Rows(s, at)

    /** The last verb first: putting it right moves nothing ahead of it. */
    fun read(): Led = said.indices.reversed().filter(at::verb).fold(Led(said, paused), ::put)

    private fun put(led: Led, v: Int): Led {
        val from = rows.start(v)
        val cuts = (from + 1 until v).filter { it in at }
        val starts = from == 0 || from in at || at.joins(from - 1)
        val own = if (starts) from else cuts.lastOrNull() ?: return led
        return when {
            rows.closes(v) -> fronted(if (cuts.size > 1 && rows.owned(from) && rows.things(cuts[0], v).all { rows.governs(v, it) }) led.doubted() else led, own, v)
            rows.owned(from) && rows.leads(v) && apart(cuts[0]) && rows.things(cuts[0], v).all { part -> part.any { it.any("obj.") } } ->
                led.with(led.tokens.take(cuts[0]) + and + row(cuts[0], v) + led.tokens.drop(v), led.paused.without(cuts[0], v) + said[v])
            else -> led
        }
    }

    /** A name begins with the pause at [i], unlike "szyby, z tyłu uchyl okna". */
    private fun apart(i: Int): Boolean = s.lexeme(i).from == i

    private fun fronted(led: Led, own: Int, v: Int): Led {
        // A word said twice cannot carry its pause: "вимкни підігрів сидіння, підігрів керма увімкни".
        val twice = own in 1 until v - 1 && said.count { it == said[own] } > 1 && rows.led()
        val things = rows.things(own, v)
        if (things.size < (if (twice) 1 else 2) || !things.all { rows.governs(v, it) }) return led
        val from = (own until v).first { !at.joins(it) }
        val opens = from == own && own > 0 && own in at
        val pauses = led.paused.without(if (from == own) own else from + 1, v)
        val end = rows.end(v)
        return led.with(led.tokens.take(from) + said.subList(v, end) + row(from, v) + led.tokens.drop(end), if (opens) pauses + said[v] else pauses)
    }

    /** No pause is left in the row from [from] to [v]. */
    private fun Set<String>.without(from: Int, v: Int): Set<String> =
        this - (from until v).filter { it in at }.map { said[it] }.filter { word -> said.indices.none { it !in from until v && it in at && said[it] == word } }.toSet()

    /** The words from [from] to [v] with "i" for each pause. */
    private fun row(from: Int, v: Int): List<String> =
        (from until v).flatMap { i -> listOfNotNull(and.takeIf { i > from && i in at && (i - 1..i).none(at::joins) }, said[i]) }
}

/** Where the words of a sentence pause, join and command. Pure. */
internal class Pauses(private val s: NamedWords, private val paused: Set<String>, private val pack: VoiceLangPack) {
    private val said = s.words.map { it.raw }

    /** A word said twice pauses where nothing right ahead of it calls for it. */
    private val pausing: Set<Int> = said.indices.filter { said[it] in paused }.groupBy { said[it] }.values
        .flatMap { same -> if (same.size == 1) same else same.filter { it > 0 && s.lexeme(it).from == it && !calls(s.lexeme(it - 1)) }.ifEmpty { same.takeLast(1) } }.toSet()

    operator fun contains(i: Int): Boolean = i in pausing
    fun joins(i: Int): Boolean = "join" in s.lexeme(i)
    fun verb(i: Int): Boolean = s.lexeme(i).let { it.from == i && it.any("act.") } && s.commands(i, pack)

    private fun calls(l: Lexeme): Boolean = if (l.any("act.")) !ends(l) else "join" in l || (l.any("at.") && !l.any("obj."))

    /** The verb [l] stands behind its things and another one is still to come. */
    private fun ends(l: Lexeme): Boolean =
        l.from > 0 && s.lexeme(l.from - 1).names() && said[l.from] !in paused && (l.to until said.size).any(::verb)
}

/** The things and places in a row ahead of a verb. Pure. */
internal class Rows(private val s: NamedWords, private val at: Pauses) {
    private val size = s.words.size

    /** The verb [v] with how far or how much, when that ends its part. */
    fun end(v: Int): Int = s.lexeme(v).to.let { to -> s.degree(to, at)?.takeIf { ends(it.last + 1) }?.let { it.last + 1 } ?: to }

    /** Where the row ahead of the verb [v] begins. */
    fun start(v: Int): Int {
        var from = v
        while (from > 0 && s.lexeme(from - 1).let { it.names() || "join" in it }) from = s.lexeme(from - 1).from
        while (from < v && at.joins(from) && from !in at) from++
        return from
    }

    /** The row from [from] on stands right behind a verb. */
    fun owned(from: Int): Boolean = from > 0 && from !in at && at.verb(s.lexeme(from - 1).from)

    /** The verb [v] ends its part: only another command may be joined to it. */
    fun closes(v: Int): Boolean = ends(end(v))

    fun ends(to: Int): Boolean = to == size || to in at || (at.joins(to) && commanded(to))

    private fun commanded(from: Int): Boolean = (from until size).firstOrNull { !at.joins(it) && !s.lexeme(it).names() }?.let(at::verb) == true

    /** The verb [v] has a thing of its own behind it, unlike "ogrzewanie włącz fotela". */
    fun leads(v: Int): Boolean {
        val own = (end(v) until size).takeWhile { s.lexeme(it).names() && (it == end(v) || it !in at) }.map(s::lexeme)
        return !at.joins(v - 1) && own.any { it.any("obj.") } && !(s.lexeme(v - 1).any(OF_WHAT) && own[0].any(HEATED))
    }

    /** The first verb was put ahead of its things, or stands there. */
    fun led(): Boolean = (0 until size).first(at::verb).let { it == 0 || things(start(it), it).size > 1 }

    /** "masaż i jej fotel podgrzej", "nawiew na nogi, radio wyłącz": the first is nothing for this verb. */
    fun governs(v: Int, thing: List<Lexeme>): Boolean {
        val verb = s.lexeme(v)
        val others = when {
            verb.any(MOVES) -> RUNS + SEATS
            verb.any(HEATS) -> RUNS + OPENS
            verb.any(SWITCHES) -> OPENS
            else -> emptySet()
        }
        return thing.none { it.any(others) || it.any(BLOWN) }
    }

    /** What is named from [from] to [v], apart where a pause or "i" parts it. */
    fun things(from: Int, v: Int): List<List<Lexeme>> {
        val cuts = listOf(from) + (from + 1 until v).filter { at.joins(it) || it in at } + v
        return cuts.zipWithNext { a, b -> (a until b).map(s::lexeme).filter { it.names() } }.filter { it.isNotEmpty() }
    }
}

/** "skończ grzać fotel", unlike "skończ z klimą" */
internal fun NamedWords.quits(i: Int): Boolean =
    lexeme(i).let { it.from == i && it.to == i + 1 && "act.quit" in it && it.to < words.size && lexeme(it.to).any(HEATS) }

internal val MOVES = setOf("act.open", "act.close", "act.ajar", "act.cover", "act.uncover", "act.shut")
internal val HEATS = setOf("act.heat", "act.cool")
internal val SWITCHES = setOf("act.on", "act.off")
internal val OPENS = setOf("obj.window", "obj.windows", "obj.roof", "obj.shade", "obj.trunk", "obj.frunk", "obj.door")
private val RUNS = setOf("obj.ac", "obj.music", "obj.track", "obj.volume", "obj.massage", "obj.heat", "obj.blow", "obj.fan")
private val SEATS = setOf("obj.seat", "obj.seats", "obj.wheel")
private val BLOWN = setOf("obj.feet", "obj.face")
