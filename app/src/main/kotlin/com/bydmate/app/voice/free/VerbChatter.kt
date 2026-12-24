package com.bydmate.app.voice.free

/** What people say around a turning verb without changing its meaning: politeness, impatience, a mishap told. Pure. */
internal class VerbChatter(private val verbs: TurningVerbs, private val shape: VerbShape) {

    fun able(said: List<String>): List<String> = words(said.joinToString(" ").replaceFirst(shape.able, ""))

    /** "klima włączyła się przypadkiem" wants it off again. */
    fun slipped(said: List<String>): List<String>? {
        val at = said.indexOfFirst { verbs.at(it) != null && shape.past.matches(it) }
        val slip = shape.slip.containsMatchIn(said.joinToString(" ")) && said.none { it == shape.not || it in shape.whether }
        if (at < 0 || !slip) return null
        val undone = shape.undo[verbs.at(said[at])?.command] ?: return null
        val rest = said.filterIndexed { i, t -> i != at && t !in shape.self }.joinToString(" ")
        return listOf(undone) + words(rest.replace(shape.slip, " "))
    }

    /** "czy nie wyłączyłbyś", "чи не могли б ви" refuse nothing. */
    fun asking(tokens: List<String>): List<String> =
        if (!verbs.would(tokens)) unasked(insisted(tokens)) else tokens.filterIndexed { i, t -> !(t == shape.not && tokens.getOrNull(i - 1) in shape.whether) }

    /** "nie nie, wyłącz": a no to what was done; nobody says "nie wyłącz" for "nie wyłączaj". */
    private fun insisted(tokens: List<String>): List<String> {
        val nos = tokens.takeWhile { it in shape.no || it == shape.not }.size
        val order = tokens.getOrNull(nos)
        return if (nos > 1 && order != null && verbs.at(order)?.command == order) tokens.drop(nos) else tokens
    }

    /** "włącz klimę, czy nie", "увімкни клімат, чи мені самому це робити": the tail asks nothing. */
    private fun unasked(tokens: List<String>): List<String> {
        val at = tail(tokens) ?: return tokens
        return if (tokens.take(at).any { verbs.at(it) != null && !verbs.told(it) }) tokens.take(at) else tokens
    }

    /** "zamknąć okna, czy nie": the driver is not sure. */
    fun wonders(tokens: List<String>): Boolean = tail(tokens)?.let { at -> tokens.take(at).none(verbs::orders) } == true

    private fun tail(tokens: List<String>): Int? {
        val at = tokens.indexOfLast { it in shape.whether }
        val tail = tokens.drop(at + 1)
        val empty = tail.size == 1 && tail[0] in shape.no || tail.take(NEAR).any { it.startsWith(shape.alone) }
        return at.takeIf { it > 0 && empty }
    }

    /** [tokens] without the words of impatience before the verb. */
    fun unurged(tokens: List<String>): List<String> {
        val at = tokens.indexOfFirst { verbs.at(it) != null }
        val ahead = tokens.take(at)
        val before = ahead.joinToString(" ")
        val who = ahead.indexOfFirst { it in shape.who }
        return when {
            verbs.told(tokens[at]) -> tokens
            shape.urges.containsMatchIn(before) -> words(before.replace(shape.urges, " ")).filter { it !in shape.tired } + tokens.drop(at)
            who >= 0 && ahead.drop(who + 1).all { it in shape.tired } -> tokens.take(who) + tokens.drop(at)
            else -> tokens
        }
    }

    private fun words(text: String): List<String> = text.split(' ').filter { it.isNotEmpty() }

    private companion object {
        const val NEAR = 3
    }
}
