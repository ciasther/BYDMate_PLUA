package com.bydmate.app.voice.free

/** What stands ahead of a command, and the command; [sure]: only told, whatever it says; [closed]: only told if it is no wish itself. */
internal class Told(val before: List<String>, val wish: List<String>, val sure: Boolean, val closed: Boolean, val numbered: Boolean)

/**
 * Parts what the driver only tells from the command behind it: "jest trzydzieści stopni, włącz klimę" sets no 30
 * degrees, "klima nie działa, włącz klimę" turns nothing off. What is not surely a fact is only asked about. Pure.
 */
internal class Fact(private val lexicon: Lexicon, private val reader: WordReader) {

    /** "babcia siedzi z tyłu po lewej, zamknij jej okno": [cut] in one, "jej" being the place told and not who sits there; null when none is or the command has its own. */
    fun seated(cut: Told, paused: Set<String>): List<String>? {
        val ahead = reader.read(reader.words(cut.before))
        val wish = cut.wish.filter { it !in THEIRS }
        val placed = ahead.any(Lexeme::seats)
        val where = ahead.filter { "at.passenger" !in it }.flatMap { cut.before.subList(it.from, it.to) }
        // "mamie zimno, podgrzej fotel"
        named(cut.wish).closer(named(cut.before), paused).takeIf { it.isNotEmpty() && named(cut.before).hurts() }?.let { return cut.wish + it }
        return (where + wish).takeIf { placed && wish.size < cut.wish.size && reader.read(reader.words(wish)).none { it.any("at.") } }
    }

    /** "zamknij okna, mamie zimno": the command alone and with what the reason names, when behind the pause is only told why. */
    fun behind(tokens: List<String>, paused: Set<String>): Why? {
        val pauses = tokens.indices.filter { it > 1 && tokens[it] in paused } + tokens.size
        val s = named(tokens)
        // "zamknij okna, tylko tylne, dzieciom zimno" without the second pause
        val parts = pauses.zipWithNext { at, end -> (if (s.only(at)) s.lexeme(at + 1).to else at) to end }.filter { (at, end) -> at < end }
        return parts.lastOrNull { (at, end) -> reasoned(named(tokens.take(at)), named(tokens.subList(at, end))) }
            ?.let { (at, end) ->
                val wish = tokens.take(at)
                Why(wish + tokens.drop(end), wish + named(wish).closer(named(tokens.subList(at, end)), paused) + tokens.drop(end))
            }
    }

    private fun reasoned(wish: NamedWords, said: NamedWords): Boolean {
        val more = said.words.indices.any { i -> said.ordered(i, lexicon.pack) || holds(said, i) || said.words[i].raw in NOT || said.lexeme(i).let { it.number != null || it.any("amt.") || it.any(NARROWS) } }
        // "zrób cieplej, zimno mi w nogi"
        val part = said.lexemes.any { it.any(BODY) } && wish.lexemes.none { it.any("obj.") }
        return said.hurts() && !more && !part && wish.whole(wish.words.indices, lexicon.pack)
    }

    private fun named(tokens: List<String>): NamedWords = reader.words(tokens).let { NamedWords(it, reader.read(it), lexicon.named, lexicon.pack) }

    /** Null when nothing stands ahead of a whole command. */
    fun split(tokens: List<String>, paused: Set<String>): Told? {
        val s = named(tokens)
        val verb = tokens.indices.firstOrNull { it > 0 && s.ordered(it, lexicon.pack) } ?: return null
        // "tylne okna uchyl, włącz klimę": the thing of the next command is not this verb's.
        val end = (verb + 1..tokens.lastIndex).firstOrNull { tokens[it] in paused } ?: tokens.size
        // "tryb eko włącz, okna zamknij": the mode stands ahead of its own verb.
        if (end == s.lexeme(verb).to && end < tokens.size && s.lexeme(verb - 1).any("mode.")) return null
        val whole = s.whole(verb until Rows(s, Pauses(s, paused, lexicon.pack)).command(verb, end), lexicon.pack)
        val pause = (verb downTo 1).firstOrNull { tokens[it] in paused }
        val from = pause ?: start(s, verb, whole)
        val wanted = whole || s.whole(from..tokens.lastIndex, lexicon.pack) || (verb..tokens.lastIndex).any { s.lexeme(it).number != null }
        // One word without a pause, or words that only lead to the command, tell nothing.
        val tells = if (pause == null) from > 1 else start(s, from, whole) > 0
        return if (wanted && tells && !s.ordered(0, lexicon.pack)) told(s, from, verb, pause != null) else null
    }

    private fun told(s: NamedWords, from: Int, verb: Int, paused: Boolean): Told {
        val tokens = s.words.map { it.raw }
        val before = tokens.take(from)
        // Without a pause the place may belong to either side.
        val apart = paused || (from until verb).none { s.lexeme(it).any("at.") }
        val holds = before.indices.any { holds(s, it) }
        val told = TELLS.any { it.matches(before.joinToString(" ")) } && before.none { it in FELT } && !denied(before) && apart
        val thing = s.whole(verb..tokens.lastIndex, lexicon.pack) && (verb..tokens.lastIndex).any { s.lexeme(it).any("obj.") }
        val felt = paused && thing && (before.indices.any { s.has(it, "grievance") || "sym.low" in s.lexeme(it) } || named(before).hurts())
        return Told(before, tokens.drop(from), !holds && (told || felt), paused && !holds, before.indices.any { s.lexeme(it).number != null })
    }

    /** The word [i] asks, sets a condition or quotes, unlike "jak zwykle". */
    private fun holds(s: NamedWords, i: Int): Boolean =
        s.words.getOrNull(i + 1)?.raw !in USUAL && ((s.words[i].raw in HOLDS && (i > 0 || s.words[i].raw !in THAT)) || HELD.any { s.has(i, it) } || s.lexeme(i).any(ASKS))

    /** Where the command begins when no pause tells: its place, thing and "nie" stand ahead of the verb [at]. */
    private fun start(s: NamedWords, at: Int, whole: Boolean): Int {
        var from = at
        while (from > 0) {
            val said = s.words.take(from).joinToString(" ") { it.raw }
            val l = s.lexeme(from - 1)
            val ahead = AHEAD.find(said)?.value?.trim()?.split(' ')?.size
            from = when {
                ahead != null -> from - ahead
                l.any("at.") || (!whole && l.any("obj.")) -> l.from
                else -> return from
            }
        }
        return from
    }

    /** "za mocno wieje, włącz radio": the complaint and the command; null when the command is about the air or the glass itself. */
    fun blown(tokens: List<String>): Pair<List<String>, List<String>>? {
        val said = BLOWN.find(tokens.joinToString(" ")) ?: return null
        val wish = tokens.drop(said.value.trim().count { it == ' ' } + 1)
        val words = reader.words(wish)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        val own = s.lexemes.any { l -> l.any(AIR) }
        return if (own || !s.commands(0, lexicon.pack)) null else tokens.take(tokens.size - wish.size) to wish
    }

    /** "jest 30 stopni, nie włączaj": the "nie" is the command's, unless it says what does not work. */
    private fun denied(before: List<String>): Boolean = before.indices.any { before[it] in NOT && before.getOrNull(it + 1) !in WORKS }

    private companion object {
        private const val AMOUNT = "(?:\\d+|[^ ]*(?:dzieś[^ ]*|naście|naśc[^ ]*|dzieści|dwoje|dwa|dwie|trzy|troje|cztery|pięć|sześć|siedem|osiem|dziewięć|sto|дцять|десят|сорок|двоє|двох|два|дві|три|троє|чотири|шість|сім|вісім|сто|п ?ять))"
        private const val SOME = "(?:(?:strasznie|bardzo|okropnie|trochę|mocno|lekko|cały czas|ciągle|tak|за|дуже|страшенно|сильно|трохи|постійно|так) )*"
        private const val NOW = "(?:(?:a|no|bo|już|teraz|zaraz|tu|tutaj|dziś|na dworze|na zewnątrz|а|ну|вже|уже|зараз|тут|сьогодні|надворі|на вулиці) )*"
        private const val LINK = "to|więc|no|i|a|oraz|nie|bez|zamiast|oprócz|proszę|то|отже|тож|ну|і|й|та|а|не|без|замість|крім|прошу"

        /** "na 21", "więc": what belongs to the verb behind it. */
        val AHEAD = Regex("(?:^| )(?:$LINK|(?:na|do|o|на|до|о) $AMOUNT(?: $AMOUNT)*(?: stopni\\S*| procent\\S*| градус\\S*| відсотк\\S*)?)$")
        val TELLS = listOf(
            "(?=.*(?:jest|mamy|dworze|zewnątrz|є|маємо|зараз|надворі|вулиці) )$NOW(?:jest |mamy |є |маємо )?$NOW(?:$AMOUNT )+(?:stopni|stopnie|stopień|градус\\S*)(?: .*)?",
            "$NOW(?:jest |mamy )$NOW(?:pierwsza|druga|trzecia|czwarta|piąta|szósta|siódma|ósma|dziewiąta|dziesiąta|jedenasta|dwunasta|\\S+nasta|dwudziesta)(?: \\S+)?",
            "$NOW(?:вже |зараз )(?:перша|друга|третя|четверта|п ?ята|шоста|сьома|восьма|дев ?ята|десята|\\S+надцята|двадцята)(?: \\S+)?",
            "$NOW(?:jadę|jedziemy|їду|їдемо) $AMOUNT.*",
            "$NOW(?:mam|mamy|zostało mi|zostało|została?|маю|маємо|лишилось|лишилося|залишилось|залишилося) .*",
            "$NOW(?:za|через|за) $AMOUNT .*(?:jestem|jesteśmy|będę|będziemy|буду|будемо)(?: .*)?",
            "\\S+ (?:\\S+ )?(?:nie działa|nie chodzi|nie grzeje|nie chłodzi|не працює|не гріє|не холодить)",
            "$NOW(?:jest )?(?:otwart|zamknięt|włączon|wyłączon|uchylon)\\S+ (?:jest |są )?\\S+|$NOW\\S+ (?:jest|są) (?:otwart|zamknięt|włączon|wyłączon|uchylon)\\S+",
            "$NOW(?:є )?(?:відкрит|закрит|увімкнен|ввімкнен|вимкнен|зачинен|відчинен)\\S+ \\S+|$NOW\\S+ (?:відкрит|закрит|увімкнен|ввімкнен|вимкнен|зачинен|відчинен)\\S+",
            "$NOW$SOME(?:wieje|duje|дме|дує|віє)(?: .*)?|$NOW$SOME(?:\\S+ )?(?:wieje|дме)",
            "(?:pasażer\\S*|dziecko|dzieci|żona|mąż|пасажир\\S*|дитина|діти|дружина|чоловік) (?:prosi|proszą|просить|просять)",
            "(?:słońce|światło|сонце|світло) (?:.* )?(?:razi|świeci|oślepia|przeszkadza|сліпить|світить|засліплює|заважає)(?: .*)?",
            "$NOW(?:chcę|chcemy|хочу|хочемо) (?:zapalić|spać|zasnąć|odpocząć|закурити|спати|заснути|відпочити|покурити)(?: .*)?",
        ).map(::Regex)

        /** Asked, denied to happen or left for later. */
        val HOLDS = setOf(
            "czy", "że", "jak", "kiedy", "gdy", "jeśli", "jeżeli", "gdyby", "ile", "która", "aż", "to", "ochotę", "prośbę", "dość",
            "mówi", "mówił", "mówiła", "powiedział", "powiedziała", "kazał", "kazała", "każe", "krzyczy", "pyta",
            "чи", "що", "як", "коли", "якщо", "якби", "скільки", "котра", "поки", "то", "бажання", "прохання", "досить",
            "хватить", "каже", "казав", "казала", "сказав", "сказала", "велів", "веліла", "кричить", "питає",
        )
        val THAT = setOf("to", "то", "це")
        val USUAL = setOf("zwykle", "zawsze", "завжди", "зазвичай")
        val HELD = listOf("say", "remind", "wake", "when")
        val ASKS = setOf("is.q", "is.if", "is.cond", "is.tell")
        val FELT = setOf("zimno", "gorąco", "duszno", "холодно", "жарко", "душно")
        val NOT = setOf("nie", "не", "ні")
        val WORKS = setOf("działa", "chodzi", "grzeje", "chłodzi", "працює", "гріє", "холодить")
        val BLOWN = Regex("^(?:za mocno|za bardzo|zbyt mocno|занадто сильно|надто сильно) (?:wieje|dmucha|дме|дує) (?=.)")
        val AIR = setOf("obj.fan", "obj.window", "obj.windows", "obj.roof", "obj.sunroof", "act.off")
    }
}

/** "tylko tylne" */
private fun NamedWords.only(i: Int): Boolean = i < words.lastIndex && "is.only" in lexeme(i) && lexeme(i + 1).any("at.")

private val NARROWS = setOf("later", "is.only", "is.except", "is.without", "is.instead", "is.rather", "is.retract")
private val BODY = setOf("obj.feet", "obj.face", "obj.body", "obj.wheel")

/** Where the command of [v] ends that says all before "i": "mój fotel podgrzej i klimę wyłącz"; else [last]. */
private fun Rows.command(v: Int, last: Int): Int = if (closes(v)) end(v) else last
