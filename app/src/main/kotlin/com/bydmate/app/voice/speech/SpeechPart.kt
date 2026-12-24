package com.bydmate.app.voice.speech

/** One thing said, "Grzeję |fotel kierowcy|, poziom 2": [obj] may share [head] and [tail] with a neighbour; null never does. */
internal data class SpeechPart(val head: String, val obj: String?, val tail: String) {

    fun named(name: String) = SpeechPart(head.replace(NAME, name), obj?.replace(NAME, name), tail.replace(NAME, name))

    companion object {
        private const val NAME = "{name}"
        private const val PIECES = 3

        fun parse(text: String): SpeechPart {
            val pieces = text.split('|')
            if (pieces.size == 1) return SpeechPart(text, null, "")
            require(pieces.size == PIECES && pieces[0].isNotBlank() && pieces[1].isNotBlank()) { "bad object bars in \"$text\"" }
            return SpeechPart(pieces[0], pieces[1], pieces[2])
        }
    }
}

/** Several things as one sentence. [and] joins inside a sentence, [then] joins sentences that already hold an "and". */
internal class SpeechJoiner(private val and: String, private val then: String, private val more: String) {

    fun join(parts: List<SpeechPart>): String {
        val all = parts.distinct()
        val shown = all.take(MAX_SAID)
        val hidden = all.size - shown.size
        val clauses = mutableListOf<MutableList<SpeechPart>>()
        for (part in shown) {
            val last = clauses.lastOrNull()
            if (last != null && last.first().sharesVerbWith(part)) last += part else clauses += mutableListOf(part)
        }
        if (hidden > 0) return sentence(clauses.map { clause(it, ", ") } + "$more $hidden", " $and ")
        val said = clauses.map { clause(it, " $and ") }
        return sentence(said, if (said.any { " $and " in it }) " $then " else " $and ")
    }

    /** Button label of several things: "okna i dach". */
    fun list(items: List<String>): String = enumerate(items.distinct(), " $and ")

    private fun SpeechPart.sharesVerbWith(other: SpeechPart) =
        obj != null && other.obj != null && head == other.head && tail == other.tail

    private fun clause(parts: List<SpeechPart>, last: String): String =
        parts.first().run { head + enumerate(parts.mapNotNull { it.obj }, last) + tail }

    private fun sentence(clauses: List<String>, last: String): String =
        enumerate(clauses.mapIndexed { i, c -> if (i == 0) c else c.replaceFirstChar { it.lowercase() } }, last)

    /** A piece with a comma of its own ("fotel kierowcy, poziom 2") is closed by one before the last joiner. */
    private fun enumerate(items: List<String>, last: String): String {
        if (items.size < 2) return items.joinToString("")
        val comma = if (',' in items[items.size - 2] && !last.startsWith(",")) "," else ""
        return items.dropLast(1).joinToString(", ") + comma + last + items.last()
    }

    private companion object {
        const val MAX_SAID = 3
    }
}
