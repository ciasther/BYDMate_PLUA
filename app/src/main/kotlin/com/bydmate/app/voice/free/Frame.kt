package com.bydmate.app.voice.free

/** One clause as concepts: what to do ("act."), with what ("obj."), where ([places]) and how much. */
internal data class Frame(
    val ids: Set<String>,
    /** The places named, one set of concepts each ("lewe tylne i prawe" is two). */
    val places: List<Set<String>> = emptyList(),
    /** The places left out ("oprócz mojego"). */
    val spared: List<Set<String>> = emptyList(),
    val number: Int? = null,
    /** The number was said with "i pół". */
    val half: Boolean = false,
) {
    val acts: Set<String> get() = ids.filterTo(LinkedHashSet()) { it.startsWith("act.") }
    val objects: Set<String> get() = ids.filterTo(LinkedHashSet()) { it.startsWith("obj.") || it.startsWith("mode.") }
    val hasAct: Boolean get() = ids.any { it.startsWith("act.") }
    val hasObject: Boolean get() = objects.isNotEmpty()
    val hasDegree: Boolean get() = number != null || ids.any { it.startsWith("cmp.") || it.startsWith("amt.") }

    operator fun contains(id: String): Boolean = id in ids
    fun any(vararg wanted: String): Boolean = wanted.any { it in ids }
    fun any(wanted: Set<String>): Boolean = wanted.any { it in ids }

    /** True when the clause names nothing but [allowed] objects: anything more was not meant for this reading. */
    fun only(vararg allowed: String): Boolean = objects.all { it in allowed }

    fun only(allowed: Set<String>): Boolean = objects.all { it in allowed }

    fun with(vararg more: String): Frame = copy(ids = ids + more)
    fun without(prefix: String): Frame = copy(ids = ids.filterNotTo(LinkedHashSet()) { it.startsWith(prefix) })

    /** "o dwa", "dodaj dwa" are changes; the Ukrainian "на два" is one next to a comparison ("на два гучніше"). */
    val delta: Boolean get() = "unit.by" in ids || "unit.step" in ids || ("unit.diff" in ids && !any(OPENED) && (added || ids.any { it in COMPARED }))

    /** "dodaj na dwa" */
    private val added: Boolean get() = any("act.more", "act.less") && (number ?: 0) <= MAX_CHANGE
    val percent: Boolean get() = "unit.percent" in ids

    /** Up (1) or down (-1) by the words of the clause, 0 when they do not say. */
    fun direction(up: Set<String>, down: Set<String>): Int {
        val (more, less) = ids.any { it in up } to ids.any { it in down }
        return if (more == less) 0 else if (more) 1 else -1
    }

    companion object {
        private const val MAX_CHANGE = 10
        val CLOSED = setOf("obj.window", "obj.windows", "obj.roof", "obj.shade", "obj.trunk", "obj.frunk", "obj.app")
        private val OPENED = setOf("obj.window", "obj.windows", "obj.roof")
        private val RANKS = listOf("ord.1", "ord.2", "ord.3")
        private val COMPARED = setOf("cmp.more", "cmp.less", "cmp.louder", "cmp.quieter", "cmp.stronger", "cmp.weaker")

        private val STOPS = setOf("act.heat", "act.cool", "act.off")

        /** Words that only hold the sentence together. */
        private val UNSAID = setOf("soft", "join", "prep", "is.want", "obj.here")

        /** "запри": a window is closed, a car is locked. */
        private fun settled(ids: Set<String>): Set<String> = when {
            "act.shut" !in ids -> ids
            ids.any { it in CLOSED } -> ids - "act.shut" + "act.close"
            ids.any { it.startsWith("obj.") } -> ids - "act.shut" + "act.lock"
            // Nothing named yet: what was spoken of before may still settle it.
            else -> ids + "act.lock"
        }

        /** "obok mnie": the window next to me is mine, the seat somebody else's. */
        private fun besides(place: Set<String>, ids: Set<String>): Set<String> =
            if ("at.beside" !in place) place else place - "at.beside" + (if ("obj.window" in ids || "obj.windows" in ids) "at.me" else "at.passenger")

        fun of(lexemes: List<Lexeme>): Frame {
            val ids = LinkedHashSet<String>()
            val places = PlaceCollector()
            val spared = PlaceCollector()
            var target = places
            // "daj" is "włącz" only when nothing else says what to do: "daj, zamknij okno".
            val told = lexemes.any { it.any("act.") && "is.want" !in it }
            for (l in lexemes) {
                if ("is.except" in l) target = spared
                if ("join" in l) target.next()
                target.add(l)
                val offers = told && "is.want" in l
                ids.addAll(l.ids.filterNot { it.startsWith("at.") || it in UNSAID || (offers && it.startsWith("act.")) })
            }
            val number = lexemes.lastOrNull { it.number != null }
            val rank = if (number == null) rank(ids) else 0
            settleVerbs(ids, counted = number != null || ids.any { it in RANKS })
            val said = if (rank > 0) settled(ids) - RANKS.toSet() - "unit.degree" else settled(ids)
            return Frame(said, places.groups().map { besides(it, ids) }, spared.groups(), number?.number ?: rank.takeIf { it > 0 }, number?.half == true)
        }

        /** "trzeci stopień", "другий рівень"; 0 when none was said. */
        private fun rank(ids: Set<String>): Int =
            if ("unit.level" in ids || "unit.degree" in ids) RANKS.indexOfFirst { it in ids } + 1 else 0

        /** The verb left out or said twice. */
        private fun settleVerbs(ids: MutableSet<String>, counted: Boolean) {
            // "tylne siedzenia bez ogrzewania"
            if ("is.without" in ids && ids.none { it.startsWith("act.") }) ids.add("act.quit")
            // "opuść na dwa palce"
            if ("act.ajar" in ids) ids.remove("act.down")
            // "sześć stopni wystarczy"
            if (counted && ids.none { it in STOPS }) ids.remove("act.quit")
        }
    }
}

/** Groups place words: "lewe tylne" is one place, "lewe i prawe" or "kierowcy pasażera" two. */
private class PlaceCollector {
    private val out = ArrayList<LinkedHashSet<String>>()
    private var closed = false

    /** "i" was said: the next place word starts a new place. */
    fun next() {
        closed = true
    }

    fun add(l: Lexeme) {
        val ids = l.ids.filterTo(LinkedHashSet()) { it.startsWith("at.") }
        if (ids.isEmpty()) return
        val last = out.lastOrNull()
        val completes = last != null && ids.none { id -> AXES.any { axis -> id in axis && last.any { it in axis } } }
        if (last == null || closed || !completes) out.add(LinkedHashSet(ids)) else last.addAll(ids)
        closed = false
    }

    /** A bare side after "tylne lewe" keeps its row: "tylne lewe i prawe". */
    fun groups(): List<Set<String>> {
        // "tylne okna zamknij oba": both of those already named.
        val several = out.sumOf { it.size } > 1
        val named = out.map { place -> place.filterNotTo(LinkedHashSet()) { it == "at.both" || (several && it == "at.beside") } }.filter { it.isNotEmpty() }
        return if (named.isEmpty() && out.isNotEmpty()) listOf(setOf(if (out.any { "at.beside" in it }) "at.beside" else "at.front")) else sided(named)
    }

    private fun sided(out: List<Set<String>>): List<Set<String>> {
        val row = out.flatten().filter { it in ROW }.toSet().singleOrNull() ?: return out
        val sided = out.count { g -> g.any { it in SIDE } }
        return if (sided < 2) out else out.map { g -> if (g.all { it in SIDE }) g + row else g }
    }

    private companion object {
        val ROW = setOf("at.front", "at.rear")
        val SIDE = setOf("at.left", "at.right")
        val AXES = listOf(ROW, SIDE, setOf("at.driver", "at.passenger", "at.me", "at.rl", "at.rr", "at.all", "at.beside", "at.both"))
    }
}
