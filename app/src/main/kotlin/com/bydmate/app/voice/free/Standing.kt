package com.bydmate.app.voice.free

/** "zawsze podgrzewaj mi fotel", "co rano ...": a rule for good, which only the automations can keep. Pure. */
internal object Standing {
    private const val WHEN = "jak|kiedy|gdy|jeśli|як|коли|якщо"
    private const val DAY = "rano|ranek|wieczór|dzień|noc"
    private const val WORDS = "zawsze|za każdym razem|codziennie|co (?:$DAY)|od teraz zawsze|od teraz(?= (?:$WHEN) )|odtąd|завжди|щоразу|кожного разу|щодня|щоранку|щовечора|відтепер завжди|відтепер(?= (?:$WHEN) )|відтоді"
    private val SAID = Regex("(?:^| )(?:$WORDS)(?= |$)")

    /** "jak zawsze" compares, "piosenkę Zawsze" names. */
    private val LIKE = Regex("jak|як|na|nie|не|piosenk.*|utw.*|kawałek|пісн.*|трек.*")
    private val IF = WHEN.split('|').toSet()

    /** The wish without the word that makes it a rule; null when there is none. */
    fun without(tokens: List<String>, paused: Set<String>, orders: (Int) -> Boolean): List<String>? {
        val said = tokens.joinToString(" ")
        val time = SAID.find(said) ?: return null
        val from = said.take(time.range.first).split(' ').count { it.isNotEmpty() }
        val next = from + time.value.trim().split(' ').size
        val verb = tokens.indices.firstOrNull(orders) ?: return null
        val given = tokens.getOrNull(next) in IF
        // "fotel jest zawsze zimny, podgrzej fotel" tells; "puść na zawsze" names.
        val near = if (verb >= next) given || (next..verb).none { tokens[it] in paused } else given || next == tokens.size
        if (LIKE.matches(tokens.getOrNull(from - 1).orEmpty()) || !near) return null
        val wish = tokens.take(from).drop(if (verb < from) verb else from) + tokens.drop(maxOf(next, verb))
        val until = wish.indices.firstOrNull { it > 0 && wish[it] in IF } ?: wish.size
        return wish.take(until).takeIf { it.isNotEmpty() }
    }
}
