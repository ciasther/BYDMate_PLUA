package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** What is said beside a command about its things, put where [Kept] and [Regrouped] look for it. Pure. */
internal class Beside(private val lexicon: Lexicon, private val reader: WordReader, private val judged: (List<String>) -> Understanding) {
    private val pack = lexicon.pack

    fun of(tokens: List<String>, paused: Set<String>): Led = unneeded(near(tokens, paused))

    /** "zamknij okna, proszę, oprócz mojego" as "zamknij okna oprócz mojego, proszę": what is left out stands behind the thing it is left out of. */
    private fun near(tokens: List<String>, paused: Set<String>): Led {
        val s = read(tokens)
        val at = Pauses(s, paused, pack)
        val led = Led(tokens, paused)
        val out = excepted(s, at) ?: return led
        val from = out.first
        val to = out.last + 1
        val end = thing(s, at, from, to) ?: return led
        val between = end until from
        if (between.any(at::verb)) return led
        // "zamknij okna, wszystkie, oprócz mojego"
        val which = tokens.slice((0 until end).filter { s.lexeme(it).places() })
        val cuts = if (between.isEmpty()) which else which + tokens.subList(from, to)
        return Led(placed(tokens.take(end), at) + tokens.subList(from, to) + tokens.slice(between) + tokens.drop(to), paused - cuts.toSet())
    }

    /** Where the last thing ahead of [from] ends, with its places: not "dzieci" of "okna, dzieci marzną" nor of "okna, bo dzieci marzną". */
    private fun thing(s: NamedWords, at: Pauses, from: Int, to: Int): Int? {
        val verb = (0 until from).lastOrNull(at::verb) ?: 0
        val why = (verb until from).firstOrNull(s::because)
        // "bo oprócz mnie wszyscy marzną" leaves nobody's window out.
        val told = from !in at || from - 1 == why || (to until s.words.size).any { !s.lexeme(it).soft }
        if (why != null && told) return null
        val end = why ?: from
        val last = s.lexemes.lastOrNull { it.to <= end && it.any("obj.") } ?: return null
        return generateSequence(last) { l -> s.lexemes.firstOrNull { it.from == l.to && it.places() && (it.to == end || it.to in at) } }.last().to
    }

    /** "ale nie z tyłu": from the word that leaves out up to the next pause, when no thing nor verb of its own is said. */
    private fun excepted(s: NamedWords, at: Pauses): IntRange? {
        val out = s.lexemes.firstOrNull { it.from > 0 && (s.leavesOut(it) || s.leftOut(it)) } ?: return null
        val size = s.words.size
        val to = (out.to until size).firstOrNull { !s.lexeme(it).names() || it in at } ?: size
        val own = (out.from until to).any { s.lexeme(it).any("obj.") } || (to < size && at.verb(to) && to !in at)
        val led = s.leftOut(out) && out.from !in at && !s.lexeme(out.from - 1).names()
        return ((if (led) out.from - 1 else out.from) until to).takeUnless { own }
    }

    /** "nie potrzebuję już nawigacji, włącz radio" as "wyłącz nawigację, ...": beside a command it does what it does alone. */
    private fun unneeded(led: Led): Led {
        val s = read(led.tokens)
        val at = Pauses(s, led.paused, pack)
        val off = s.lexemes.firstOrNull { l -> "act.quit" in l && (l.from until l.to).any { led.tokens[it] in NOT } && l.to < s.words.size && !s.lexeme(l.to).any(OPENS) } ?: return led
        val end = (off.to until led.tokens.size).firstOrNull { it in at || !s.lexeme(it).names() } ?: led.tokens.size
        if (!ordered(led.tokens, at, off) || judged(led.tokens.subList(off.from, end)) !is Understanding.Run) return led
        val from = if (off.from > 0 && "at.me" in s.lexeme(off.from - 1)) off.from - 1 else off.from
        val verb = if (pack == VoiceLangPack.UK) "вимкни" else "wyłącz"
        return Led(led.tokens.take(from) + verb + led.tokens.drop(off.to), if (from in at) led.paused - led.tokens[from] + verb else led.paused)
    }

    /** A command stands beside [off]; without a pause between them [off] may still belong to a title or a goal. */
    private fun ordered(tokens: List<String>, at: Pauses, off: Lexeme): Boolean {
        val end = off.from
        val named = end > 0 && end !in at && !at.joins(end - 1) && judged(tokens.take(end)).calls()
        return !named && ((0 until end).any(at::verb) || (off.to until tokens.size).any(at::verb))
    }

    /** "zamknij okna i dach" as "zamknij dach i okna": what is left out by its place is left out of the windows. */
    private fun placed(row: List<String>, at: Pauses): List<String> {
        val s = read(row)
        val and = row.indices.lastOrNull(at::joins)?.takeIf { it > 0 } ?: return row
        val last = (and + 1 until row.size).map(s::lexeme)
        val turns = s.lexeme(and - 1).any(WINDOWS + CHAIRS) && last.isNotEmpty() && last.all { it.any("obj.") && !it.any(WINDOWS + CHAIRS) }
        val from = (and downTo 1).firstOrNull { !s.lexeme(it - 1).names() }?.takeIf { turns } ?: return row
        return row.take(from) + row.drop(and + 1) + row[and] + row.subList(from, and)
    }

    private fun read(tokens: List<String>): NamedWords = reader.words(tokens).let { NamedWords(it, reader.read(it), lexicon.named, pack) }

    private companion object {
        val NOT = setOf("nie", "не")
    }
}

/** "wszystkie", "moje" */
internal fun Lexeme.places(): Boolean = "obj.all" in this || (any("at.") && !any("obj."))
