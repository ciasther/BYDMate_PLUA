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

/** "вниз", "вгору" */
private val WAY = Regex(".*(низ|верх|гору|низу)$")

/** One command of several: [linked] when "i", "a potem" or a comma stands before it. */
internal class Part(val tokens: List<String>, val linked: Boolean)

/**
 * Cuts a sentence into commands that are whole by themselves: "zamknij okna, ustaw 22 stopnie". A command without
 * a thing of its own ("i ustaw na 22", "a potem zamknij") leans on its neighbour and leaves the sentence whole. Pure.
 */
internal class Parts(private val lexicon: Lexicon, private val reader: WordReader) {

    /** Two parts or more, else none; [paused]: the words behind a comma or a full stop. */
    fun of(tokens: List<String>, paused: Set<String>): List<Part> {
        val words = reader.words(tokens)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        val starts = tokens.indices.filter { s.commands(it, lexicon.pack) }
        // "a potem włącz" only links, "włącz potem" is for later.
        val links = { l: Lexeme -> l.from > 0 && l.to in starts && tokens[l.from] in LINKS }
        val together = s.lexemes.any { it.any(TOGETHER) && !links(it) } || s.any("remind", "wake", "when", "story")
        return if (together || starts.size < 2) emptyList() else cut(tokens, s, starts, paused)
    }

    private fun cut(tokens: List<String>, s: NamedWords, starts: List<Int>, paused: Set<String>): List<Part> {
        val out = ArrayList<Part>()
        var from = 0
        var linked = false
        for (at in starts.filter { it > 0 }) {
            if (!s.whole(from until at, lexicon.pack)) continue
            val end = (at downTo from + 1).first { tokens[it - 1] !in LINKS }
            out.add(Part(tokens.subList(from, end), linked))
            linked = end < at || tokens[at] in paused
            from = at
        }
        out.add(Part(tokens.drop(from), linked))
        return if (out.size > 1 && s.whole(from..tokens.lastIndex, lexicon.pack)) out else emptyList()
    }

    private companion object {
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
