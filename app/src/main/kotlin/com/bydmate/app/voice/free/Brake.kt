package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** Why the words are no wish to be carried out now. */
internal enum class Held {
    /** "nie chcę włączać klimy", "mama mówi otwórz okno": nothing at all. */
    REFUSED,

    /** "jak włączyć klimę", "boję się otworzyć okno", "żona otworzy okno": a question at most. */
    DOUBTED,

    /** "za dziesięć minut wyłącz klimę": another time. */
    LATER,

    /** "obudź mnie o siódmej", "ustaw minutnik". */
    REMINDER,
}

/** What holds an utterance and the words left when what holds it is taken out. */
internal class Hold(val why: Held, val rest: List<String>)

/**
 * The one brake on whatever the readers understood: a question about the way, a refusal, regret or fear, somebody
 * else and another time. It looks only at how the sentence is built, never at what it asks for. Pure.
 */
internal class Brake(private val lexicon: Lexicon) {

    fun of(words: List<Word>, lexemes: List<Lexeme>): Hold? {
        val s = NamedWords(words, lexemes, lexicon.named, lexicon.pack)
        if (reminds(s)) return Hold(Held.REMINDER, emptyList())
        val verbs = Verbs(s, lexicon.pack)
        if (Refusal(s, verbs).holds()) return Hold(Held.REFUSED, emptyList())
        doubted(s, verbs)?.let { return Hold(Held.DOUBTED, words.drop(it).map(Word::raw)) }
        val away = OtherTime(s, verbs).words()
        return if (away.isEmpty()) null else Hold(Held.LATER, words.indices.filter { it !in away }.map { words[it].raw })
    }

    /** "przypomnij mi, ile mam zasięgu" asks; "obudź mnie" without a time only complains of sleepiness. */
    private fun reminds(s: NamedWords): Boolean = when {
        s.told("is.q") -> false
        s.any("remind") -> true
        else -> s.any("wake") && s.lexemes.any { it.number != null || "later" in it || s.has(it.from, "hour") }
    }

    /** Where the wish named after a question, a regret or a person starts; a command anywhere is a wish of its own. */
    private fun doubted(s: NamedWords, verbs: Verbs): Int? {
        if (verbs.commands.isNotEmpty()) return null
        val first = verbs.all.firstOrNull() ?: s.words.size
        val asked = (0 until first).firstOrNull { (asks(s, it) || s.has(it, "idle")) && !s.has(it, "could") }?.takeUnless { left(s, it) }
        val who = (0 until first).firstOrNull { s.names(it) || "is.third" in s.lexeme(it) }
        return when {
            asked != null -> verbs.all.firstOrNull { it >= asked && verbs.mood(it) == Mood.NAMED } ?: loose(s, asked, first)
            who != null && !s.told("chat") -> if (first < s.words.size && !parted(s, who until first)) first else told(s, who)
            else -> null
        }
    }

    /** "jak", "kiedy", and "czy bezpiecznie", "чи доречно": a judgement nobody taught the lexicon. */
    private fun asks(s: NamedWords, i: Int): Boolean =
        "is.q" in s.lexeme(i) || ("is.if" in s.lexeme(i) && i + 1 < s.words.size && !s.known(i + 1))

    /** "kiedy będzie cieplej", "boję się otwartych okien": no verb, but a change or a state. */
    private fun loose(s: NamedWords, from: Int, end: Int): Int? =
        (from + 1 until end).firstOrNull { i ->
            val l = s.lexeme(i)
            l.any("cmp.") && MORE.matches(s.words[i].own) || (s.has(from, "idle") && l.any(STATES))
        }

    /** "niech klima sama decyduje, ile dmuchać" */
    private fun left(s: NamedWords, end: Int): Boolean = (0 until end).any { "is.rather" in s.lexeme(it) }

    /** "mąż chciał cieplej" */
    private fun told(s: NamedWords, who: Int): Int? {
        val past = (who + 1 until s.words.size).firstOrNull { Spelling.looksPast(s.words[it].raw, lexicon.pack) } ?: return null
        return (past + 1 until s.words.size).firstOrNull { s.lexeme(it).any("cmp.") }?.takeIf { !parted(s, who until it) }
    }

    private fun parted(s: NamedWords, range: IntRange): Boolean = range.any { i -> s.lexeme(i).let { it.any(PARTS) } }

    private companion object {
        val STATES = setOf("st.open", "st.closed", "st.on", "st.off")
        val MORE = Regex(".*(ej|ше)$")
        val PARTS = setOf("join", "why", "is.that", "is.so", "is.only", "is.rather")
    }
}

/** "żona", not "za żoną": who does it, not where. */
internal fun NamedWords.names(i: Int): Boolean = forms[i].any { it.id == "person" && it.words[0].raw == words[i].raw }

/** The verbs of a sentence, by their first word. */
internal class Verbs(private val s: NamedWords, private val pack: VoiceLangPack) {
    val all: List<Int> = s.lexemes.filter(::verb).map { it.from }
    val commands: List<Int> = all.filter { mood(it) == Mood.COMMAND }

    fun mood(i: Int): Mood = Mood.of(s.words[i], pack)

    /** "zamknij okno, później włącz klimę": one after another, now. */
    fun around(i: Int): Boolean = all.any { it < i } && all.any { it > i }

    /** "podgłośnij" is a verb, "głośniej" is not. */
    private fun verb(l: Lexeme): Boolean = when {
        l.any(NO_VERB) -> false
        l.any("act.") -> true
        else -> l.any("cmp.") && !ADVERB.matches(s.words[l.from].own) && mood(l.from) != Mood.TOLD
    }

    private companion object {
        val NO_VERB = setOf("is.want", "act.quit", "is.third", "act.find")
        val ADVERB = Regex(".*(ej|o|e|е|о|іш)$")
    }
}

/** "nie chcę ściszyć", "nie musisz włączać", "nie potrzebuję otwartych okien", "powiedziałem otwórz okno". */
private class Refusal(private val s: NamedWords, private val verbs: Verbs) {

    fun holds(): Boolean = s.lexemes.any { l ->
        val quits = "act.quit" in l && s.words[l.from].raw in NO
        when {
            // "ciszej, ale nie wyłączaj": the wish stands before.
            (0 until l.from).any { it in verbs.all || s.lexeme(it).any("cmp.") } -> named(l)
            s.has(l.from, "senseless") -> verbs.commands.isEmpty()
            quits || "is.not" in l -> refused(l, quits)
            s.has(l.from, "say") -> quoted(l)
            else -> false
        }
    }

    /** "otwierać okien nie chcę" */
    private fun named(no: Lexeme): Boolean =
        verbs.commands.isEmpty() && "is.not" in no && no.to < s.words.size && (no.to until s.words.size).all { s.has(it, "want") || s.lexeme(it).soft }

    private fun refused(no: Lexeme, quits: Boolean): Boolean {
        val at = next(no) ?: return false
        val said = s.lexeme(at)
        val between = no.to until at
        val wanted = quits || between.any { s.has(it, "want") }
        val what = when {
            between.any { s.has(it, "could") } -> false
            at in verbs.all -> verbs.mood(at) != Mood.TOLD && !lasts(at) && !(quits && at in verbs.commands)
            else -> wanted && (said.any("cmp.") || (quits && said.any(STATES)))
        }
        return what && !turned(at)
    }

    /** Another wish follows: "nie otwieraj, tylko uchyl". */
    private fun turned(at: Int): Boolean =
        verbs.commands.any { it > at } || s.lexemes.any { it.from > at && it.breaks && s.lexemes.any { l -> l.from >= it.to && l.known && !l.soft } }

    /** "nie musisz grzać" ends what goes on, "nie musisz podgrzać" does not. */
    private fun lasts(at: Int): Boolean = s.lexeme(at).any(LASTING) && s.lexemes.none { it.any("mode.") } && !ONCE.matches(s.words[at].raw)

    private fun quoted(say: Lexeme): Boolean = next(say) in verbs.commands

    private fun next(l: Lexeme): Int? = (l.to until s.words.size).firstOrNull { !s.lexeme(it).soft && "is.not" !in s.lexeme(it) }

    private companion object {
        val NO = setOf("nie", "не")
        val STATES = setOf("st.open", "st.closed", "st.on", "st.off")

        val LASTING = setOf("act.heat", "act.cool", "act.play", "act.mute", "act.go", "act.show")
        val ONCE = Regex(".+(grzać|grzej|гріти|грій)|puścić|zagra.*|zagrać|заграти|пустити")
    }
}

/** The words that put a wish off: "jutro", "za pięć minut", "o ósmej", "później", "jak ruszymy". */
internal class OtherTime(private val s: NamedWords, private val verbs: Verbs) {

    fun words(): Set<Int> {
        if (verbs.all.isEmpty() || s.any("now")) return emptySet()
        val away = s.words.indices.mapNotNull { at(it) }.filterNot(::told).flatMapTo(HashSet()) { it }
        val clear = verbs.commands.isNotEmpty() || s.words.indices.all { it in away || s.known(it) }
        return if (clear) away else emptySet()
    }

    fun named(verb: Int): Boolean = s.words.indices.any { i -> at(i)?.let { !told(it) } == true || condition(i, verb) }

    /** "jak zacznie padać ...": something else has to happen first. */
    private fun condition(i: Int, verb: Int): Boolean {
        val next = (i + 1 until s.words.size).firstOrNull { !s.lexeme(it).soft } ?: return false
        return s.has(i, "when") && (s.has(next, "event") || !s.known(next)) && verb > next
    }

    /** "zgaś logo, bo wieczorem strach", "uchyl okna, wracam za kwadrans": the time belongs to the reason. */
    private fun reason(i: Int): Boolean {
        if ((i + 1 until s.words.size).any { s.words[it].raw in SO }) return true
        val told = verbs.commands.any { it < i } && verbs.commands.none { it > i }
        val back = i > 0 && s.lexeme(i - 1).let { !it.known || "act.go" in it } && s.words[i - 1].raw.let { it.endsWith("am") || I.any(it::endsWith) }
        return told && (back || (0 until i).any { "why" in s.lexeme(it) })
    }

    /** "za pół godziny będę na ładowarce": what the driver does then, not the car. */
    private fun story(i: Int): Boolean {
        val next = s.words.getOrNull(i)?: return false
        if (s.lexeme(i).any("obj.") && !next.raw.endsWith("uję")) return false
        return s.has(i, "shall") || !s.has(i, "polite") && !s.has(i, "want") && I.any { next.raw.endsWith(it) }
    }

    /** The time [time] is told of something else, not of the command. */
    fun told(time: IntRange): Boolean = reason(time.first) || story(time.last + 1)

    /** The time that starts at the word [i]; [clauses]: also "jak dojedziemy". */
    fun at(i: Int, clauses: Boolean = true): IntRange? {
        val clock = s.clock(i)?.takeIf { it.last > i + 1 || it.last == s.words.lastIndex || it.last + 1 in verbs.commands || s.lexeme(i + 1).number == null || !s.words[i + 1].raw[0].isDigit() }
        val away = away(i, clauses)
        return if (clock != null && clock.last >= (away?.last ?: i)) clock else away
    }

    private fun away(i: Int, clauses: Boolean): IntRange? = when {
        "later" in s.lexeme(i) && !s.has(s.lexeme(i).from, "iffy") -> s.lexeme(i).run { from until to }
        s.has(i, "after") -> (i..i).takeUnless { "join" in s.lexeme(i) && verbs.around(i) }
        s.has(i, "in") -> s.span(i) ?: hour(i)
        s.has(i, "since") -> hour(i)?.takeIf { it.last == s.words.lastIndex || it.last + 1 in verbs.commands }
        clauses && s.has(i, "when") -> event(i)
        else -> null
    }

    /** "o ósmej trzydzieści", "о восьмій" */
    private fun hour(i: Int): IntRange? {
        val at = i + 1
        // "7:30" may come as one word or as two.
        val said = s.words.drop(at).take(2).map { it.raw }
        val clock = CLOCK.matches(said.firstOrNull().orEmpty()) || CLOCK.matches(said.joinToString(":"))
        if (!clock && !s.has(at, "hour")) return null
        return i..((at + 1 until s.words.size).takeWhile { s.lexeme(it).number != null }.lastOrNull() ?: at)
    }

    /** "jak dojedziemy to ...", "... коли рушимо": up to the command, or to the end. */
    private fun event(i: Int): IntRange? {
        val verb = (i + 1 until s.words.size).firstOrNull { !s.lexeme(it).soft }?.takeIf { it !in verbs.all } ?: return null
        val command = verbs.commands.firstOrNull { it > verb }
        val ours = WE.any { s.words[verb].raw.endsWith(it) } && !s.has(verb, "could")
        return if (!ours || verbs.commands.isEmpty()) null else i until (command ?: s.words.size)
    }

    private companion object {
        val CLOCK = Regex("\\d{1,2}:\\d\\d")
        val SO = setOf("więc", "dlatego", "тож", "отже")
        val I = listOf("ę", "ю")
        val WE = listOf("my", "мо")
    }
}

/** "za pięć minut", "через пів години" */
private fun NamedWords.span(i: Int): IntRange? = (i + 1..minOf(i + MAX_SPAN, words.lastIndex)).firstOrNull { has(it, "minutes") }?.let { end ->
    (i..end).takeIf { (i + 1 until end).all { n -> lexeme(n).number != null || has(n, "some") } }
}

/** The hour at the word [i], also the bare one of "włącz klimę o 7"; "głośniej o 5" has none. */
private fun NamedWords.clock(i: Int): IntRange? {
    val said = words.map { it.raw }
    val once = lexemes.any { it.any(ONCE) } && lexemes.none { (it.any("cmp.") && !it.any("st.")) || it.any(BY) }
    return Clock.at(said, i)?.takeIf { once || said[i] !in TO } ?: Clock.bare(said, i)?.takeIf { once }
}

private val TO = setOf("do", "до")
private const val MAX_SPAN = 4
private val BY = setOf("act.up", "act.down", "act.next", "act.prev", "obj.temp", "obj.volume", "obj.fan")
private val ONCE = setOf("act.on", "act.off", "act.open", "act.close", "act.heat", "act.cool", "act.play", "act.lock")
