package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/**
 * Finds the wish inside a longer speech: "dzwoni szef, więc wycisz muzykę", "przeskocz to, nie znoszę tej piosenki".
 * Only a clause complete by itself counts; talk of another time, a condition or somebody's words hide none. Pure.
 */
internal class Extract(private val clauses: ClauseReader) {

    /** The complete clauses of [said]; asked about unless all the rest is understood and the wish moves nothing open. */
    fun read(words: List<Word>, said: List<Lexeme>): Reading? {
        val lexemes = afterSo(said)
        if (lexemes.size > MAX_LEXEMES || elsewhere(lexemes)) return null
        val found = found(words, lexemes)
        val rest = lexemes.filterIndexed { i, _ -> found.none { i in it.first } }
        val sense = if (found.isEmpty() || hidden(lexemes, found, rest)) null else Senses.join(found.flatMap { it.second.senses })
        val done = sense as? Sense.Do ?: return sense?.let { reading(it, found.size, lexemes) }
        val sure = rest.all { it.known } && rest.none { it.any("act.") || it.any("obj.") || it.number != null || "is.not" in it }
        return reading(if (sure && !opens(done.result)) done else done.copy(ask = true), found.size, lexemes, if (sure) 0 else 1)
    }

    private fun found(words: List<Word>, lexemes: List<Lexeme>): List<Pair<IntRange, Clause>> {
        val found = ArrayList<Pair<IntRange, Clause>>()
        var at = 0
        while (at < lexemes.size) {
            val hit = if (starts(lexemes, at)) longest(words, lexemes, at) else null
            if (hit != null) found.add(hit)
            at = (hit?.first?.last ?: at) + 1
        }
        return found
    }

    /** True when the [rest] of the speech takes back or turns around what was [found]. */
    private fun hidden(lexemes: List<Lexeme>, found: List<Pair<IntRange, Clause>>, rest: List<Lexeme>): Boolean = when {
        rest.any { it.any(DOUBTS) && "is.that" !in it } || !introduced(lexemes, found.first().first.first) -> true
        // "zamknij okno kierowcy, nie czekaj, pasażera" puts it right.
        rest.any { "is.not" in it } && rest.any(::names) -> true
        // "zostaw mi dach zamknięty" does not ask whether it is.
        else -> found.filter { (_, c) -> c.senses.any(::answers) }.any { (at, _) ->
            rest.any { it.any(WISHES) || it.any("act.") } || lexemes.getOrNull(at.last + 1)?.known == false
        }
    }

    private fun reading(sense: Sense, count: Int, lexemes: List<Lexeme>, unknown: Int = 0) =
        Reading(sense, count, unknown, lexemes.size, approx = false, leaned = false)

    /** A clause starts where the speech turns, at a verb, or behind words that mean nothing here. */
    private fun starts(lexemes: List<Lexeme>, at: Int): Boolean {
        val l = lexemes[at]
        if (l.soft || !l.known || BREAKS.any { it in l }) return false
        val before = lexemes.take(at).lastOrNull { !it.soft && "prep" !in it }
        return before == null || !before.known || BREAKS.any { it in before } || l.any("act.") && "is.not" !in before
    }

    private fun longest(words: List<Word>, lexemes: List<Lexeme>, at: Int): Pair<IntRange, Clause>? {
        val stop = (at until lexemes.size).firstOrNull { i -> i > at && (WHY.any { it in lexemes[i] } || !lexemes[i].known) } ?: lexemes.size
        return (minOf(stop, at + MAX_CLAUSE) downTo at + 1).firstNotNullOfOrNull { end ->
            if (!ends(lexemes, end)) null else clauses.complete(words, lexemes.subList(at, end))?.let { (at until end) to it }
        }
    }

    /** No number, place or amount may be cut off from its clause. */
    private fun ends(lexemes: List<Lexeme>, end: Int): Boolean {
        if ("prep" in lexemes[end - 1] || "is.not" in lexemes[end - 1]) return false
        val next = lexemes.drop(end).firstOrNull { !it.soft } ?: return true
        return !next.known || BREAKS.any { it in next } || next.any("act.") || "is.not" in next
    }

    /** "mama prosi, żeby zamknąć okno" are somebody's words, "nie otwieraj" forbids. */
    private fun introduced(lexemes: List<Lexeme>, at: Int): Boolean {
        val before = lexemes.take(at)
        val last = before.lastOrNull { !it.soft || "is.that" in it } ?: return true
        return "is.not" !in last && !("is.that" in last && before.any { !it.known })
    }

    /** "ile mam | przejechane": a question that goes on in unknown words is another one. */
    private fun answers(sense: Sense): Boolean = (sense as? Sense.Do)?.result is ParseResult.Ask

    private fun opens(result: ParseResult): Boolean = Results.commands(result).mapNotNull(CommandShape::frame)
        .any { it.any("act.open", "act.ajar", "act.unlock") && "obj.shade" !in it }

    private companion object {
        const val MAX_LEXEMES = 30
        const val MAX_CLAUSE = 9
        val WHY = listOf("why", "aside", "is.so", "is.that", "is.only")
        val BREAKS = WHY + "join"

        /** Another time, somebody else's words: not a request to the car. */
        val NOT_NOW = setOf("later", "chat", "is.tell", "is.third", "is.cond")
        val WISHES = setOf("is.want", "is.wish", "is.keep")
        val DOUBTS = setOf("is.if", "is.q")

        /** "dzwoni szef, więc wycisz": whoever it is about, the wish comes after. */
        fun afterSo(said: List<Lexeme>): List<Lexeme> {
            val so = said.indexOfLast { "is.so" in it }
            return if (so > 0 && said.take(so).none { it.any(NOT_NOW - "chat") }) said.drop(so + 1) else said
        }

        /** Another time, somebody else, or a comparison with something unknown. */
        fun elsewhere(lexemes: List<Lexeme>): Boolean = lexemes.any { it.any(NOT_NOW) } ||
            lexemes.indices.any { i -> i > 0 && "is.like" in lexemes[i] && !lexemes[i - 1].known }

        fun names(l: Lexeme): Boolean = l.any("at.") || l.any("obj.") || l.number != null
    }
}
