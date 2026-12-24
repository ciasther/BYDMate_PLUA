package com.bydmate.app.voice.free

/** "dojadę do Krakowa", "вистачить батареї до Львова": whether the charge lasts to a place, answered with the range. Pure. */
internal object Reach {
    private const val MAX_PLACE = 3
    private val SAVED = setOf("obj.work", "obj.home")
    private val ON = setOf("na", "z", "przy", "на", "з", "із")
    private val CHARGE = setOf("obj.battery", "obj.charge")
    private val RANGE = ResultCode.parse("ASK:range")

    fun read(s: NamedWords): NamedHit? {
        val lead = s.first("reach") ?: return null
        val to = toward(s, lead.last + 1) ?: return null
        val end = onCharge(s, to + 1)
        val name = if (to + 1 < end) s.trimmed(to + 1 until end, "noise", "polite") else null
        val ahead = if (lead.first > 0) s.trimmed(0 until lead.first, "noise", "polite", "seek") else null
        val clear = ahead == null || ahead.all { s.lexeme(it).any("is.if") }
        return if (name == null || !place(s, name) || !clear) null else RANGE?.let { NamedHit(it, Trust.SURE) }
    }

    /** Where the "do" before the place stands: "starczy mi na to, żeby dojechać do Krakowa". */
    private fun toward(s: NamedWords, from: Int): Int? {
        var to = from
        while (to < s.words.size) {
            val again = s.span(to, "reach")
            to = when {
                again != null -> again.last + 1
                s.has(to, "toward") -> return to
                s.lexeme(to).soft || s.has(to, "noise") -> to + 1
                else -> return null
            }
        }
        return to
    }

    /** Where "na tej baterii" begins behind the place; the end when nothing like that is said. */
    private fun onCharge(s: NamedWords, from: Int): Int =
        (from until s.words.size).firstOrNull { s.words[it].raw in ON && (it + 1 until s.words.size).any { i -> s.lexeme(i).any(CHARGE) } } ?: s.words.size

    /** A town of a few words, not "do pracy" nor something to do. */
    private fun place(s: NamedWords, name: IntRange): Boolean = name.count() <= MAX_PLACE && name.any { !s.known(it) } &&
        name.none { i -> s.lexeme(i).any("act.") || s.lexeme(i).any(SAVED) }
}
