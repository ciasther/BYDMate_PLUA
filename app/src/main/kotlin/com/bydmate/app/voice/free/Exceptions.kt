package com.bydmate.app.voice.free

/** Leaves out what is not wanted: "zamiast okna otwórz dach", "wszystko oprócz dachu", "tylko nie to za mną". Pure. */
internal object Exceptions {
    private val SAME = setOf("obj.window", "obj.windows", "obj.all", "obj.here")

    /** The words without what is not wanted: "zamiast okna otwórz dach", "zostaw okna, ale zamknij dach". */
    fun wanted(said: List<Lexeme>): List<Lexeme> {
        val lexemes = spared(said)
        val at = lexemes.indexOfFirst { "is.instead" in it || "is.keep" in it }
        if (at < 0) return withoutExceptions(lexemes)
        if ("is.keep" in lexemes[at]) kept(lexemes, at)?.let { return it }
        // "dach zostaw, zamknij okno": what is left alone stands before the word.
        val start = lexemes.take(at).indexOfLast { it.breaks } + 1
        val named = lexemes.subList(start, at).let { before -> before.any { it.any("obj.") } && before.none { it.any("act.") } }
        if ("is.keep" in lexemes[at] && named) return lexemes.take(maxOf(start - 1, 0)) + lexemes.drop(at + 1)
        val to = (at + 1 until lexemes.size).firstOrNull { i -> lexemes[i].any("act.") || lexemes[i].breaks } ?: lexemes.size
        return lexemes.take(at) + lexemes.drop(to)
    }

    /** "opuść wszystkie okna, tylko nie to za mną", "bez tych z tyłu", "moje zostaje": the window named behind is left out. */
    private fun spared(said: List<Lexeme>): List<Lexeme> {
        val at = said.indices.firstOrNull { i -> i > 0 && leavesOut(said, i) } ?: return said
        val head = said.take(at)
        val end = (at + 1 until said.size).firstOrNull { i -> (said[i].breaks && !said[i - 1].breaks) || said[i].any("act.") } ?: said.size
        val out = said.subList(at, end).filter { it.any("at.") && !it.any("st.") }
        val f = Frame.of(head)
        val whole = f.any("obj.window", "obj.windows") && f.places.isEmpty() && (f.hasAct || f.any("amt.max"))
        val other = Frame.of(said.subList(at, end)).objects.any { it !in SAME }
        if (!whole || out.isEmpty() || other) return said
        val except = Lexeme(setOf("is.except"), said[at].from, said[at].to)
        return head.map { if ("obj.window" in it) Lexeme(it.ids - "obj.window" + "obj.windows", it.from, it.to) else it } + except + out.take(1) + said.drop(end)
    }

    private fun leavesOut(said: List<Lexeme>, at: Int): Boolean {
        val rest = said.drop(at + 1).dropWhile { it.soft && "is.keep" !in it }
        return when {
            "is.without" in said[at] -> true
            "is.not" in said[at] -> said[at].to - said[at].from > 1 || said[at - 1].breaks
            said[at].breaks -> rest.firstOrNull()?.contains("is.not") == true ||
                rest.takeWhile { !it.breaks && !it.any("act.") }.let { part -> part.any { "is.keep" in it } && part.any { it.any("at.") } }
            else -> false
        }
    }

    /** "zostaw dach zamknięty" is a wish to have it so; "zamknij okna z przodu, tylne mogą zostać" spares what was named last. */
    private fun kept(lexemes: List<Lexeme>, at: Int): List<Lexeme>? {
        val rest = lexemes.drop(at + 1)
        val state = rest.firstOrNull { it.any("st.") }
        if (state != null && rest.none { it.any("act.") } && lexemes.any { it.any("obj.") }) {
            val act = if ("st.closed" in state) "act.close" else if ("st.open" in state) "act.open" else return null
            return rest.map { if (it === state) Lexeme(setOf(act), it.from, it.to) else it }
        }
        val named = lexemes.take(at).dropLastWhile { it.soft }
        val spares = rest.all { it.soft } && named.size > 1 && named.last().any("at.") && Frame.of(named.dropLast(1)).run { hasAct && places.isNotEmpty() }
        return if (spares) named.dropLast(1) else null
    }

    /** "zamknij wszystko oprócz dachu" are the windows, "otwórz okna bez dachu" too. */
    private fun withoutExceptions(lexemes: List<Lexeme>): List<Lexeme> {
        val at = lexemes.indices.firstOrNull { i -> i > 0 && excludes(lexemes[i]) && Frame.of(lexemes.take(i)).let { it.hasAct && it.hasObject } } ?: return lexemes
        val rest = lexemes.drop(at + 1)
        val out = Frame.of(rest.takeWhile { !it.breaks && !it.any("act.") })
        // "oprócz mojego" is a place among the windows.
        if (!out.hasObject || out.places.isNotEmpty() || out.number != null) return lexemes
        val other = other(out)
        val kept = lexemes.take(at).map { if (other != null && "obj.all" in it) Lexeme(setOf(other), it.from, it.to) else it }
        return kept + rest.dropWhile { !it.breaks && !it.any("act.") }
    }

    private fun other(out: Frame): String? =
        if ("obj.roof" in out) "obj.windows" else if (out.any("obj.window", "obj.windows")) "obj.roof" else null

    private fun excludes(l: Lexeme): Boolean = "is.except" in l || "is.without" in l
}
