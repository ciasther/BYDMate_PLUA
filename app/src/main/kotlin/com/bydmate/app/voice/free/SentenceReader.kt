package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack

/** What a sentence comes to: [sense] is null when it holds nothing for the car. */
internal class Reading(val sense: Sense?, val clauses: Int, val unknown: Int, val meaningful: Int, val approx: Boolean, val leaned: Boolean)

/** Splits a sentence into clauses, settles "nie X, tylko Y" and what is said to somebody else. Pure. */
internal class SentenceReader(private val clauses: ClauseReader, private val lexicon: Lexicon) {
    private val extract = Extract(clauses)

    fun read(words: List<Word>, heard: List<Lexeme>, memory: ParseResult?): Reading? {
        val lexemes = untilTag(Exceptions.wanted(heard))
        if (unfinished(lexemes)) return null
        if (Halt.ends(lexemes)) return Reading(Halt.read(lexemes, memory), 1, 0, lexemes.size, approx = false, leaned = false)
        clauses.phrase(words, lexemes, maxExtra = 0)?.let { return reading(it, 1, lexemes, leaned = false) }
        withoutReason(words, lexemes, memory)?.let { return it }
        symptom(lexemes)?.let { return it }
        if (notForUs(words, lexemes, memory != null)) return null
        memory?.let { Again.read(lexemes, it) }?.let {
            return Reading(Sense.Do(it, ask = it is ParseResult.Command), 1, 0, lexemes.size, approx = false, leaned = true)
        }
        return request(words, lexemes, memory?.let(Recall::frame))
    }

    /** "szyba zaszła mgłą": told in the past or by the way, but about the car. */
    private fun symptom(lexemes: List<Lexeme>): Reading? =
        if (lexemes.any { it.any(NOT_NOW) || "chat" in it || "is.third" in it }) null
        else lexicon.symptoms.read(lexemes)?.let { Reading(it, 1, 0, lexemes.size, approx = false, leaned = false) }

    /** The wish found inside a longer speech, see [Extract]. */
    fun drawn(words: List<Word>, heard: List<Lexeme>): Reading? =
        if (Halt.ends(heard) || unfinished(heard)) null else Exceptions.wanted(heard).takeIf { it.isNotEmpty() }?.let { extract.read(words, it) }

    /** "zamknij okno, bo pada": what stands before the reason. */
    private fun withoutReason(words: List<Word>, lexemes: List<Lexeme>, memory: ParseResult?): Reading? {
        val reason = lexemes.indexOfFirst { "aside" in it }
        val wish = if (reason <= 0) null else read(words, lexemes.subList(0, reason), memory)?.takeIf { it.unknown == 0 && it.sense != null }
        val more = if (wish == null) emptyList() else goesOn(words, lexemes.drop(reason + 1), lexicon.pack)
        if (wish == null || more.isEmpty()) return wish
        val whole = read(words, lexemes.subList(0, reason) + more, memory)?.takeIf { it.unknown == 0 && it.sense != null }
        return whole ?: (wish.sense as? Sense.Do)?.let { Reading(it.copy(ask = true), wish.clauses, 0, wish.meaningful, wish.approx, wish.leaned) } ?: wish
    }

    private fun request(words: List<Word>, lexemes: List<Lexeme>, base: Frame?): Reading? {
        val (said, before) = Correction.read(lexemes, base) ?: return null
        val chunks = Chunks.of(said)
        val read = readAll(words, chunks, before) ?: return null
        val leaned = before != null && chunks.size == 1 && Frame.of(said).let { !it.hasAct || !it.hasObject }
        return reading(read, read.senses.size, said, leaned)
    }

    private fun reading(c: Clause, count: Int, lexemes: List<Lexeme>, leaned: Boolean) =
        Reading(Senses.join(c.senses), count, c.unknown, lexemes.count { !it.soft && "join" !in it && "prep" !in it }, c.approx, leaned)

    /** A story, a third person, another time: not a request to the car. */
    fun notForUs(words: List<Word>, lexemes: List<Lexeme>, talking: Boolean): Boolean {
        if (lexemes.any { it.any(NOT_NOW) || ("is.third" in it && !talking) }) return true
        // A song or a place may be called anything.
        if (lexemes.firstOrNull { !it.soft }?.let { l -> OWN_NAME.any { it in l } } == true) return false
        return lexemes.any { "chat" in it || (!it.known && Spelling.looksPast(words[it.from].raw, lexicon.pack)) }
    }

    /** Stops at a joiner ("włącz klimę a potem") or starts in the middle ("bo zimno"). */
    private fun unfinished(lexemes: List<Lexeme>): Boolean {
        val said = lexemes.filter { !it.soft || "why" in it }
        return said.isEmpty() || "join" in said.last() || "why" in said.first()
    }

    private fun readAll(words: List<Word>, chunks: List<List<Lexeme>>, memory: Frame?): Clause? {
        var base = memory
        var all: Clause? = null
        chunks.forEachIndexed { i, chunk ->
            val clause = clauses.read(words, chunk, base) ?: clauses.read(words, chunk, chunks.getOrNull(i + 1)?.let(Frame::of)) ?: return null
            all = all?.and(clause)?.asked(all, clause) ?: clause
            base = clause.frame ?: base
        }
        return all
    }

    /** "zimno, a potem włącz klimę": unclear whether the feeling asks for something of its own. */
    private fun Clause.asked(a: Clause?, b: Clause): Clause =
        if (a == null || a.felt == b.felt) this else asked()

    private companion object {
        val NOT_NOW = setOf("later", "is.tell", "is.cond")
        val OWN_NAME = listOf("act.play", "act.find", "act.go", "act.route")

        /** "zamknij okna, co": the word that only asks for a nod is left out. */
        fun untilTag(lexemes: List<Lexeme>): List<Lexeme> {
            if (lexemes.size <= 2 || "is.q" !in lexemes.last()) return lexemes
            val said = lexemes.dropLast(1)
            val request = said.none { "is.q" in it || "is.if" in it } && Frame.of(said).run { hasAct && hasObject }
            return if (request) said else lexemes
        }
    }
}

/** "..., bo duszno, ale tylko z tyłu", "..., bo wieje, i włącz klimę": what the driver adds behind the reason. */
private fun goesOn(words: List<Word>, behind: List<Lexeme>, pack: VoiceLangPack): List<Lexeme> {
    // One word with something behind it: "навстіж" or "muszę dojechać" is still the reason.
    val verbs = behind.dropLast(1).map { l -> l.takeIf { it.any("act.") && "is.want" !in it && "act.go" !in it && it.to - it.from == 1 } }
    val command = verbs.indexOfFirst { it != null && Mood.of(words[it.from], pack) == Mood.COMMAND }
    val narrows = behind.indices.firstOrNull { i -> "is.only" in behind[i] && behind.drop(i).any { l -> l.any("at.") || l.any("amt.") || l.number != null } }
    val at = listOfNotNull(command.takeIf { it >= 0 }, narrows).minOrNull() ?: return emptyList()
    // Several "ale", "tylko" and "nie" before it belong to it.
    val from = (at downTo 1).takeWhile { i -> i == at || behind[i].run { breaks || "is.not" in this || soft } }.lastOrNull() ?: at
    return behind.drop(from)
}
