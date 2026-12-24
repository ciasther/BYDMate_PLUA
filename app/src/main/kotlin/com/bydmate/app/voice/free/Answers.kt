package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.NumberAnswer
import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.VoiceLangPack

/** Replies to the questions of the assistant in the words of one lexicon. Pure. */
internal class Answers private constructor(lexicon: Lexicon) {
    private val pack = lexicon.pack
    private val yes = lexicon.yes
    private val no = lexicon.no
    private val reader = WordReader(lexicon)
    private val mishearing = Mishearing(lexicon, emptySet())
    private val match = NameMatch(pack)

    /** The whole reply must be made of yes or no phrases and politeness; a polite "dobra" yields to a "nie". */
    fun yesNo(text: String): Boolean? {
        val words = reader.words(mishearing.switchedOn(pack.tokens(text)))
        val said = HashSet<Boolean>()
        var polite = false
        var i = 0
        while (i < words.size) {
            val (n, y) = longest(no, words, i) to longest(yes, words, i)
            val filler = pack.dropFillers(listOf(words[i].raw)).isEmpty()
            when {
                n > 0 && n >= y -> said.add(false)
                y == 1 && filler -> polite = true
                y > 0 -> said.add(true)
                !filler -> return null
            }
            i += maxOf(n, y, 1)
        }
        return said.singleOrNull() ?: true.takeIf { polite && said.isEmpty() }
    }

    private fun longest(forms: List<Form>, words: List<Word>, at: Int): Int =
        forms.filter { it.at(words, at) }.maxOfOrNull { it.words.size } ?: 0

    /** The options [text] settles on: one, or none when it names several or asks for something else; null: nothing about them. */
    fun choice(text: String, options: List<ChoiceOption>): List<ChoiceOption>? {
        val words = reader.words(mishearing.switchedOn(pack.tokens(text)))
        val lexemes = reader.read(words)
        if (lexemes.any { l -> "is.want" !in l && l.ids.any { it in REQUESTS } }) return emptyList()
        val no = lexemes.indexOfFirst { "is.not" in it }
        if (no >= 0) return without(words, lexemes, no, options)
        return named(words, options) ?: (byPlace(lexemes, options) ?: byOrder(lexemes, options))?.let(::listOf)
    }

    /** "nie dzienne": the other one when there are two; "nie dzienne, tylko w kabinie" names it. */
    private fun without(words: List<Word>, lexemes: List<Lexeme>, no: Int, options: List<ChoiceOption>): List<ChoiceOption> {
        val end = (no + 1 until lexemes.size).firstOrNull { "join" in lexemes[it] || "is.only" in lexemes[it] } ?: lexemes.size
        val refused = named(lexemes.subList(no + 1, end).flatMap { words.subList(it.from, it.to) }, options).orEmpty()
        val wanted = named((lexemes.take(no) + lexemes.drop(end)).flatMap { words.subList(it.from, it.to) }, options)
        return when {
            wanted != null -> wanted - refused.toSet()
            refused.size == 1 && options.size == 2 -> options - refused.toSet()
            else -> emptyList()
        }
    }

    /** The option with the longest label that [words] hold, endings aside; empty when they hold labels of several, null when none. */
    private fun named(words: List<Word>, options: List<ChoiceOption>): List<ChoiceOption>? {
        val held = options.associateWith { o -> o.labels.map { held(it, words) }.maxByOrNull { it.size }.orEmpty() }.filterValues { it.isNotEmpty() }
        val fullest = held.filter { (_, at) -> held.values.none { it.size > at.size && it.containsAll(at) } }
        return when {
            fullest.size == 1 -> fullest.toList().map { it.first }
            // The same words fit several: a place or a number may still tell.
            fullest.values.distinct().size <= 1 -> null
            else -> emptyList()
        }
    }

    /** The places in [words] where every word of [label] stands. */
    private fun held(label: String, words: List<Word>): Set<Int> {
        val own = pack.tokens(label).map { Spelling.folded(it, pack) }
        val at = own.map { o -> words.indices.filter { match.alike(o, words[it].folded) } }
        return if (own.isEmpty() || at.any { it.isEmpty() }) emptySet() else at.flatten().toSet()
    }

    private fun byPlace(lexemes: List<Lexeme>, options: List<ChoiceOption>): ChoiceOption? {
        val said = lexemes.flatMap { l -> l.ids.filter { it.startsWith("at.") } }.toSet()
        if (said.isEmpty()) return null
        return options.filter { o ->
            val command = o.commands.singleOrNull().orEmpty()
            SIDES.entries.any { (door, sides) -> command.startsWith(door) && sides.containsAll(said) }
        }.singleOrNull()
    }

    private fun byOrder(lexemes: List<Lexeme>, options: List<ChoiceOption>): ChoiceOption? {
        val one = lexemes.filterNot { it.soft || "prep" in it || "unit.to" in it }.singleOrNull() ?: return null
        val order = ORDER.indexOfFirst { it in one }
        return when {
            "ord.last" in one -> options.lastOrNull()
            order >= 0 -> options.getOrNull(order)
            else -> one.number?.let { options.getOrNull(it - 1) }
        }
    }

    fun number(text: String, slot: NumberSlot): NumberAnswer {
        val lexemes = reader.read(reader.words(pack.tokens(text)))
        val f = Frame.of(lexemes)
        val plain = lexemes.count { it.number != null } <= 1 && lexemes.all { it.soft || it.number != null || it.any(WITH_NUMBER) }
        if (!plain || f.delta || f.percent) return NumberAnswer.None
        val value = when {
            f.number != null -> if (f.half) f.number + 1 else f.number
            "amt.max" in f -> slot.range.last
            "amt.min" in f -> slot.range.first
            else -> return NumberAnswer.None
        }
        return if (value in slot.range && "unit.minus" !in f) NumberAnswer.Value(value) else NumberAnswer.OutOfRange
    }

    companion object {
        /** Words of a new request, not of a reply. */
        private val REQUESTS = setOf(
            "act.open", "act.close", "act.ajar", "act.on", "act.off", "act.lock", "act.unlock", "act.play", "act.go",
        )
        private val ORDER = listOf("ord.1", "ord.2", "ord.3")
        private val WITH_NUMBER = setOf(
            "unit.to", "unit.degree", "unit.level", "unit.by", "unit.percent", "unit.minus", "act.set", "obj.temp", "obj.fan",
            "prep", "amt.max", "amt.min", "join",
        )
        private val SIDES: Map<String, Set<String>> = mapOf(
            Doors.DRIVER to setOf("at.driver", "at.me", "at.front", "at.left"),
            Doors.PASSENGER to setOf("at.passenger", "at.front", "at.right"),
            Doors.REAR_LEFT to setOf("at.rl", "at.rear", "at.left"),
            Doors.REAR_RIGHT to setOf("at.rr", "at.rear", "at.right"),
        )

        fun of(pack: VoiceLangPack): Answers? = Lexicon.of(pack)?.let { Answers(it) }
    }
}
