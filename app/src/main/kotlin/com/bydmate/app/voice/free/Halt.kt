package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** "przestań otwierać okna": no movement is started by a sentence that ends one. Pure. */
internal object Halt {
    private val ENDS = setOf("act.quit", "act.stop")
    private val MOVES = setOf("act.open", "act.close", "act.ajar", "act.air", "act.up", "act.down", "act.cover", "act.uncover", "act.lock", "act.unlock")

    /** True when [lexemes] tell to stop or not to start moving something. */
    fun ends(lexemes: List<Lexeme>): Boolean {
        val quit = lexemes.indexOfFirst { "act.quit" in it || "act.stop" in it }
        if (quit < 0) return false
        val next = lexemes.drop(quit + 1).takeWhile { "join" !in it && "is.only" !in it }.firstOrNull { it.any("act.") && it.ids.none(ENDS::contains) }
        return next?.any(MOVES) == true
    }

    /** "stop, niech tak zostanie" and nothing else. */
    fun stills(lexemes: List<Lexeme>): Boolean = lexemes.any { !it.soft } && lexemes.all { it.soft || "act.stop" in it }

    /** Only the roof and its shade can be stopped on the way, and only when [last] has moved them. */
    fun read(lexemes: List<Lexeme>, last: ParseResult?): Sense? {
        val f = Frame.of(lexemes)
        val moved = last?.let(Recall::frame)?.takeIf { it.any("obj.roof", "obj.shade") }
        return when {
            moved == null -> null
            f.any("obj.shade", "act.cover", "act.uncover") || (!f.hasObject && "obj.shade" in moved) -> run("遮阳帘停止")
            "obj.roof" in f || "obj.roof" in moved -> run("天窗停止")
            else -> null
        }
    }
}
