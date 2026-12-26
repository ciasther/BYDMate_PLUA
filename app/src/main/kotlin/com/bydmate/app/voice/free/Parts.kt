package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** A new wish starts at the word [i]: "zamknij", "ścisz", "daj", "chcę". */
internal fun NamedWords.commands(i: Int, pack: VoiceLangPack): Boolean {
    val l = lexeme(i)
    val mood = Mood.of(words[i], pack)
    // "постав" looks like the past.
    val told = ("act.set" in l && mood != Mood.NAMED) || "is.want" in l || (mood == Mood.COMMAND && verb(l, words[i].raw)) || words[i].raw in TOLD
    return !has(i, "grievance") && (track(i) || blows(i) || has(i, "ask") || (l.from == i && told))
}

private fun verb(l: Lexeme, raw: String): Boolean =
    !WAY.matches(raw) && if (l.any("act.")) !(l.any(SWAPS) && WHICH.matches(raw)) else l.any("cmp.") && !NO_VERB.matches(raw)

/** "następna piosenka" is a command without a verb. */
private fun NamedWords.track(i: Int): Boolean =
    words[i].raw in TURN && i + 1 < words.size && (lexeme(i + 1).any("obj.track") || lexeme(i + 1).any("obj.music")) && (i == 0 || !lexeme(i - 1).any("act.play"))

/** "nawiew na nogi" */
private fun NamedWords.blows(i: Int): Boolean =
    i == 0 && words.size > 2 && lexeme(0).any("obj.fan") && words[lexeme(0).to].raw in ONTO && lexeme(lexeme(0).to).any(AIMED)

private val ONTO = setOf("na", "в", "у", "на")
private val AIMED = setOf("obj.feet", "obj.glass", "obj.face", "obj.body")

/** Orders no concept knows. */
internal val DIMS = setOf(
    "przyciemnij", "przygaś", "ściemnij", "przyciemnijcie", "приглуши", "притемни", "затемни", "приглушіть", "притемніть",
)

/** Orders that look like the past: "направ". */
private val TOLD = DIMS + setOf("направ", "спрямуй", "скеруй", "rozjaśnij", "освітли")

private val TURN = setOf("następna", "poprzednia", "następny", "poprzedni", "наступна", "попередня", "наступний", "попередній")

/** [range] holds a command and what it is about. */
internal fun NamedWords.whole(range: IntRange, pack: VoiceLangPack): Boolean =
    range.any { commands(it, pack) } && range.any { i -> track(i) || lexeme(i).let { it.any("obj.") || (it.to - it.from > 1 && it.any("act.") && !it.any(BARE)) || it.any("mode.") || it.any(OWN) } }

/** "zrób tak", unlike "відкрий шторку", names no thing. */
private val BARE = setOf("act.set", "act.on", "act.off", "act.go")

private val OWN = setOf("cmp.warmer", "cmp.colder", "cmp.louder", "cmp.quieter", "unit.degree", "act.mute", "act.defog")

private val SWAPS = setOf("act.next", "act.prev")

/** "poprzedniej" looks like an order, "otwieraj". */
private val WHICH = Regex(".*n(i)?ej$")

/** "cieplej", "głośniej" */
private val NO_VERB = Regex(".*(ej|o|о|ше)$")

/** "вниз", "вгору", "навстіж" */
private val WAY = Regex(".*(низ|верх|гору|низу|навстіж|нарозтіж|нарозхрист)$")

/** "podgrzej fotel żony, mój wyłącz" as "..., a mój wyłącz" with the word [but]: a place on either side of the pause goes with the verb on that side. */
internal fun WordReader.opposed(tokens: List<String>, paused: Set<String>, but: String): List<String> {
    // Each side is read by itself: "fotel, jej okno" is no "fotel jej".
    val at = (1 until tokens.size).firstOrNull { tokens[it] in paused && apart(read(words(tokens.take(it))), read(words(tokens.drop(it)))) } ?: return tokens
    return tokens.take(at) + but + tokens.drop(at)
}

/** "zamknij roletę, szyberdach" as "zamknij roletę [and] szyberdach": behind the pause stands only one more thing for the same verb. */
internal fun WordReader.listed(tokens: List<String>, paused: Set<String>, and: String): List<String> {
    val at = (2 until tokens.size).lastOrNull { tokens[it] in paused && tokens[it - 1] != and && another(read(words(tokens.take(it))), tokens.drop(it), paused) } ?: return tokens
    return listed(tokens.take(at), paused, and) + and + tokens.drop(at)
}

private fun WordReader.another(ahead: List<Lexeme>, said: List<String>, paused: Set<String>): Boolean {
    val end = (1 until said.size).firstOrNull { said[it] in paused } ?: said.size
    val behind = read(words(said.take(end)))
    val things = behind.takeWhile(Lexeme::names)
    val next = behind.getOrNull(things.size)
    val told = ahead.takeLastWhile { !it.any("act.") }
    val last = told.lastOrNull()?.takeIf { it.names() && told.size < ahead.size } ?: return false
    val whole = told.any { it.any("obj.") } && (next == null || "join" in next)
    // "wyłącz podgrzewanie, fotela", "zdejmij mapę, z zegarów"
    val one = last.any(OF_WHAT) && things.any { it.any(HEATED) } || said[0] in OF
    // "zamknij okno, tylne okno" only says which.
    val same = things.any { l -> told.any { it.any(l.ids) } } && told.none { it.any("at.") }
    return whole && things.any { it.any("obj.") } && !same && !one
}

internal val OF_WHAT = setOf("obj.heat", "obj.blow", "obj.massage")
internal val HEATED = setOf("obj.seat", "obj.seats", "obj.wheel", "obj.body")
private val OF = setOf("z", "ze", "na", "w", "we", "do", "od", "po", "przy", "з", "із", "на", "в", "у", "до", "від", "після", "при")

/** [ahead] is a whole command; [behind] has another verb and says only where: "mój wyłącz", "wyłącz mój". */
private fun apart(ahead: List<Lexeme>, behind: List<Lexeme>): Boolean {
    val verb = behind.firstOrNull { !it.any("at.") }?.takeIf { it.any("act.") } ?: return false
    val rest = behind.drop(behind.indexOf(verb) + 1).takeWhile { "join" !in it && !it.any("act.") }
    val place = if (verb === behind[0]) rest.firstOrNull() else behind[0]
    val whole = ahead.any { it.any("act.") } && ahead.any { it.any("obj.") }
    // "jej fotel podgrzej i klimę wyłącz" is a row of its own.
    val bare = place?.any("obj.") == false || behind.count { it.any("act.") } == 1
    val where = place != null && place.any("at.") && bare && "at.all" !in place
    return whole && where && rest.none { it.any("obj.") } && ahead.none { it.any(verb.ids) }
}

/** A thing or a place. */
internal fun Lexeme.names(): Boolean = any("obj.") || any("at.")

/** One command of several: [linked] when "i", "a potem" or a comma stands before it. */
internal class Part(val tokens: List<String>, val linked: Boolean)

/**
 * Cuts a sentence into commands that are whole by themselves: "zamknij okna, ustaw 22 stopnie". A command without
 * a thing of its own ("i ustaw na 22", "a potem zamknij") leans on its neighbour and leaves the sentence whole. Pure.
 */
internal class Parts(private val lexicon: Lexicon, private val reader: WordReader) {

    /** Two parts or more, else none; [paused]: the words behind a comma or a full stop. */
    fun of(tokens: List<String>, paused: Set<String>): List<Part> {
        val s = named(tokens)
        val starts = tokens.indices.filter { s.commands(it, lexicon.pack) || s.quits(it) }
        // "a potem włącz" only links, "włącz potem" is for later.
        val links = { l: Lexeme -> l.from > 0 && l.to in starts && tokens[l.from] in LINKS }
        val together = s.lexemes.any { it.any(TOGETHER) && !links(it) && !s.quits(it.from) } || s.any("remind", "wake", "when", "story")
        return if (together || starts.size < 2) emptyList() else cut(tokens, s, starts, paused)
    }

    private fun cut(tokens: List<String>, s: NamedWords, starts: List<Int>, paused: Set<String>): List<Part> {
        val out = ArrayList<Part>()
        var from = 0
        var linked = false
        for (verb in starts.filter { it > 0 }) {
            val at = pause(tokens, from until verb, paused) ?: link(tokens, s, verb, starts.firstOrNull { it > verb } ?: tokens.size, paused)
            if (!s.whole(from until at, lexicon.pack)) continue
            val end = (at downTo from + 1).first { tokens[it - 1] !in LINKS }
            out.add(Part(tokens.subList(from, end), linked))
            linked = end < at || tokens[at] in paused
            from = at
        }
        out.add(Part(tokens.drop(from), linked))
        return if (out.size > 1 && s.whole(from..tokens.lastIndex, lexicon.pack)) out else emptyList()
    }

    /** "podgrzej mój fotel, klimę wyłącz", unlike "zamknij okna, dach, włącz klimę": the pause in [said] with a whole command ahead of it and only a thing or a place behind it, up to the next verb. */
    private fun pause(tokens: List<String>, said: IntRange, paused: Set<String>): Int? {
        val at = (said.first + 1..said.last + 1).filter { tokens[it] in paused && tokens[it - 1] !in LINKS }.singleOrNull()?.takeIf { it <= said.last } ?: return null
        val ahead = named(tokens.subList(said.first, at))
        return at.takeIf { ahead.whole(ahead.words.indices, lexicon.pack) && named(tokens.subList(at, said.last + 1)).lexemes.all(Lexeme::names) }
    }

    /** "zamknij okna, a żonie podgrzej fotel", "i klimę wyłącz": what stands between "i" and the [verb] is its own when it has no thing behind it, up to [end], or says whose. */
    private fun link(tokens: List<String>, s: NamedWords, verb: Int, end: Int, paused: Set<String>): Int {
        val from = (verb downTo 1).firstOrNull { !s.lexeme(it - 1).names() }?.takeIf { tokens[verb] !in paused && tokens[it - 1] in LINKS } ?: return verb
        val own = (verb + 1 until end).map(s::lexeme).filter { it.any("obj.") }
        val whose = own.any { it.any(SEATED) } && (from until verb).none { s.lexeme(it).any("obj.") }
        return if (own.isEmpty() || whose) from else verb
    }

    private fun named(tokens: List<String>): NamedWords = reader.words(tokens).let { NamedWords(it, reader.read(it), lexicon.named, lexicon.pack) }

    private companion object {
        /** What everybody has their own of. */
        val SEATED = setOf("obj.seat", "obj.seats", "obj.window", "obj.windows")

        /** Words that belong to the whole sentence, or say how its halves go together. */
        val TOGETHER = setOf(
            "is.not", "is.q", "is.if", "is.third", "is.tell", "is.cond", "is.except", "is.instead", "is.only", "is.retract", "is.back",
            "is.again", "is.pron", "is.as", "is.rather", "later", "chat", "act.quit", "act.save",
        )
        val LINKS = setOf(
            "i", "oraz", "a", "potem", "no", "jeszcze", "od", "razu", "przy", "okazji", "następnie", "później", "też", "także", "to", "teraz", "dodatkowo",
            "і", "й", "та", "а", "потім", "водночас", "плюс", "ну", "ще", "одразу", "відразу", "зразу", "заодно", "при", "нагоді", "далі", "також", "теж", "тоді", "зараз",
        )
    }
}
