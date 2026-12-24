package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** The "around" words of a lexicon, found by their first word. */
internal class NamedRoles(forms: List<Form>) {
    private val whole = forms.filter { !it.words[0].stem }.groupBy { it.words[0].folded }
    private val stems = forms.filter { it.words[0].stem }.groupBy { it.words[0].folded }

    fun at(words: List<Word>, i: Int): List<Form> {
        val first = words[i].folded
        return (whole[first].orEmpty() + (1..first.length).flatMap { stems[first.substring(0, it)].orEmpty() }).filter { it.at(words, i) }
    }
}

/** The roles of [wanted] the words play, longest phrases first; null when a word plays none and is not [plain]. */
internal fun NamedRoles.roles(words: List<Word>, wanted: Set<String>, plain: (Int) -> Boolean): Set<String>? {
    val out = HashSet<String>()
    var i = 0
    while (i < words.size) {
        val hits = at(words, i).filter { it.id in wanted }
        val longest = hits.maxOfOrNull { it.words.size } ?: 0
        if (longest == 0 && !plain(i)) return null
        hits.filter { it.words.size == longest }.mapTo(out) { it.id }
        i += maxOf(longest, 1)
    }
    return out
}

/** A sentence as a name and the words around it: which roles the words from each place on play. Pure. */
internal class NamedWords(val words: List<Word>, val lexemes: List<Lexeme>, roles: NamedRoles, private val pack: VoiceLangPack) {
    val forms = words.indices.map { roles.at(words, it) }
    private val meant = lexemes.flatMap { l -> (l.from until l.to).map { l } }

    fun lexeme(i: Int): Lexeme = meant[i]
    fun known(i: Int): Boolean = lexeme(i).known

    /** The longest phrase of [role] that starts at [i]; null when none does. */
    fun span(i: Int, role: String): IntRange? =
        forms[i].filter { it.id == role }.maxOfOrNull { it.words.size }?.let { i until i + it }

    /** A concept is among the words. */
    fun told(id: String): Boolean = lexemes.any { id in it }

    fun has(i: Int, role: String): Boolean = forms.getOrNull(i).orEmpty().any { it.id == role }

    fun trimmed(range: IntRange, vararg roles: String): IntRange? = trimmed(range, roles.asList())

    /** [range] without the words of [roles] and politeness at its ends; null when nothing is left. */
    fun trimmed(range: IntRange, roles: Collection<String>): IntRange? {
        var from = range.first
        var to = range.last
        while (from <= to) from = (lead(from, to, roles) ?: break) + 1
        while (from <= to) to = (tail(from, to, roles) ?: break) - 1
        return (from..to).takeUnless { it.isEmpty() }
    }

    private fun lead(from: Int, to: Int, roles: Collection<String>): Int? =
        roles.mapNotNull { span(from, it)?.last }.filter { it <= to }.maxOrNull() ?: from.takeIf { lexeme(it).soft }

    private fun tail(from: Int, to: Int, roles: Collection<String>): Int? =
        (from..to).firstOrNull { i -> forms[i].any { it.id in roles && i + it.words.size - 1 == to } } ?: to.takeIf { lexeme(it).soft }

    fun text(range: IntRange): String = pack.digits(range.map { words[it].raw }).joinToString(" ")

    companion object {
        /** The roles of words that describe no place. */
        val AROUND = listOf("noise", "seek", "reason", "polite", "find", "go", "way", "kind", "past")
    }
}

private const val APP = "app"

/** The first phrase of [role]. */
internal fun NamedWords.first(role: String): IntRange? = words.indices.firstNotNullOfOrNull { span(it, role) }

internal fun NamedWords.any(vararg roles: String): Boolean = roles.any { first(it) != null }

/** Where the reason starts, looked for from [from] on; the end when none is given. */
internal fun NamedWords.reason(from: Int): Int = (from until words.size).firstOrNull { has(it, "reason") } ?: words.size

/** The app named first, by the name the launcher knows it by; null when none is. */
internal fun NamedWords.app(): Pair<IntRange, String>? = words.indices.firstNotNullOfOrNull { i ->
    val form = forms[i].filter { it.id == APP || it.id.startsWith("$APP.") }.maxByOrNull { it.words.size }
    form?.let { f ->
        val at = i until i + f.words.size
        at to (if (f.id == APP) text(at) else f.id.substringAfter('.').replace('_', ' '))
    }
}

/** The stretches of [range] between the [taken] ones. */
internal fun between(range: IntRange, taken: List<IntRange>): List<IntRange> {
    val out = ArrayList<IntRange>()
    var from = -1
    for (i in range.first..range.last + 1) {
        val free = i <= range.last && taken.none { i in it }
        if (free && from < 0) from = i
        if (!free && from >= 0) {
            out.add(from until i)
            from = -1
        }
    }
    return out
}

/** [range] without the words of [roles] at its ends, politeness kept: "kochanie" may be a title. */
internal fun NamedWords.edged(range: IntRange, roles: Collection<String>): IntRange? {
    val left = range.dropWhile { i -> roles.any { has(i, it) } }.dropLastWhile { i -> roles.any { has(i, it) } }
    return if (left.isEmpty()) null else left.first()..left.last()
}
