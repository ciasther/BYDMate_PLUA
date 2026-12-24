package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** "jeszcze trochę", "mocniej", "trochę mniej": the last thing again, or a step back. Pure. */
internal object Again {
    private const val MAX_BY = 10
    private val WORDS = setOf(
        "is.again", "cmp.more", "cmp.less", "cmp.stronger", "cmp.weaker", "amt.little", "is.also", "prep",
        "unit.by", "unit.to", "unit.diff", "unit.degree", "unit.level",
    )

    fun read(lexemes: List<Lexeme>, last: ParseResult): ParseResult? {
        val more = lexemes.any { "is.again" in it }
        val said = lexemes.filterNot { it.soft || "join" in it || (more && "is.want" in it) }
        if (said.isEmpty() || said.any { it.number == null && !it.any(WORDS) }) return null
        val f = Frame.of(said)
        val way = f.direction(setOf("cmp.stronger", "cmp.more"), setOf("cmp.weaker", "cmp.less"))
        if (!sized(f, more) || (way == 0 && !more)) return null
        return Recall.again(last, if (way == 0) 1 else way, f.number?.takeIf { it in 1..MAX_BY } ?: 1)
    }

    /** "jeszcze jeden", "jeszcze dwa stopnie" is that much more, "jeszcze pięć" something else. */
    private fun sized(f: Frame, more: Boolean): Boolean =
        f.number == null || f.delta || (more && (f.number == 1 || "unit.degree" in f))
}
