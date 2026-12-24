package com.bydmate.app.voice.free

import com.bydmate.app.voice.EditRows
import com.bydmate.app.voice.FuzzyWords
import com.bydmate.app.voice.VoiceNormalizer

/**
 * Words [from] until [to] of the utterance and the concepts [ids] they name; none: an unknown word.
 * [number]: the value when they are one. [approx]: known only by a near miss.
 */
internal class Lexeme(
    val ids: Set<String>,
    val from: Int,
    val to: Int,
    val number: Int? = null,
    val half: Boolean = false,
    val approx: Boolean = false,
) {
    val known: Boolean get() = ids.isNotEmpty() || number != null
    val soft: Boolean get() = "soft" in ids
    operator fun contains(id: String): Boolean = id in ids
    fun any(prefix: String): Boolean = ids.any { it.startsWith(prefix) }
    fun any(wanted: Set<String>): Boolean = ids.any { it in wanted }
}

/** Finds the concepts of an utterance: the longest phrase of the lexicon at each word, numbers joined. Pure. */
internal class WordReader(private val lexicon: Lexicon) {
    private val pack = lexicon.pack

    fun words(tokens: List<String>): List<Word> = tokens.map(lexicon::word)

    /** [approx]: an unknown word is taken for the one concept a slip of the recognizer away from it. */
    fun read(words: List<Word>, approx: Boolean = false): List<Lexeme> {
        val out = ArrayList<Lexeme>()
        var i = 0
        while (i < words.size) {
            val next = known(words, i) ?: (if (approx) near(words[i], i) else null) ?: Lexeme(emptySet(), i, i + 1)
            out.add(next)
            i = next.to
        }
        return joinNumbers(out.mapIndexed { n, l ->
            when {
                added(words, out, n) -> Lexeme(setOf("join"), l.from, l.to)
                aboard(out, n) -> Lexeme(setOf("soft"), l.from, l.to)
                else -> l
            }
        })
    }

    /** "otwórz bagażnik w aucie", "відчини багажник машини": the car only says where the trunk is. */
    private fun aboard(read: List<Lexeme>, at: Int): Boolean {
        val car = if (read[at].leads && read.getOrNull(at + 1)?.let { "obj.car" in it } == true) at + 1 else at
        if ("obj.car" !in read[car]) return false
        val thing = read.subList(0, at).indexOfLast { !it.leads }
        return thing > 0 && read[thing].any(PARTS) && read.subList(0, thing).any { it.any("act.") }
    }

    private val Lexeme.leads: Boolean get() = soft || (ids.isNotEmpty() && ids.all { it == "prep" || it == "unit.to" })

    /** "twarz plus stopy": "and", unless an amount follows. */
    private fun added(words: List<Word>, read: List<Lexeme>, at: Int): Boolean =
        words[read[at].from].folded in PLUS && at > 0 && read.getOrNull(at + 1)?.let { it.known && it.number == null } == true

    private fun known(words: List<Word>, at: Int): Lexeme? {
        val hits = lexicon.startingWith(words[at].folded).filter { it.at(words, at) }
        val length = hits.maxOfOrNull { it.words.size } ?: 0
        val number = pack.digits(listOf(words[at].own)).singleOrNull()?.let(VoiceNormalizer::number)
        if (number != null && length <= 1) {
            return Lexeme(hits.map { it.id }.filterTo(LinkedHashSet()) { it.startsWith("ord.") }, at, at + 1, number)
        }
        val filler = fillerLength(words, at)
        if (filler > length && hits.none { it.id == "aside" }) return Lexeme(setOf("soft"), at, at + filler)
        if (length == 0) return null
        val longest = hits.filter { it.words.size == length }
        val best = longest.maxOf { it.weight }
        return lexeme(longest.filter { it.weight == best }.mapTo(LinkedHashSet()) { it.id }, at, at + length)
    }

    private fun lexeme(ids: Set<String>, from: Int, to: Int, approx: Boolean = false): Lexeme {
        val number = ids.firstOrNull { it.startsWith(NUM) && it != HALF }?.removePrefix(NUM)?.toInt()
        return Lexeme(ids.filterNotTo(LinkedHashSet()) { it.startsWith(NUM) && it != HALF }, from, to, number, approx = approx)
    }

    /** How many words from [at] the pack drops as politeness. */
    private fun fillerLength(words: List<Word>, at: Int): Int =
        (minOf(MAX_FILLER, words.size - at) downTo 1).firstOrNull { n ->
            pack.dropFillers(words.subList(at, at + n).map { it.own }).isEmpty()
        } ?: 0

    private fun near(word: Word, at: Int): Lexeme? {
        if (word.folded.length < MIN_NEAR || Spelling.looksPast(word.raw, pack)) return null
        val rows = EditRows()
        val hits = lexicon.forms.mapNotNull { form ->
            val own = form.words.singleOrNull()?.takeIf { it.folded.length >= MIN_NEAR } ?: return@mapNotNull null
            val spoken = if (own.stem) word.folded.take(own.folded.length) else word.folded
            form.id to rows.distance(spoken, own.folded, FuzzyWords.phraseBudget(word.folded.length))
        }
        val nearest = hits.minOfOrNull { it.second }?.takeIf { it <= FuzzyWords.phraseBudget(word.folded.length) } ?: return null
        val id = hits.filter { it.second == nearest }.map { it.first }.distinct().singleOrNull() ?: return null
        return lexeme(setOf(id), at, at + 1, approx = true)
    }

    /** "dwadzieścia" + "dwa" and "sto" + "pięć" are one number; "i pół" after one makes it [Lexeme.half]. */
    private fun joinNumbers(read: List<Lexeme>): List<Lexeme> {
        val out = ArrayList<Lexeme>()
        for (next in read) {
            val last = out.lastOrNull()
            val sum = last?.number?.let { a -> next.number?.let { b -> joined(a, b) } }
            when {
                last?.number == null -> out.add(next)
                HALF in next -> out[out.lastIndex] = Lexeme(last.ids, last.from, next.to, last.number, half = true)
                sum != null && !last.half -> out[out.lastIndex] = Lexeme(last.ids, last.from, next.to, sum)
                else -> out.add(next)
            }
        }
        return out
    }

    private fun joined(a: Int, b: Int): Int? = when {
        a in 20..90 && a % 10 == 0 && b in 1..9 -> a + b
        a >= 100 && a % 100 == 0 && b in 1..99 -> a + b
        else -> null
    }

    private companion object {
        /** Parts of the car no other car could be meant with. */
        val PARTS = setOf(
            "obj.trunk", "obj.frunk", "obj.window", "obj.windows", "obj.roof", "obj.shade", "obj.lamp", "obj.lights", "obj.cabin",
            "obj.ambient", "obj.fan", "obj.seat", "obj.seats", "obj.wheel", "obj.fridge", "obj.music", "obj.volume",
        )
        val PLUS = setOf("plus", "плюс")
        const val NUM = "num."
        const val HALF = "num.half"
        const val MAX_FILLER = 6
        const val MIN_NEAR = 5
    }
}
