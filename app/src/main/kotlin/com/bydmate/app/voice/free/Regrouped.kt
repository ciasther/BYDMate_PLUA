package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** The words of a sentence put where the readers look for them, before its verbs are: see [Leading]. Pure. */
internal class Regrouped(private val lexicon: Lexicon, private val reader: WordReader, private val and: String) {
    private val pack = lexicon.pack
    private val seat = if (pack == VoiceLangPack.UK) "сидіння" else "fotel"

    fun of(tokens: List<String>, paused: Set<String>): Led =
        sequenceOf(::seated, ::excepted, ::measured).fold(Led(tokens, paused)) { led, put -> put(led) }

    /** The pauses of [tokens] that part something: not "okno, pasażera otwórz", "zamknij, okna" or "radio i, klimę". */
    fun pauses(tokens: List<String>, paused: Set<String>): Set<String> {
        val s = read(tokens)
        val at = Pauses(s, paused, pack)
        val tail = Tail(s, at, Rows(s, at))
        return paused - tokens.indices.filter { i ->
            i > 0 && i in at && (tokens[i - 1] in LINKS || tail.led(i) || if (s.lexeme(i).from < i) runsOn(tokens, i, s.lexeme(i).to - i, at) else tail.torn(i))
        }.map(tokens::get).toSet()
    }

    /** "zamknij okno, pasażera": one name to the reader as well, [own] words of it behind the pause, unless the one at [i] begins another: "fotel, jej okno", "fotel, jej jest zimno". */
    private fun runsOn(tokens: List<String>, i: Int, own: Int, at: Pauses): Boolean {
        val s = read(tokens.drop(i))
        val to = (own until s.words.size).firstOrNull { !s.lexeme(it).names() } ?: s.words.size
        val ends = i + to == tokens.size || i + to in at || at.joins(i + to) || (at.verb(i + to) && (0 until i).none(at::verb))
        // "ближнє, світло"
        val inside = (0 until own).any { s.lexeme(it).any("obj.") }
        return ends && (inside || (0 until to).none { s.lexeme(it).any("obj.") } || read(tokens.take(i)).lexemes.none { it.any("obj.") })
    }

    /** "podgrzej żonie, a mnie wyłącz" is about the seats. */
    private fun seated(led: Led): Led {
        val s = read(led.tokens)
        val at = Pauses(s, led.paused, pack)
        if (s.lexemes.any { it.any("obj.") }) return other(led, s, at)
        val verbs = led.tokens.indices.filter(at::verb).map(s::lexeme)
        val seats = verbs.size > 1 && verbs[0].any(HEATS) && verbs.all { it.any(HEATS + SWITCHES) } && s.lexemes.any { it.any("at.") }
        if (!seats) return led
        return Led(led.tokens.take(verbs[0].to) + seat + led.tokens.drop(verbs[0].to), led.paused)
    }

    /** "podgrzej fotel żony, a mój wyłącz i zamknij okna": the seat is still meant. */
    private fun other(led: Led, s: NamedWords, at: Pauses): Led {
        val v = led.tokens.indices.firstOrNull { at.verb(it) && s.lexeme(it).any(SWITCHES) } ?: return led
        val from = (v - 1 downTo 1).firstOrNull { it in at || at.joins(it - 1) } ?: return led
        val whose = (from until v).all { s.lexeme(it).any("at.") && !s.lexeme(it).any("obj.") }
        val heated = s.lexeme(0).any(HEATS) && (0 until from).any { s.lexeme(it).any(CHAIRS) }
        val alone = v + 1 < s.words.size && (v + 1 in at || at.joins(v + 1))
        return if (whose && heated && alone) Led(led.tokens.take(v) + seat + led.tokens.drop(v), led.paused) else led
    }

    /** "zamknij okna oprócz mojego, włącz klimę": the exception ends with the pause, as it does with "i". */
    private fun excepted(led: Led): Led {
        val s = read(led.tokens)
        val at = Pauses(s, led.paused, pack)
        val apart = { i: Int -> i > 0 && i in at && !at.joins(i) && !at.joins(i - 1) && (s.commands(i, pack) || s.lexeme(i).any("obj.")) }
        if (s.lexemes.none { s.leavesOut(it) }) return led
        return Led(led.tokens.indices.flatMap { listOfNotNull(and.takeIf { _ -> apart(it) }, led.tokens[it]) }, led.paused)
    }

    /** "otwórz okna i dach, tylko trochę" as "otwórz trochę okna i dach": what is said last goes for all of them. */
    private fun measured(led: Led): Led {
        val s = read(led.tokens)
        val at = Pauses(s, led.paused, pack)
        val tail = Tail(s, at, Rows(s, at))
        val v = led.tokens.indices.lastOrNull { at.verb(it) && s.lexeme(it).any(MOVES) && tail.measure(it) != null } ?: return led
        val how = tail.measure(v) ?: return led
        val end = s.lexeme(v).to
        val between = (end until how.first).takeWhile { s.lexeme(it).names() || at.joins(it) }.map(led.tokens::get)
        val told = led.tokens.take(end) + led.tokens.slice(how) + between + led.tokens.drop(how.last + 1)
        return Led(told, led.paused - led.tokens.subList(end + between.size, how.first + 1).toSet())
    }

    private fun read(tokens: List<String>): NamedWords = reader.words(tokens).let { NamedWords(it, reader.read(it), lexicon.named, pack) }

    private companion object {
        /** Unlike "później, włącz klimę". */
        val LINKS = setOf("i", "oraz", "a", "і", "й", "та", "а")
    }
}

/** "oprócz mojego", "ale nie moje" */
internal fun NamedWords.leavesOut(l: Lexeme): Boolean {
    val place = l.to < words.size && lexeme(l.to).let { it.any("at.") || it.any("obj.") }
    val refused = "is.not" in l && (l.to - l.from > 1 || (l.from > 0 && "is.only" in lexeme(l.from - 1)))
    return place && ("is.except" in l || "is.without" in l || refused)
}
