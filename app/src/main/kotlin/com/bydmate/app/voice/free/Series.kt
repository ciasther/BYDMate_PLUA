package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** Several commands in one sentence. Pure. */
internal class Series(lexicon: Lexicon, private val reader: WordReader, private val and: String, private val judged: (List<String>) -> Understanding) {
    private val grievance = Grievance(lexicon, reader)
    private val frills = Frills(lexicon, reader)
    private val parts = Parts(lexicon, reader)

    /** Each command of [told] read by itself, in the order said; null when they are not all whole commands. */
    fun of(told: List<String>, paused: Set<String>): Understanding? {
        val cut = parts.of(told, paused).takeIf { told.size <= MAX_WORDS && it.isNotEmpty() } ?: return null
        val read = cut.map { nearest(one(it.tokens), it.tokens) }
        val clear = cut.zip(read).filterNot { (part, u) -> reader.lessens(part.tokens) && Several.empty(u) }.map { it.second }
        if (clear.size < read.size) return Several.join(clear)?.let(Exit::offered) ?: Understanding.None
        val whole = judged(told)
        return if (Exit.ownName(whole) || cut.drop(1).zip(read).any { (next, u) -> !next.linked && Exit.titled(u) }) null else Several.join(read) ?: again(cut, read)
    }

    /** "zamknij moje okno i szyberdach, otwórz okno kierowcy": the window moves twice, and only "i" keeps the roof with its own verb. */
    private fun again(cut: List<Part>, read: List<Understanding>): Understanding? {
        val results = read.map { Exit.result(it) ?: return null }
        val moved = results.flatMap(Results::commands).map(CommandShape::target).toSet()
        return if (Results.clash(results) && moved.size > 1) Exit.offered(judged(cut.flatMap { it.tokens + and }.dropLast(1))) else null
    }

    /** "otwórz okno po lewej, włącz radio": of what may be meant the first, the driver's own;
     *  "lewe okno" is only offered. */
    private fun nearest(u: Understanding, said: List<String>): Understanding {
        val first = (u as? Understanding.Which)?.options?.firstOrNull()?.commands ?: return u
        val window = first.all { CommandShape.frame(it)?.objects.orEmpty().any(WINDOWS::contains) }
        val beside = said.zipWithNext().any { it in BESIDE } || said.any { it in SIDES }
        return ParseResult.Command(first).let { if (window && beside) Understanding.Run(it, Via.FREE) else Understanding.Confirm(it, Via.FREE) }
    }

    private fun one(part: List<String>): Understanding {
        val bare = frills.without(part) ?: part
        return (grievance.without(bare) ?: bare.takeIf { it !== part })?.let(judged)?.takeIf { it != Understanding.None } ?: judged(part)
    }

    private companion object {
        const val MAX_WORDS = 40
        val BESIDE = setOf("po" to "lewej", "po" to "prawej")
        val SIDES = setOf("зліва", "справа", "ліворуч", "праворуч")
    }
}

/** "ścisz nawiew", "przyciemnij ekran": never to be read as switching it on with the verb of the next command. */
private fun WordReader.lessens(tokens: List<String>): Boolean =
    tokens.any { it in DIMS } || read(words(tokens)).any { it.any("act.less") || it.any("cmp.less") || it.any("cmp.quieter") }

/** Several commands as one result. Pure. */
internal object Several {
    /** Nothing the car can do. */
    fun empty(u: Understanding): Boolean = u == Understanding.None || (u as? Understanding.Run)?.result is ParseResult.Unsupported

    /** Null when one of [read] is no command, or two of them move the same thing. */
    fun join(read: List<Understanding>): Understanding? {
        val results = read.map { (it as? Understanding.Run)?.result ?: (it as? Understanding.Confirm)?.result ?: return null }
        if (results.any(::alone) || Results.clash(results) || twice(results)) return null
        val all = Results.join(results)
        return if (read.all { it is Understanding.Run }) Understanding.Run(all, Via.FREE) else Understanding.Confirm(all, Via.FREE)
    }

    /** "o dwa stopnie mniej, zrób chłodniej" is one wish said twice. */
    private fun twice(results: List<ParseResult>): Boolean {
        val steps = results.mapNotNull { r -> (r as? ParseResult.Step)?.target ?: r::class.takeIf { r is ParseResult.RelativeTemp || r is ParseResult.Volume } }
        return steps.size != steps.toSet().size
    }

    /** What is no command to the car: it stands by itself. */
    private fun alone(r: ParseResult): Boolean = when (r) {
        ParseResult.Undo, ParseResult.Cancel, ParseResult.End, ParseResult.Help, ParseResult.Unrecognized -> true
        is ParseResult.Courtesy, is ParseResult.Unsupported, is ParseResult.Choice -> true
        else -> false
    }
}
