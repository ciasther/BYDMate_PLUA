package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VehicleQuestion

/** A set phrase found in the words: [extra] meaningful words of the utterance it leaves over. */
internal class PhraseHit(
    val result: ParseResult,
    val mode: PhraseMode,
    val extra: Int,
    val approx: Boolean,
    /** How few words its rarest filled place takes: the fewer, the more the phrase is about them. */
    val narrow: Int,
)

/** Finds the set phrases of the lexicon: every place filled, in any order, and nothing important left over. */
internal class SetPhrases(phrases: List<SetPhrase>) {
    private class Entry(val phrase: SetPhrase, val required: List<Slot>, val optional: List<Slot>)

    private val indexes: Map<PhraseMode, Index> = phrases.groupBy { it.mode }.mapValues { (_, own) -> Index(own) }

    /** The phrases of one mode by the words their rarest place may take. */
    private class Index(phrases: List<SetPhrase>) {
        private val byWord = HashMap<String, MutableList<Entry>>()
        private val byStem = HashMap<String, MutableList<Entry>>()
        private val byConcept = HashMap<String, MutableList<Entry>>()
        private val longest: Int

        init {
            phrases.forEach { p ->
                val entry = Entry(p, p.slots.filter { !it.optional }, p.slots.filter { it.optional })
                // One required place is enough to look the phrase up; the longest word is the rarest.
                val anchor = entry.required.maxBy { s -> s.words.minOfOrNull { it.folded.length } ?: 0 }
                anchor.words.forEach { (if (it.stem) byStem else byWord).getOrPut(it.folded) { ArrayList() }.add(entry) }
                anchor.ids.forEach { byConcept.getOrPut(it) { ArrayList() }.add(entry) }
            }
            longest = byStem.keys.maxOfOrNull { it.length } ?: 0
        }

        fun candidates(words: List<Word>, lexemes: List<Lexeme>): Set<Entry> {
            val out = LinkedHashSet<Entry>()
            if (lexemes.isEmpty()) return out
            for (i in lexemes.first().from until lexemes.last().to) {
                val word = words[i].folded
                byWord[word]?.let(out::addAll)
                for (n in 1..minOf(word.length, longest)) byStem[word.substring(0, n)]?.let(out::addAll)
            }
            lexemes.forEach { l -> l.ids.forEach { byConcept[it]?.let(out::addAll) } }
            return out
        }
    }

    /** The phrase of [modes] that explains the most of [lexemes], of two alike the one of the earlier mode; null when none fits or two disagree. */
    fun find(words: List<Word>, lexemes: List<Lexeme>, vararg modes: PhraseMode): PhraseHit? {
        val hits = modes.flatMap { mode -> indexes[mode]?.candidates(words, lexemes).orEmpty() }.mapNotNull { hit(it, words, lexemes) }
        val best = hits.minOfOrNull { it.first } ?: return null
        val nearest = hits.filter { it.first == best }.map { it.second }.distinctBy { it.result }
        return nearest.singleOrNull() ?: settled(nearest)?.takeIf { hits.minOf { hit -> hit.first } <= TIED }
    }

    /** Two meanings as near as each other: giving up beats undoing, any answer beats silence. */
    private fun settled(tied: List<PhraseHit>): PhraseHit? =
        tied.firstOrNull { it.result == ParseResult.Cancel }
            ?: tied.minBy { it.narrow }.takeIf { tied.all { hit -> hit.result is ParseResult.Ask } }

    /** The hit and its rank (lower is better): words left over first, then the places filled. */
    private fun hit(entry: Entry, words: List<Word>, lexemes: List<Lexeme>): Pair<Int, PhraseHit>? {
        val used = HashSet<Int>()
        if (!entry.required.all { fill(it, words, lexemes, used) }) return null
        val optional = entry.optional.filter { fill(it, words, lexemes, used) }
        val filled = entry.required.size + optional.size
        val narrow = (entry.required + optional).minOf { it.words.size + it.ids.size }
        val whole = entry.phrase.mode == PhraseMode.FIRST
        val left = lexemes.filter { l -> (l.from until l.to).run { if (whole) any { it !in used } else none { it in used } } }
        val asks = entry.phrase.result is ParseResult.Ask
        if (entry.phrase.mode == PhraseMode.ABOUT) return topic(entry.phrase, left, filled, narrow)
        if (Around.refused(entry.phrase, left, lexemes) || Around.talked(lexemes, used, asks, whole)) return null
        val extra = left.count { !Around.light(it) && !(asks && it.any("at.")) }
        val approx = lexemes.any { it.approx && (it.from until it.to).any { i -> i in used } }
        return extra * EXTRA_COST - filled to PhraseHit(entry.phrase.result, entry.phrase.mode, extra, approx, narrow)
    }

    /** What a long question is about: whatever else is told, unless it asks to do something. */
    private fun topic(phrase: SetPhrase, left: List<Lexeme>, filled: Int, narrow: Int): Pair<Int, PhraseHit>? {
        if (left.any(Around::acts)) return null
        val extra = left.count { !Around.light(it) }
        return -filled to PhraseHit(phrase.result, phrase.mode, extra, approx = false, narrow)
    }

    private fun fill(slot: Slot, words: List<Word>, lexemes: List<Lexeme>, used: MutableSet<Int>): Boolean {
        val whole = lexemes.firstOrNull { l -> l.from !in used && l.ids.any { it in slot.ids } }
        if (whole != null) return used.addAll(whole.from until whole.to)
        if (lexemes.isEmpty()) return false
        // "na" of "na maksa" says nothing by itself, nor does "pół" of "dwadzieścia jeden i pół".
        val bound = lexemes.filter { it.to - it.from > 1 && (it.half || it.any("amt.")) }
        // "pięć" is no "piec".
        val counted = lexemes.filter { it.number != null }.map { it.from }
        val at = (lexemes.first().from until lexemes.last().to).firstOrNull { i ->
            i !in used && bound.none { i in it.from until it.to } && slot.words.any { it.matches(words[i], strict = i in counted) }
        } ?: return false
        return used.add(at)
    }

    private companion object {
        const val EXTRA_COST = 100

        /** The rank of three words that fit and nothing left over. */
        const val TIED = -3
    }
}

/** What the words around a set phrase make of it. */
private object Around {
    private val OF_STATE = listOf(
        VehicleQuestion.SEATS_STATE, VehicleQuestion.WHEEL_HEAT_STATE, VehicleQuestion.FAN_LEVEL, VehicleQuestion.CLIMATE_STATE,
    ).map(ParseResult::Ask)
    private val WISHES = setOf("is.wish", "is.want", "is.keep")
    private val VAGUE = setOf("obj.car", "obj.here", "obj.all")

    /** Words that turn a phrase into something else when it does not hold them itself. */
    private val SPOILERS = setOf("is.not", "is.except", "chat", "later")

    /** Words a set phrase may leave over: they add nothing to it. */
    private val LIGHT = setOf(
        "is.q", "is.if", "is.may", "is.also", "is.pron", "is.only", "amt.little", "join", "prep", "act.show", "act.set",
        "is.want", "unit.to", "obj.here", "is.rather", "is.third", "aside",
    )
    private val ELSEWHERE = setOf("chat", "later", "is.not")

    fun light(l: Lexeme): Boolean = l.soft || l.any(LIGHT)

    /** True for a word that asks to do something or takes the talk elsewhere. */
    fun acts(l: Lexeme): Boolean = (l.any("act.") && !l.any(LIGHT)) || l.any(ELSEWHERE)

    /** "jak" of "jak się masz" belongs to the talk, whatever phrase it fills, unless that is [whole] and holds all of it. */
    fun talked(lexemes: List<Lexeme>, used: Set<Int>, asks: Boolean, whole: Boolean): Boolean =
        lexemes.any { l -> "chat" in l && ((!whole && l.to - l.from > 1) || (l.from until l.to).any { it !in used }) } || (asks && compared(lexemes))

    /** "ślisko jak na lodowisku" does not ask how it is. */
    private fun compared(lexemes: List<Lexeme>): Boolean {
        val said = lexemes.filterNot { it.soft && "is.like" !in it }
        val at = said.indexOfFirst { "is.like" in it }
        return at > 0 && at < said.lastIndex && !said[at - 1].any(LIGHT)
    }

    /** The words a phrase leaves over make it something else. */
    fun refused(phrase: SetPhrase, left: List<Lexeme>, all: List<Lexeme>): Boolean = when {
        left.any { it.number != null || it.any(SPOILERS) } -> true
        phrase.mode == PhraseMode.FIRST -> left.any { "aside" in it || "is.third" in it || "is.q" in it }
        phrase.result is ParseResult.Ask -> left.any(::otherWish) || wished(all) || told(all) || (phrase.result in OF_STATE && setting(all))
        // "ile jeszcze do domu" does not ask to go there.
        phrase.result is ParseResult.Navigate -> left.any { "is.q" in it }
        else -> false
    }

    /** "chciałabym mieć otwarte okna" does not ask whether they are. */
    private fun wished(all: List<Lexeme>): Boolean = all.any { it.any(WISHES) } && all.any { it.any("st.") }

    /** "fotel po prawej na grzanie", "обігрів на трійку" set, they do not ask. */
    private fun setting(all: List<Lexeme>): Boolean =
        all.any { "unit.to" in it || it.number != null || it.any("ord.") } && all.none { "is.q" in it || "is.if" in it || it.any("st.") }

    /** "треба багажник відкрити": the verb, not the state it leads to. */
    private fun told(all: List<Lexeme>): Boolean = all.any { it.any("act.") && it.any("st.") } && all.none { "is.q" in it || "is.if" in it }

    /** "jaki poziom głośności" is not about the battery. */
    private fun otherWish(l: Lexeme) = "act.set" in l || "is.rather" in l || l.ids.any { it.startsWith("obj.") && it !in VAGUE }
}
