package com.bydmate.app.voice.free

/** Where a name may start in an utterance, and which of the known ones it is. Pure. */
internal class NameHead(lexicon: Lexicon) {
    val reader = WordReader(lexicon)
    private val match = NameMatch(lexicon.pack)

    /** How many first words can stand before a name, every one of them accepted by [leads]. */
    fun heads(words: List<Word>, leads: (Lexeme) -> Boolean): List<Int> {
        val out = ArrayList<Int>()
        for (n in 1 until minOf(words.size, MAX_HEAD)) {
            val stranger = reader.read(words.take(n)).firstOrNull { !leads(it) }
            // More words can still make one phrase of the last few, not of those before them.
            if (stranger == null) out.add(n) else if (n - stranger.from > MAX_PHRASE) break
        }
        return out
    }

    fun find(said: List<Word>, known: List<String>): String? =
        match.find(said.map { it.raw }, known) ?: match.find(trimmed(said).map { it.raw }, known)

    fun trimmed(words: List<Word>): List<Word> {
        val kept = reader.read(words).dropWhile { it.soft }.dropLastWhile { it.soft }
        return if (kept.isEmpty()) emptyList() else words.subList(kept.first().from, kept.last().to)
    }

    private companion object {
        const val MAX_HEAD = 10
        const val MAX_PHRASE = 3
    }
}

/** What starts an automation or an app. */
internal val STARTS = setOf("act.on", "act.run", "act.set", "act.open", "act.play")
