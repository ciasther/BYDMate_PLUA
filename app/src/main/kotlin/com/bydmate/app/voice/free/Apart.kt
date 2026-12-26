package com.bydmate.app.voice.free

import com.bydmate.app.voice.NEVER_SUGGESTED_COMMANDS

/** What the readers of whole sentences would swallow: a command behind a name, a thing behind the map. Pure. */
internal class Apart(private val lexicon: Lexicon, private val reader: WordReader, private val and: String, private val judged: (List<String>) -> Understanding) {
    private val pack = lexicon.pack

    /** "prowadź do Krakowa, okna i dach zamknij", "zagraj Dawida Podsiadło, włącz klimę": the name ends with the pause when a command
     *  with a thing of its own follows; [read] makes sense of either side. */
    fun behind(told: List<String>, paused: Set<String>, read: (List<String>, Set<String>) -> Understanding): Understanding? {
        val s = words(told)
        // "jedź do domu, nie, włącz radio" takes the first back.
        if (s.lexemes.any { it.any(REFUSED) }) return null
        val at = Pauses(s, paused, pack)
        val cut = (1 until told.size).firstOrNull { it in at && (goes(s, at, it) || (orders(s, at, it) && named(s, at, it))) } ?: return null
        val sides = listOf(told.take(cut), (cut until told.size).dropWhile(at::joins).map(told::get)).map { side -> read(side, paused - side[0]) }
        // Where to go is said; what unlocks or opens the trunk beside it is asked about.
        return Several.join(sides)?.let { if (Exit.result(it)?.let { r -> Caution.risky(r, OPENED) } == true) Exit.asked(it) else it }
    }

    /** A name ends at the pause at [end]: it began at the last pause or "i", or before, and with an order, unlike "jedziemy na wakacje". */
    private fun named(s: NamedWords, at: Pauses, end: Int): Boolean =
        (end - 1 downTo 0).filter { it == 0 || it in at || at.joins(it - 1) }.any { from -> s.commands(from, pack) && Mood.of(s.words[from], pack) == Mood.COMMAND && (!TOLD.matches(s.words[from].raw) || s.has(from, "save")) && judged((from until end).map { s.words[it].raw }).calls() }

    /** Behind a whole command somebody says where to, "zamknij okna, jedź do Krakowa", or wishes more: "otwórz okna, niech tylne się zamkną". */
    private fun goes(s: NamedWords, at: Pauses, from: Int): Boolean {
        val part = from until ((from + 1 until s.words.size).firstOrNull { it in at } ?: s.words.size)
        // "jedziemy na wakacje" only tells.
        val where = !TOLD.matches(s.words[from].raw) && GOES.any { s.has(from, it) }
        val lets = s.words[from].raw in LET && part.any { s.lexeme(it).names() }
        return (where || lets) && s.whole(0 until from, pack) && judged(part.map { s.words[it].raw }).let { if (where) Exit.goal(it) else it.acts() }
    }

    /** From [from] up to the next pause but one stand things and a verb for them, in any order. */
    private fun orders(s: NamedWords, at: Pauses, from: Int): Boolean {
        val verb = (from until s.words.size).firstOrNull { !s.lexeme(it).names() && !at.joins(it) && !s.lexeme(it).soft }?.takeIf(at::verb) ?: return false
        val next = s.lexeme(verb).to
        val behind = (next until s.words.size).takeWhile { it !in at && !at.verb(it) }
        return ((from until verb) + behind).any { s.lexeme(it).any("obj.") }
    }

    /** "włącz muzykę, słońce świeci mi w oczy": what follows the pause is no title when the command is whole without it. */
    fun untitled(told: List<String>, paused: Set<String>): Understanding? {
        val wish = told.take(told.indices.firstOrNull { it > 1 && told[it] in paused } ?: return null)
        val s = words(told)
        val more = told.indices.any { it >= wish.size && s.commands(it, pack) }
        return if (more || !words(wish).let { it.whole(it.words.indices, pack) }) null else judged(wish).takeIf { it is Understanding.Run && !Exit.titled(it) }
    }

    /** What [tokens] come to, the map or the headlights and each other thing of the same verb read by itself: "włącz mapę i radio". */
    fun of(tokens: List<String>): Understanding = shared(tokens) ?: judged(tokens)

    private fun shared(tokens: List<String>): Understanding? {
        val s = words(tokens)
        val at = Pauses(s, emptySet(), pack)
        val verb = tokens.indices.filter(at::verb).singleOrNull()?.takeIf { s.lexeme(it).any(SWITCHES + SHOWS) && s.lexemes.none { l -> l.any(TOGETHER) } } ?: return null
        val from = s.lexeme(verb).to
        val cuts = (from until tokens.size).filter(at::joins)
        val things = (listOf(from - 1) + cuts + tokens.size).zipWithNext { a, b -> tokens.subList(a + 1, b) }
        val alone = things.indexOfFirst { part -> words(part).lexemes.any { it.any(ALONE) } }
        val others = things.filterIndexed { i, _ -> i != alone }
        if (alone < 0 || others.isEmpty() || !others.all(::thing)) return null
        val head = tokens.take(from)
        val ahead = things.take(alone)
        val rest = things.drop(alone + 1)
        val read = listOf(ahead, listOf(things[alone]), rest).filter { it.isNotEmpty() }.map { row -> judged(head + row.reduce { a, b -> a + and + b }) }
        return if (read.any { it.acts() } && read.all { it is Understanding.Run }) both(read) else null
    }

    private fun thing(part: List<String>): Boolean = part.isNotEmpty() && words(part).lexemes.let { l -> l.all(Lexeme::names) && l.any { it.any("obj.") } }

    /** Headlights are answered, not switched, so [Several] leaves them out. */
    private fun both(read: List<Understanding>): Understanding? {
        val results = read.mapNotNull(Exit::result)
        if (Results.clash(results)) return null
        return Understanding.Run(Results.join(results), Via.FREE)
    }

    private fun words(tokens: List<String>): NamedWords = reader.words(tokens).let { NamedWords(it, reader.read(it), lexicon.named, pack) }

    private companion object {
        /** "jedziemy", "znajdziesz" */
        val TOLD = Regex(".*([eiy]my|[eiy]sz|[еи]мо|[еиї]ш)$")
        val REFUSED = setOf("is.not", "is.retract")
        val LET = setOf("niech", "niechaj", "хай", "нехай")
        val OPENED = NEVER_SUGGESTED_COMMANDS.filterNot { it.endsWith("模式") }.toSet()
        val GOES = listOf("go", "seek", "bound")
        val SHOWS = setOf("act.show", "act.open", "act.close", "act.run")
        val ALONE = setOf("obj.nav", "obj.lowbeam", "obj.beam", "obj.mirrors")
        val TOGETHER = setOf("is.not", "is.q", "is.if", "is.except", "is.instead", "is.only", "is.keep", "later")
    }
}
