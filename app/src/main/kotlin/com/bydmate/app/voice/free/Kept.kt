package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** What is left of a sentence without the things to be let alone; not [sure] when a ban stood beside the command. */
internal class Left(val tokens: List<String>, val paused: Set<String>, val sure: Boolean)

/**
 * "zamknij okna, dach i roletę zostaw", "zostaw radio, wyłącz klimę": what is to stay as it is goes, with all its things, and the
 * other command is left alone; "zamknij okna, dachu nie zamykaj" too. "moje zostaw" is "oprócz moje". Pure.
 */
internal class Kept(private val lexicon: Lexicon, private val reader: WordReader, private val judged: (List<String>) -> Understanding) {
    private val pack = lexicon.pack
    private val uk = pack == VoiceLangPack.UK

    /** What [tokens] come to: [ordered] without the things that are to stay, or what is asked when nothing else is said. */
    fun read(tokens: List<String>, paused: Set<String>, ordered: (List<String>, Set<String>) -> Understanding): Understanding {
        val left = without(tokens, paused)
        if (left != null) return ordered(left.tokens, left.paused).let { if (left.sure && Exit.result(it)?.let(Caution::risky) != true) it else it.offered() }
        if (named(tokens).let { it.takenBack(Pauses(it, paused, pack)) }) return Understanding.None
        val state = alone(tokens, paused)?.let(judged)
        return if (state != null) state.takeIf(Exit::answers) ?: Understanding.None else ordered(tokens, paused).let { if (doubtful(tokens, paused)) it.offered() else it }
    }

    /** Null when nothing is to stay, or no other whole command is said. */
    private fun without(tokens: List<String>, paused: Set<String>): Left? {
        val at = Pauses(named(tokens), paused, pack)
        val stay = Staying(named(tokens), at, uk)
        val part = tokens.indices.firstNotNullOfOrNull(stay::at) ?: return null
        // "zostaw dach, resztę zamknij" is all but the roof.
        val left = cut(tokens.map { if (it !in REST) it else if (uk) "все" else "wszystko" }, paused, part, at) ?: return null
        return without(left.tokens, left.paused)?.let { Left(it.tokens, it.paused, it.sure && left.sure) } ?: left
    }

    /** "zostaw okna otwarte" and nothing else: they are open, and stay so; null when another thing is said. */
    private fun alone(tokens: List<String>, paused: Set<String>): List<String>? {
        val s = named(tokens)
        val part = tokens.indices.firstNotNullOfOrNull(Staying(s, Pauses(s, paused, pack), uk)::at)?.takeIf { it.range == tokens.indices && !it.banned } ?: return null
        // "увімкненим"
        val state = tokens.filter(STATE::matches).map { it.replace(Regex("им$"), "ий") }.takeIf { it.isNotEmpty() } ?: return null
        return listOf(if (uk) "чи" else "czy") + part.things.flatMap { tokens.subList(it.from, it.to) } + state
    }

    /** "zamknij okna, nie dach" may take either back; "dach zostaw" with more words beside it is not understood. */
    private fun doubtful(tokens: List<String>, paused: Set<String>): Boolean {
        val s = named(tokens)
        val at = Pauses(s, paused, pack)
        val refused = s.lexemes.any { s.refuses(it, at) }
        val clear = s.lexemes.any { it.number != null || "is.only" in it }
        val left = !clear && s.lexemes.any { l -> "is.keep" in l && listOf(l.from - 1, l.to).any { it in tokens.indices && s.lexeme(it).let { n -> n.any("obj.") || n.any("at.") } } }
        return (refused || left) && tokens.indices.any(at::verb)
    }

    private fun cut(tokens: List<String>, paused: Set<String>, part: Staying.Part, at: Pauses): Left? {
        val ahead = ahead(tokens, part, at)
        val behind = tokens.drop(part.range.last + 1).let { if (ahead.isEmpty()) it.dropWhile(LINKS::contains) else it }
        val rest = named(ahead + behind)
        if (!rest.whole(rest.words.indices, pack) && !(part.banned && sings(rest))) return null
        val beside = named(ahead.ifEmpty { behind.takeWhile { it !in paused || it == behind[0] } }).lexemes
        val out = if (spares(beside, part.things)) listOf(if (uk) "крім" else "oprócz") + part.things.flatMap { tokens.subList(it.from, it.to) } else emptyList()
        if (out.isEmpty() && same(beside, part.things)) return null
        val end = if (ahead.isEmpty()) rest(behind, paused) else 0
        return Left(ahead + behind.take(end) + out + behind.drop(end), at.behind(part.range, paused, behind) - out.toSet(), !part.banned || apart(beside, part.things))
    }

    /** "nie, zostaw dach, zamknij okna" says nothing ahead. */
    private fun ahead(tokens: List<String>, part: Staying.Part, at: Pauses): List<String> =
        tokens.take(part.range.first).dropLastWhile(LINKS::contains).let { if (it.singleOrNull() in NO && part.range.first in at) emptyList() else it }

    /** "włącz spotify", "zagraj Dawida Podsiadło": whole without a thing of the car. */
    private fun sings(said: NamedWords): Boolean = said.words.isNotEmpty() && said.commands(0, pack) && judged(said.words.map { it.raw }).acts()

    /** "zamknij wszystko, dach zostaw", "zamknij okna, moje zostaw": one of all. */
    private fun spares(said: List<Lexeme>, things: List<Lexeme>): Boolean {
        val many = said.any { it.any(WINDOWS + CHAIRS) } && said.none { it.any("at.") && "at.all" !in it }
        return said.any { "obj.all" in it } || (many && things.any { it.any("at.") } && things.none { it.any("obj.") && !it.any(WINDOWS + CHAIRS) })
    }

    /** The command is about the very thing: "zamknij okna, nie otwieraj okien", or about one nobody can tell: "podgrzej fotele, mój zostaw". */
    private fun same(said: List<Lexeme>, things: List<Lexeme>): Boolean {
        val placed = said.any { it.any("at.") } && things.any { it.any("at.") }
        val objects = things.flatMap { l -> l.ids.filter { it.startsWith("obj.") } }
        return !placed && (objects.isEmpty() || said.any { l -> l.ids.any(objects::contains) })
    }

    private fun named(tokens: List<String>): NamedWords = reader.words(tokens).let { NamedWords(it, reader.read(it), lexicon.named, pack) }

    private companion object {
        val NO = setOf("nie", "ні")
        val REST = setOf("resztę", "reszta", "решту", "решта")
        val LINKS = setOf("a", "ale", "lecz", "tylko", "i", "oraz", "natomiast", "zaś", "byle", "oby", "аби", "а", "але", "тільки", "лише", "і", "й", "та", "проте")
    }
}

/** The pauses [paused] when [range] is gone: the words [behind] it still stand apart. */
private fun Pauses.behind(range: IntRange, paused: Set<String>, behind: List<String>): Set<String> =
    if (behind.isEmpty() || range.first !in this || joins(range.last + 1)) paused else paused + behind[0]

/** Where the first command of [said] ends. */
private fun rest(said: List<String>, paused: Set<String>): Int = (1 until said.size).firstOrNull { said[it] in paused } ?: said.size

/** What is not to be done is about other things than the command: "włącz klimę i nie otwieraj okien". */
private fun apart(said: List<Lexeme>, things: List<Lexeme>): Boolean {
    val objects = { l: List<Lexeme> -> l.flatMap(Lexeme::ids).filter { it.startsWith("obj.") }.map { id -> ALIKE.firstOrNull { id in it }?.first() ?: id }.toSet() }
    val banned = objects(things)
    val told = objects(said)
    return banned.isNotEmpty() && told.isNotEmpty() && told.none { it in banned || it == "obj.all" }
}

/** "byle nie dach", "ale nie moje": the word against stands before "nie", what is left out behind it. */
internal fun NamedWords.leftOut(l: Lexeme): Boolean {
    val against = l.from > 0 && words[l.from - 1].raw in AGAINST || words[l.from].raw in AGAINST
    return "is.not" in l && words[l.to - 1].raw in setOf("nie", "не") && against && l.to < words.size && lexeme(l.to).let { it.names() && "at.all" !in it }
}

internal val WINDOWS = setOf("obj.window", "obj.windows")
/** "nie włączaj klimy, włącz ogrzewanie": one may well do the other. */
private val ALIKE = listOf(WINDOWS, setOf("obj.ac", "obj.heat", "obj.blow", "obj.fan", "obj.temp"), setOf("obj.music", "obj.track", "obj.volume", "obj.app"))
internal val CHAIRS = setOf("obj.seat", "obj.seats")
/** "zamknij okna, nie moje" */
private fun NamedWords.elsewhere(l: Lexeme, at: Pauses): Boolean =
    "is.not" in l && l.from in at && l.to !in at && words[l.from].raw in setOf("nie", "не") && l.to < words.size &&
        (l.to until words.size).all { lexeme(it).let { n -> n.any("at.") && !n.any("obj.") && "at.all" !in n } }

private val AGAINST = setOf("tylko", "byle", "oby", "ale", "lecz", "a", "тільки", "аби", "але", "та", "лише", "а")

/** "ścisz muzykę, zostaw" takes the command back. */
private fun NamedWords.takenBack(at: Pauses): Boolean {
    val last = lexemes.lastOrNull()?.takeIf { it.from > 0 && "is.keep" in it } ?: return false
    // "nie, zostaw" takes back what was done before.
    if (lexemes.all { it == last || "is.not" in it }) return false
    return last.from in at || lexemes.none { it.any("act.") }
}

/** "..., nie dach" at the very end: "nie" and only things behind it; "nie, dach" and "ні, люк" put the wish right. */
private fun NamedWords.refuses(l: Lexeme, at: Pauses): Boolean =
    "is.not" in l && words[l.from].raw != "ні" && l.from in at &&
        (l.to until words.size).let { row -> !row.isEmpty() && l.to !in at && lexeme(l.to).any("obj.") && row.all { lexeme(it).names() } }

/** "otwarty", "uchylone", "увімкненим" */
internal val STATE = Regex(
    "(?:nie)?(?:za|po|u|w|z|roz|od)?(?:otwart|mknięt|zamknięt|chylon|łączon|wyłączon|palon|gaszon|suwan|sunięt|słonięt|puszczon)\\S{1,2}|" +
        "(?:відкрит|закрит|відчинен|прочинен|зачинен|увімкнен|ввімкнен|вимкнен|включен|виключен|опущен|піднят)\\S{1,3}",
)

/** The part of a sentence that says what is to stay as it is, or what is not to be done. Pure. */
internal class Staying(private val s: NamedWords, private val at: Pauses, private val uk: Boolean) {
    private val said = s.words.map { it.raw }

    /** The words [range] with all their [things]. */
    class Part(val range: IntRange, val things: List<Lexeme>, val banned: Boolean)

    /** The part whose verb stands at the word [i]; null when none does, or more is said in it. */
    fun at(i: Int): Part? {
        val l = s.lexeme(i)
        val one = said[i] in NOT && l.any("act.")
        val banned = one || bans(l)
        if (l.from == i && (s.leftOut(l) || s.elsewhere(l, at))) return row(l)
        if (l.from != i || !(banned || stays(l))) return null
        val verb = i until if (banned && !one) s.lexeme(l.to).to else l.to
        val from = ahead(i)
        val to = behind(verb.last + 1, from < i)
        val things = ((from until i) + (verb.last + 1 until to)).map(s::lexeme).distinct().filter(Lexeme::names)
        return Part(from until to, things, banned).takeIf { things.isNotEmpty() && ends(to) }
    }

    /** What the "nie" [l] leaves out. */
    private fun row(l: Lexeme): Part? {
        // "tylko nie moje, i dach": the roof is the command's again.
        val to = (l.to until behind(l.to, false)).firstOrNull { it in at || (at.joins(it) && s.lexeme(it - 1).places() && it + 1 < said.size && s.lexeme(it + 1).any("obj.")) } ?: behind(l.to, false)
        val things = (l.to until to).map(s::lexeme).distinct().filter(Lexeme::names)
        return Part(l.from until to, things, s.elsewhere(l, at)).takeIf { things.isNotEmpty() && ends(to) && (to == said.size || !at.verb(to)) }
    }

    private fun stays(l: Lexeme): Boolean = "is.keep" in l || said[l.from] in STAYS || (uk && s.refuses(l, at))

    private fun bans(l: Lexeme): Boolean = "is.not" in l && l.to < said.size && l.to !in at && (at.verb(l.to) || said[l.to] in WANT)

    /** Where the things ahead of the verb [v] begin: the first one behind another verb is not its own. */
    private fun ahead(v: Int): Int {
        var from = v
        while (from > 0 && s.lexeme(from - 1).let { it.names() || it.breaks }) from = s.lexeme(from - 1).from
        val let = from > 0 && said[from - 1] in LET
        val owned = from > 0 && !let && from !in at && (s.lexeme(from - 1).any("act.") || s.lexeme(from - 1).any("cmp."))
        val start = if (owned) own(from, v) else if (let) from - 1 else from
        return if ((start until v).any { s.lexeme(it).names() }) start else v
    }

    private fun own(from: Int, v: Int): Int {
        val row = from + 1 until v
        val last = s.lexeme(v - 1).let { l -> if (l.any("obj.") && l.from - 1 > from && s.lexeme(l.from - 1).any("at.")) s.lexeme(l.from - 1).from else l.from }
        return row.firstOrNull { it in at } ?: row.firstOrNull { said[it] in CONTRAST } ?: row.firstOrNull(at::joins) ?: last.takeIf { it > from } ?: v
    }

    /** Where the part ends that goes on from [from]: its own things, unless they were [named] ahead, and how they are to stay. */
    private fun behind(from: Int, named: Boolean): Int {
        // "zostaw uchylony dach"
        val start = if (named) from else (from until said.size).firstOrNull { !STATE.matches(said[it]) } ?: said.size
        var to = start
        while (to < said.size && goesOn(to, to == start, named)) to = s.lexeme(to).to
        if (to < said.size && to > start && at.joins(to - 1)) to--
        return (to until said.size).takeWhile { how(it) || s.lexeme(it).any("amt.") }.lastOrNull(::how)?.let { it + 1 } ?: to
    }

    private fun how(i: Int): Boolean = STATE.matches(said[i]) || said[i] in SO

    private fun goesOn(i: Int, first: Boolean, named: Boolean): Boolean {
        val row = (i until said.size).takeWhile { s.lexeme(it).names() || at.joins(it) }
        val verb = row.lastOrNull()?.let { it + 1 < said.size && at.verb(it + 1) && it + 1 !in at } == true
        val parted = i in at || at.joins(i)
        return !named && row.isNotEmpty() && !(first && parted) && !(parted && (verb || row.none { s.lexeme(it).names() }))
    }

    private fun ends(to: Int): Boolean = to == said.size || to in at || at.joins(to) || at.verb(to) || s.because(to)

    private companion object {
        val STAYS = setOf("zostanie", "zostaną", "zostaje", "zostają", "залишиться", "залишається", "залишаться", "залишаються", "лишиться", "лишається", "лишаться", "лишаються")
        val LET = setOf("niech", "niechaj", "хай", "нехай")
        val CONTRAST = setOf("a", "ale", "lecz", "tylko", "а", "але", "тільки", "лише")
        val NOT = setOf("nie", "не")
        val WANT = setOf("chcę", "chcemy", "хочу", "хочемо")
        val SO = setOf("tak", "już", "так", "вже")
    }
}
