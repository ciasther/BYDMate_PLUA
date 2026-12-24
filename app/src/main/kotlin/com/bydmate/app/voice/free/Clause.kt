package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/**
 * One or more clauses understood: their [senses] in order, the clause a next one may lean on ([frame]),
 * how many words nobody knows ([unknown]), whether some word was only guessed ([approx]), and [ownWords]
 * when a clause is free text (a destination, a song).
 */
internal data class Clause(
    val senses: List<Sense>,
    val frame: Frame?,
    val unknown: Int = 0,
    val approx: Boolean = false,
    val ownWords: Boolean = false,
    /** What the driver feels ("zimno mi"), not what to do: next to a request it is only the reason for it. */
    val felt: Boolean = false,
) {
    operator fun plus(next: Clause): Clause = when {
        felt && !next.felt -> next.copy(unknown = unknown + next.unknown, approx = approx || next.approx)
        next.felt && !felt -> copy(unknown = unknown + next.unknown, approx = approx || next.approx)
        else -> and(next)
    }

    fun asked() = copy(senses = senses.map { if (it is Sense.Do) it.copy(ask = true) else it })

    /** Both of them, even when one is a feeling. */
    fun and(next: Clause) =
        Clause(senses + next.senses, next.frame ?: frame, unknown + next.unknown, approx || next.approx, ownWords || next.ownWords, felt && next.felt)
}

/** The one outcome of several clauses. */
internal object Senses {
    /** All of [senses] as one, or null when a question of its own cannot stand among others. */
    fun join(senses: List<Sense>): Sense? {
        val different = senses.distinct()
        different.singleOrNull()?.let { return it }
        val done = different.map { it as? Sense.Do ?: return null }
        if (Results.clash(done.map { it.result })) return null
        return Sense.Do(Results.join(done.map { it.result }).let(::settled) ?: return null, ask = done.any { it.ask } || done.count { it.result is ParseResult.Ask } in 1 until done.size)
    }

    private fun settled(result: ParseResult): ParseResult? =
        result.takeUnless { it is ParseResult.Sequence && it.parts.any { p -> p in SESSION } }

    private val SESSION = setOf(ParseResult.Undo, ParseResult.Cancel, ParseResult.End)
}
