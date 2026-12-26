package com.bydmate.app.voice.free

import com.bydmate.app.voice.EditRows
import com.bydmate.app.voice.FuzzyWords
import com.bydmate.app.voice.ParseResult

/** "uruchom automatyzację ...": all that follows is its name, even "Zamknij okna" or "Jazda i muzyka". Pure. */
internal class CalledRule(private val lexicon: Lexicon, private val rules: List<String>) {
    private val head = NameHead(lexicon)
    private val reader = head.reader

    /** The known automation the driver called; null when none was. */
    fun known(words: List<Word>): Understanding? {
        val name = name(words) ?: return null
        head.find(name, rules)?.let { return Understanding.Run(ParseResult.RunRule(it), Via.FREE) }
        return slip(name)?.let { Understanding.Confirm(ParseResult.RunRule(it), Via.NEAR) }
    }

    /** [read], or the whole name that was asked for: "Nie widzę automatyzacji ..." must repeat what was said. */
    fun orUnknown(words: List<Word>, read: Understanding): Understanding {
        if (forbids(words)) return Understanding.Run(ParseResult.Unsupported("rule_off"), Via.FREE)
        val name = name(words) ?: return read
        val result = if (read is Understanding.Run) read.result else (read as? Understanding.Confirm)?.result
        // "uruchom automatyzację wieczór i zamknij okna"
        val more = (result as? ParseResult.Sequence)?.parts.orEmpty().any { it is ParseResult.RunRule && it.name in rules }
        return if (more) read else Understanding.Run(ParseResult.RunRule(name.joinToString(" ") { it.raw }), Via.FREE)
    }

    /** "nie uruchamiaj już automatyzacji Garaż" */
    private fun forbids(words: List<Word>): Boolean =
        head.heads(words) { l -> l.soft || l.any(STARTS) || l.any(FORBIDS) || "obj.rule" in l }
            .any { n -> reader.read(words.take(n)).let { lead -> "obj.rule" in lead.last() && lead.any { it.any(FORBIDS) } } }

    /** "nie uruchamiaj automatyzacji zamknij okna": nothing of its name is a wish. */
    fun refused(words: List<Word>): Boolean =
        words.size > 1 && words[0].raw in setOf("nie", "не") && words.drop(1).let { name(it) != null }

    /** The words after "uruchom automatyzację"; null when the utterance does not start so or stops there. */
    private fun name(words: List<Word>): List<Word>? {
        val at = head.heads(words) { l -> l.soft || l.any(STARTS) || "obj.rule" in l || "at.me" in l }.firstOrNull { startsRule(reader.read(words.take(it))) }
            ?: return null
        val rest = words.drop(at)
        val first = reader.read(rest).first()
        return if ("join" in first) null else head.trimmed(if ("is.as" in first) rest.drop(first.to) else rest).ifEmpty { null }
    }

    private fun startsRule(lead: List<Lexeme>): Boolean {
        val start = lead.firstOrNull { !it.soft } ?: return false
        // "odpal scenariusz" is one entry of the lexicon.
        return start.any(STARTS) && (lead.any { "obj.rule" in it } || ("act.run" in start && start.to - start.from > 1))
    }

    /** The only automation a slip of the recognizer away; other verbs or numbers make it another one. */
    private fun slip(said: List<Word>): String? {
        val rows = EditRows()
        val own = said.joinToString("") { it.folded }
        val budget = FuzzyWords.phraseBudget(own.length)
        return rules.filter { name ->
            val words = reader.words(lexicon.pack.tokens(name))
            rows.distance(own, words.joinToString("") { it.folded }, budget) <= budget && meaning(words) == meaning(said)
        }.singleOrNull()
    }

    private fun meaning(words: List<Word>): List<String> =
        reader.read(words).flatMap { l -> l.ids.filter { it.startsWith("act.") }.sorted() + listOfNotNull(l.number?.toString()) }

    private companion object {
        val FORBIDS = setOf("act.off", "act.quit", "act.stop")
    }
}
