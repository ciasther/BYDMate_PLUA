package com.bydmate.app.voice.free

/** Cuts a sentence into the words of its clauses. Pure. */
internal object Chunks {
    /** The sentence at its joiners. */
    fun of(lexemes: List<Lexeme>): List<List<Lexeme>> {
        val out = arrayListOf(ArrayList<Lexeme>())
        for (l in lexemes) {
            if ("join" in l) out.add(arrayListOf(l)) else out.last().add(l)
        }
        val merged = ArrayList<List<Lexeme>>()
        for (chunk in out) {
            val last = merged.lastOrNull()
            if (chunk.all { it.soft || "join" in it }) continue
            if (last != null && completes(last, chunk)) merged[merged.lastIndex] = last + chunk else merged.add(chunk.filterNot { "join" in it })
        }
        return merged
    }

    /** "okno kierowcy" + "i pasażera", "na nogi" + "i na szybę": one clause, not two. */
    private fun completes(last: List<Lexeme>, next: List<Lexeme>): Boolean {
        val a = Frame.of(last)
        val b = Frame.of(next)
        if (b.hasAct || next.any { !it.known }) return false
        val places = !b.hasObject && (b.places.isNotEmpty() || b.spared.isNotEmpty()) && !a.hasDegree
        val sparedMore = last.any { "is.except" in it } && b.places.isNotEmpty() && b.only("obj.window", "obj.windows")
        val air = b.hasObject && b.only("obj.feet", "obj.face", "obj.glass") && a.any("act.aim", "obj.fan", "obj.feet", "obj.face")
        return places && a.places.isNotEmpty() || sparedMore || air
    }
}
