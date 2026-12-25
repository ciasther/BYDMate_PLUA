package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** [LATER]: another time; [MAYBE]: nobody can tell whether it has to wait; [NOW]: the word means nothing. */
internal enum class Waits { LATER, MAYBE, NOW }

/** A command and what was said of its time: [rest] is the command without it, [paused] its words behind a comma. */
internal class Put(val rest: List<String>, val paused: Set<String>, val waits: Waits, val ordered: Boolean) {
    /** The command is not for now, or nobody can tell. */
    val late: Boolean get() = ordered && waits != Waits.NOW
}

/**
 * The time said at the edge of a command: "za kwadrans zamknij okna", "puść Kult po południu", "zamknij okna, bo wieje,
 * o ósmej". The one place that decides whose the time is; what is a time only [OtherTime], [Circumstance] and [Condition] know. Pure.
 */
internal class PutOff(private val lexicon: Lexicon, private val reader: WordReader) {

    /** Null when no command in [tokens] has a time of its own. */
    fun of(tokens: List<String>, paused: Set<String>): Put? {
        if (tokens.size < 2) return null
        val words = reader.words(tokens)
        return Sentence(NamedWords(words, reader.read(words), lexicon.named, lexicon.pack), tokens, paused).put()
    }

    /** Something in [tokens] is ordered. */
    fun orders(tokens: List<String>): Boolean {
        val words = reader.words(tokens)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        return tokens.indices.any { s.ordered(it, lexicon.pack) }
    }

    private inner class Sentence(private val s: NamedWords, private val tokens: List<String>, private val paused: Set<String>) {
        private val time = OtherTime(s, Verbs(s, lexicon.pack))
        private val orders = tokens.indices.filter { s.ordered(it, lexicon.pack) }
        private val member = Member(s, paused, orders, time)

        fun put(): Put? = tokens.indices.firstNotNullOfOrNull { member.waits(it)?.let { (part, waits) -> without(part, waits) } ?: then(it) ?: edge(it) ?: (if (s.idiom(it)) null else clause(it)) }

        /** The first word behind the one at [i] that belongs to it no more: an order, a pause or a reason. */
        private fun stop(i: Int): Int = (i + 1 until tokens.size).firstOrNull { it in orders || tokens[it] in paused || s.because(it) } ?: tokens.size

        /** A time or a circumstance beside the command, by itself between two pauses, or with no verb at all: "następny utwór o ósmej". */
        private fun edge(i: Int): Put? {
            val (time, waits) = beside(i) ?: return null
            val outer = time.first == 0 || time.last == tokens.lastIndex
            val alone = if (orders.isEmpty()) outer && !this.time.told(time) && !OURS.matches(tokens.getOrNull(time.last + 1).orEmpty()) else tokens[s.linked(i)] in paused && member.ends(time)
            return if (alone || leads(time) || follows(time)) without(time, waits) else null
        }

        /** The time or the circumstance that starts at the word [i]. */
        private fun beside(i: Int): Pair<IntRange, Waits>? =
            this.time.at(i, clauses = false)?.let { member.trailed(it) to Waits.LATER }
                ?: Circumstance.at(s, i, stop(i), tokens[i] in paused, orders.isNotEmpty())?.takeIf { !s.aside(i, member(i), lexicon.pack) }?.let { member.trailed(it.first) to it.second }
                ?: member.evenings(i)?.let { it to Waits.MAYBE }

        private fun without(time: IntRange, waits: Waits): Put? {
            val from = s.linked(time.first)
            val rest = tokens.take(from) + tokens.drop(time.last + 1)
            val behind = tokens.getOrNull(time.last + 1)?.takeIf { tokens[from] in paused }
            return if (rest.isEmpty()) null else Put(rest, paused + setOfNotNull(behind), waits, orders.isNotEmpty())
        }

        /** The time stands right ahead of the command, or of its place and thing. */
        private fun leads(time: IntRange): Boolean {
            val verb = orders.firstOrNull { it > time.last } ?: return false
            return (s.linked(time.first) == 0 || (time.last + 1..verb).none { tokens[it] in paused }) && (time.last + 1 until verb).all(s::leads) && !member.tells(time.last + 1, verb)
        }

        /** The time ends the command, or all that is said, and is not told of something else. */
        private fun follows(time: IntRange): Boolean {
            val from = s.linked(time.first)
            val verb = orders.lastOrNull { it < from } ?: return false
            val apart = tokens[from] in paused
            return member.ends(time) && (apart || (!this.time.told(time) && (verb + 1 until from).none { tokens[it] in paused || s.because(it) })) && !s.titled(from, verb, apart)
        }

        /** Where what is said without a pause or an order before the word [i] begins. */
        private fun member(i: Int): Int = (i downTo 1).firstOrNull { tokens[it] in paused || it - 1 in orders } ?: 0

        /** "wtedy" and "potem" wait only for something to come, else they are "in that case" and at most a question. */
        private fun then(i: Int): Put? {
            val verb = orders.lastOrNull { it < i }
            val next = tokens[i] in NEXT
            return when {
                !next && tokens[i] !in THEN -> null
                verb != null -> if (orders.any { it > i } || !member.ends(i..i) || s.titled(s.linked(i), verb, tokens[s.linked(i)] in paused)) null else without(i..i, Waits.MAYBE)
                orders.isEmpty() || (next && i == 0) -> null
                (0 until i).any { time.at(it, clauses = false) != null || Condition.at(tokens, it) } -> Put(tokens.drop(i + 1), paused, Waits.LATER, true)
                else -> without(i..i, if (next) Waits.MAYBE else Waits.NOW)
            }
        }

        /** "jak dojedziemy", "kiedy dziecko zaśnie": up to the command, the pause or the reason. */
        private fun clause(i: Int): Put? {
            // "gdy tylko zgaśnie światło": the first verb is its own.
            val end = stop(i + if (tokens.getOrNull(i + 1) in ONLY) 2 else 1)
            // "jak deszcz, zamknij okna" waits for it, "kierownica jak lód" compares.
            val first = !member.likens(i)
            if (Condition.compares(tokens, i, end)) return without(if (first) i until end else i..i + 1, if (first) Waits.MAYBE else s.likened(i))?.takeIf { it.ordered && it.rest.size > 1 && (0 until i).none { n -> s.lexeme(n).any(TITLES) } }
            val waits = Condition.waits(tokens, i, end)?.takeIf { orders.isNotEmpty() && !s.just(member(i), i) } ?: return null
            // "jak włączyć klimę" asks, "kiedy byłem małym chłopcem" tells.
            val put = without(i until end, waits)?.takeIf { waits != Waits.MAYBE || !s.talks(i, end, lexicon.pack) } ?: return null
            // "zagraj jak zapomnieć": nothing but a verb is left, so it is a title.
            return put.takeIf { it.rest.size > 1 && !(orders.any { v -> v < i } && s.titled(s.linked(i), orders.first(), tokens[s.linked(i)] in paused)) }
        }
    }

    private companion object {
        val ONLY = setOf("tylko", "лише", "тільки")
        val THEN = setOf("wtedy", "тоді")
        val NEXT = setOf("potem", "потім")
    }
}

/** Where "ale dopiero jutro" ahead of the word [at] begins. */
private fun NamedWords.linked(at: Int): Int = (at downTo 1).firstOrNull { words[it - 1].raw !in LINK && "later" !in lexeme(it - 1) } ?: 0

/** "puść piosenkę jutro": a title, unlike "następny utwór jutro". */
private fun NamedWords.titled(from: Int, verb: Int, apart: Boolean): Boolean =
    !lexeme(verb).any(SWAPS) && "obj.track" in lexeme(from - 1) && from - 1 > verb && lexeme(from - 1).from == from - 1 && !apart

private val SWAPS = setOf("act.next", "act.prev")

/** The word [i] only leads to the command behind it: its place, its thing, politeness. */
private fun NamedWords.leads(i: Int): Boolean =
    lexeme(i).let { it.soft || it.number != null || "later" in it || it.any("at.") || it.any("obj.") } || has(i, "polite") || words[i].raw in LINK || words[i].raw in OF

/** "wieje jak szalone": one phrase of the lexicon. */
private fun NamedWords.idiom(i: Int): Boolean = lexeme(i).run { soft && to > i + 1 }

internal fun NamedWords.because(i: Int): Boolean = has(i, "because") || words[i].raw in WHY

/** "napadało w nocy", "bo ja po basenie", "ciemno jak w nocy": the word [i] goes on with something told since [from]. */
private fun NamedWords.aside(i: Int, from: Int, pack: VoiceLangPack): Boolean {
    val before = (from until i).map { words[it].raw }
    return before.lastOrNull() in AS || " ${before.joinToString(" ")} ".let { " а то " in it || " a to " in it } ||
        (from until i).any { because(it) || lexeme(it).any(NAMED) || words[it].raw in WHO || (!lexeme(it).any("obj.") && Spelling.looksPast(words[it].raw, pack)) }
}

/** "скло вже як сльоза, вимкни розморозку" says what to do with what; "кермо як сковорідка, зроби щось" does not. */
private fun NamedWords.likened(i: Int): Waits {
    val reason = (0 until i).any(::because) || " а то " in " ${words.take(i).joinToString(" ") { it.raw }} "
    val named = (i + 2 until words.size).any { lexeme(it).run { any("obj.") || any("mode.") } }
    return if (reason || named) Waits.NOW else Waits.MAYBE
}

private fun NamedWords.talks(i: Int, end: Int, pack: VoiceLangPack): Boolean {
    val asks = words[i].raw !in Condition.ONCE && (i + 1 until end).any { commands(it, pack) }
    return asks || (words[i].raw !in Condition.WERE && (i + 1 until end).any { !lexeme(it).any("obj.") && Spelling.looksPast(words[it].raw, pack) })
}

/** "бо я щойно з води": a moment ago. */
private fun NamedWords.just(from: Int, i: Int): Boolean = words[i].raw == "щойно" && (from until i).any(::because)

private val TITLES = setOf("obj.track", "obj.music", "act.play", "act.save")
private val NAMED = setOf("obj.rule", "act.save")
private val AS = setOf("jak", "як", "niczym", "мов", "наче")
private val WHO = setOf("ja", "my", "jestem", "jesteśmy", "я", "ми")
internal val LINK = setOf("dziś", "dzisiaj", "сьогодні", "ale", "a", "i", "dopiero", "tylko", "gdzieś", "tak", "momencie", "але", "а", "і", "й", "та", "аж", "лише", "тільки", "десь", "момент")
private val OF = setOf("na", "do", "to", "w", "z", "на", "до", "то", "в", "у", "з", "із")
private val WHY = setOf("bo", "żeby", "aby", "бо", "щоб", "аби")

/** An order, unlike "chcę", "nie chce" and "jedziemy". */
internal fun NamedWords.ordered(i: Int, pack: VoiceLangPack): Boolean =
    commands(i, pack) && "is.want" !in lexeme(i) && !has(i, "want") && !OURS.matches(words[i].raw) && !(i > 0 && has(i, "ask") && words[i - 1].raw in NOT)

private val NOT = setOf("nie", "не")
private val OURS = Regex(".*(my|мо|мось|мося)")
