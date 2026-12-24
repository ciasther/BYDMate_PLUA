package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** [LATER]: another time; [MAYBE]: nobody can tell whether it has to wait; [NOW]: the word means nothing. */
internal enum class Waits { LATER, MAYBE, NOW }

/** A command and what was said of its time: [rest] is the command without it, [paused] its words behind a comma. */
internal class Put(val rest: List<String>, val paused: Set<String>, val waits: Waits, val ordered: Boolean)

/**
 * The time said at the edge of a command: "za kwadrans zamknij okna", "puść Kult po południu", "zamknij okna, bo wieje,
 * o ósmej". The one place that decides whose the time is; what is a time only [OtherTime] and [Condition] know. Pure.
 */
internal class PutOff(private val lexicon: Lexicon, private val reader: WordReader) {

    /** Null when no command in [tokens] has a time of its own. */
    fun of(tokens: List<String>, paused: Set<String>): Put? {
        if (tokens.size < 2) return null
        val words = reader.words(tokens)
        return Sentence(NamedWords(words, reader.read(words), lexicon.named, lexicon.pack), tokens, paused).put()
    }

    private inner class Sentence(private val s: NamedWords, private val tokens: List<String>, private val paused: Set<String>) {
        private val time = OtherTime(s, Verbs(s, lexicon.pack))
        private val orders = tokens.indices.filter { s.ordered(it, lexicon.pack) }

        fun put(): Put? = tokens.indices.firstNotNullOfOrNull { i ->
            then(i) ?: time.at(i, clauses = false)?.takeIf { leads(it) || follows(it) || alone(it) }?.let { without(it, Waits.LATER) } ?: clause(i)
        }

        private fun without(time: IntRange, waits: Waits): Put? {
            val from = s.linked(time.first)
            val rest = tokens.take(from) + tokens.drop(time.last + 1)
            val behind = tokens.getOrNull(time.last + 1)?.takeIf { tokens[from] in paused }
            return if (rest.isEmpty()) null else Put(rest, paused + setOfNotNull(behind), waits, orders.isNotEmpty())
        }

        /** The time stands right ahead of the command, or of its place and thing. */
        private fun leads(time: IntRange): Boolean {
            val verb = orders.firstOrNull { it > time.last } ?: return false
            return (time.first == 0 || (time.last + 1..verb).none { tokens[it] in paused }) && (time.last + 1 until verb).all(s::leads)
        }

        /** The time ends the command, or all that is said, and is not told of something else. */
        private fun follows(time: IntRange): Boolean {
            val from = s.linked(time.first)
            val verb = orders.lastOrNull { it < from } ?: return false
            val apart = tokens[from] in paused
            return ends(time) && (apart || (!this.time.told(time) && (verb + 1 until from).none { tokens[it] in paused || s.because(it) })) && !named(from, verb)
        }

        private fun ends(time: IntRange): Boolean = (time.last + 1).let { it == tokens.size || tokens[it] in paused || s.because(it) }

        /** "następny utwór o ósmej": no verb at all. */
        private fun alone(time: IntRange): Boolean = orders.isEmpty() && (time.first == 0 || time.last == tokens.lastIndex) && !this.time.told(time)

        /** "puść piosenkę jutro": a title. */
        private fun named(from: Int, verb: Int): Boolean = "obj.track" in s.lexeme(from - 1) && from - 1 > verb && s.lexeme(from - 1).from == from - 1 && tokens[from] !in paused

        /** "wtedy" waits only for something to come, else it is "in that case". */
        private fun then(i: Int): Put? {
            val before = orders.any { it < i }
            val ahead = orders.any { it > i }
            val rest = tokens.drop(i + 1)
            return when {
                tokens[i] !in THEN && tokens[i] !in NEXT -> null
                before && ahead -> null
                before -> if (ends(i..i)) without(i..i, Waits.MAYBE) else null
                !ahead -> null
                tokens[i] in NEXT -> if (i > 0) Put(rest, paused, Waits.LATER, true) else null
                (0 until i).any { time.at(it, clauses = false) != null || Condition.at(tokens, it) } -> Put(rest, paused, Waits.LATER, true)
                else -> without(i..i, Waits.NOW)
            }
        }

        /** "jak dojedziemy", "kiedy dziecko zaśnie": up to the command, the pause or the reason. */
        private fun clause(i: Int): Put? {
            val end = (i + 2 until tokens.size).firstOrNull { it in orders || tokens[it] in paused || s.because(it) } ?: tokens.size
            val waits = Condition.waits(tokens, i, end) ?: return null
            val names = (i + 1 until end).any { s.commands(it, lexicon.pack) || Spelling.looksPast(tokens[it], lexicon.pack) }
            val put = without(i until end, waits)?.takeIf { orders.isNotEmpty() && (waits == Waits.LATER || !names) } ?: return null
            // "zagraj jak zapomnieć": nothing but a verb is left, so it is a title.
            return put.takeIf { it.rest.size > 1 && !(orders.any { v -> v < i } && named(s.linked(i), orders.first())) }
        }
    }

    private companion object {
        val THEN = setOf("wtedy", "тоді")
        val NEXT = setOf("potem", "потім")
    }
}

/** Where "ale dopiero jutro" ahead of the word [at] begins. */
private fun NamedWords.linked(at: Int): Int = (at downTo 1).firstOrNull { words[it - 1].raw !in LINK && "later" !in lexeme(it - 1) } ?: 0

/** The word [i] only leads to the command behind it: its place, its thing, politeness. */
private fun NamedWords.leads(i: Int): Boolean =
    lexeme(i).let { it.soft || it.number != null || "later" in it || it.any("at.") || it.any("obj.") } || has(i, "polite") || words[i].raw in LINK || words[i].raw in OF

private fun NamedWords.because(i: Int): Boolean = has(i, "because") || words[i].raw in WHY

private val LINK = setOf("ale", "dopiero", "tylko", "gdzieś", "tak", "але", "аж", "лише", "тільки", "десь")
private val OF = setOf("na", "do", "to", "w", "z", "на", "до", "то", "в", "у", "з", "із")
private val WHY = setOf("bo", "żeby", "aby", "бо", "щоб", "аби")

/** An order, unlike "chcę", "nie chce" and "jedziemy". */
internal fun NamedWords.ordered(i: Int, pack: VoiceLangPack): Boolean =
    commands(i, pack) && "is.want" !in lexeme(i) && !has(i, "want") && !OURS.matches(words[i].raw) && !(i > 0 && has(i, "ask") && words[i - 1].raw in NOT)

private val NOT = setOf("nie", "не")
private val OURS = Regex(".*(my|мо|мось|мося)")
