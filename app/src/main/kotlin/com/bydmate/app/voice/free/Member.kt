package com.bydmate.app.voice.free

/** What stands between two pauses beside the [orders] of a sentence, taken as a whole: "jutro u babci, zamknij okna". Pure. */
internal class Member(private val s: NamedWords, private val paused: Set<String>, private val orders: List<Int>, private val time: OtherTime) {
    private val tokens = s.words.map { it.raw }

    /** The member that starts at the word [i] when all of it is the time of a command, and how that waits; null when it tells something. */
    fun waits(i: Int): Pair<IntRange, Waits>? {
        val starts = i == 0 || tokens[i] in paused
        if (!starts || orders.isEmpty()) return null
        // "później, przed kościołem, otwórz okna": the pause between them parts nothing. Only the word behind a pause is known: "w sobotę w szkole" has none.
        val far = generateSequence(end(i)) { at -> end(at).takeIf { at < tokens.size && quiet(at until it) } }.last()
        return whole(i until far, (i + 1 until far).any { tokens[it] in paused && tokens[it] != tokens[i] }) ?: whole(i until end(i), false)
    }

    /** How [part] waits; [joined]: it goes over a pause. */
    private fun whole(part: IntRange, joined: Boolean): Pair<IntRange, Waits>? {
        val times = part.mapNotNull { n -> time.at(n, clauses = false)?.takeIf { it.last <= part.last } }
        val said = part.map { n -> tokens[n].takeIf { times.none { n in it } }.orEmpty() }
        val loose = Phrases.loose(said).filter { said[it].isNotEmpty() }
        val bare = loose.all { s.lexeme(it + part.first).soft || said[it] in LINK || said[it] in WHERE }
        val told = part in times || (joined && !bare) || loose.any { Phrases.tells(said, it) }
        return when {
            told || part == tokens.indices || !quiet(part) -> null
            times.isNotEmpty() -> part to if (bare) Waits.LATER else Waits.MAYBE
            bare && maybe(part) -> part to Waits.MAYBE
            else -> null
        }
    }

    /** "włącz muzykę do wieczora u babci" */
    fun evenings(i: Int): IntRange? = (i..i + 1).takeIf { tokens.evening(i + 1) }?.let { trailed(it).takeIf { all -> all != it } }

    private fun maybe(part: IntRange): Boolean =
        part.any { Circumstance.at(s, it, part.last + 1, it == part.first, true)?.second == Waits.MAYBE } || (part.count() > 2 && part.any(tokens::evening))

    /** "włącz muzykę o ósmej w restauracji": where and with whom belongs to the [time], it is no title. */
    fun trailed(time: IntRange): IntRange {
        val end = end(time.last)
        val music = (0 until time.first).any { "obj.music" in s.lexeme(it) }
        return if (music && Phrases.loose(tokens.subList(time.last + 1, end)).isEmpty()) time.first until end else time
    }

    fun ends(time: IntRange): Boolean = (time.last + 1).let { it == tokens.size || tokens[it] in paused || s.because(it) }

    /** "завтра маю роботу, увімкни музику": from [i] on something is told up to the pause ahead of the [verb]. */
    fun tells(i: Int, verb: Int): Boolean = end(i) <= verb && tokens.subList(i, end(i)).let { said -> said.indices.any { Phrases.tells(said, it) } }

    /** Something stands ahead of "jak" at [i] to be compared: "kierownica jak lód", unlike "a jak deszcz". */
    fun likens(i: Int): Boolean {
        val from = (i downTo 1).firstOrNull { tokens[it] in paused || s.because(it - 1) || (tokens[it - 1] in SO && tokens.getOrNull(it - 2) in BUT) } ?: 0
        val ahead = from until i
        val times = ahead.mapNotNull { time.at(it, clauses = false) }
        return quiet(ahead) && ahead.any { n -> !s.lexeme(n).soft && tokens[n] !in LINK && times.none { n in it } }
    }

    /** Nothing is ordered or explained in [part]. */
    private fun quiet(part: IntRange): Boolean = part.none { it in orders || s.because(it) || s.has(it, "remind") }

    private fun end(i: Int): Int = (i + 1 until tokens.size).firstOrNull { tokens[it] in paused } ?: tokens.size

    private companion object {
        val SO = setOf("to", "то")
        val BUT = setOf("a", "а")
        val WHERE = setOf("додому", "вдома", "удома", "вночі", "уночі")
    }
}

/** "do wieczora z żoną", while "do wieczora" alone may be a farewell. */
private fun List<String>.evening(i: Int): Boolean = getOrNull(i) in EVENING && getOrNull(i - 1) in UNTIL

private val UNTIL = setOf("do", "до")
private val EVENING = setOf("wieczora", "вечора")
