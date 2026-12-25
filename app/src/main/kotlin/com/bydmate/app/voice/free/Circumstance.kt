package com.bydmate.app.voice.free

/**
 * "po pracy", "w tunelu", "o świcie": when or where, said with a preposition and a word that names nothing in the car.
 * Nobody can tell whether that is now, so the command beside it is only asked about; "od teraz" is now. Phrases that say
 * nothing of the time are "soft" or "around manner" in the lexicon. Pure.
 */
internal object Circumstance {
    private val SET = Regex(
        "(?:(?:kolejnym|innym|następnym|іншим|наступним) (?:razem|разом)|w drodze (?:powrotnej|(?:do|na|z|nad|w) \\S+)|po drodze (?:do|na|z|nad|w) \\S+|na zewnątrz|na postoju|" +
            "w nocy|z rana|nad ranem|pod wieczór|na rano|na wieczór|do południa|na koniec (?:trasy|podróży|jazdy|drogi)|" +
            "вночі|уночі|(?:під|на) вечір|до полудня|(?:над|під|на) ранок|(?:в|у|на) кінці (?:маршруту|дороги|поїздки|шляху)|на (?:наступній|найближчій) \\S+|" +
            "(?:w|na) połowie (?:drogi|trasy|podróży|jazdy)|pod koniec \\S+|по дорозі (?:на|до|в|у|з|над|за|додому)(?: \\S+)?|на зворотному шляху)(?= |$)",
    )
    private val NOW = Regex("(?:od teraz|відтепер|(?:w|przy) (?:tak(?:i|im|iej|ą)|ten|tę|tą|tym|tej) (?:$WEATHER)|(?:у|в|при|за) (?:так(?:у|ий|ому|ій|ої|ого)|цю|цей|цьому|цій|цієї|цього) (?:$WEATHER))(?= |$)")

    /** "w razie deszczu", "tuż przed domem": whatever follows. */
    private val EVENT = Regex(
        "(?:w (?:chwili|momencie|procesie)(?! obecn)|(?:у|в) (?:момент|мить|процесі)|podczas|w trakcie|w czasie|w razie|w przypadku|z chwilą|під час|(?:у|в) (?:разі|випадку)|з моменту|протягом|наприкінці|" +
            "(?:tuż|zaraz|od razu|krótko|dopiero|якраз|одразу|відразу|аж) (?:przed|po|za|перед|після|за)) (?=\\S)",
    )

    /** "po pracy", unlike "po prawej" and "przy fotelu". */
    private val NEAR = setOf("po", "przy", "після", "при")
    private val AFTER = setOf("po", "після")
    private val AT = setOf(
        "w", "we", "o", "z", "ze", "na", "od", "przez", "pod", "nad", "za", "koło", "obok", "u",
        "в", "у", "о", "об", "з", "із", "зі", "на", "від", "через", "під", "над", "за", "біля", "коло", "по",
    )

    /** "po mojej", "przy tym", "po co": no event. */
    private val SAYING = Regex("(?:mojej|twojej|jego|jej|lewej|prawej|obu|drodze|co|czym|czemu|ile|raz|swojemu|що|чого|чому|цьому|того|всьому)(?: .*)?")
    private val THING = setOf("obj.seat", "obj.seats", "obj.window", "obj.windows", "obj.glass", "obj.car")
    private val DASH = Regex("(?:prędkościomierz|licznik|zegar|kierownic|desk|desc|спідометр|щитк|прилад|панел|керм)\\S*")
    private val GOAL = setOf("obj.home", "obj.work")
    private val APPS = setOf("spotify", "ytmusic", "youtube")
    private val LIKE = setOf("jak", "niż", "bo", "żeby", "як", "ніж", "бо", "щоб")
    private val WITH = setOf("z", "ze", "з", "із", "зі")
    private val ERRAND = setOf("po", "по")
    private val DONE = Regex("\\S+(?:niu|ciu)|висадки|посадки|\\S+(?:ння|ття)")

    /** What a command may be about; "w garażu" and "w korku" are none of it. */
    private val OURS = listOf("obj.", "at.", "amt.", "mode.", "cmp.", "st.", "act.", "unit.percent", "unit.degree", "unit.level", "is.near", "later", "ord.")
    private val PLACES = GOAL + setOf("obj.charge", "act.quit", "act.next", "act.prev", "ord.1", "ord.2", "ord.3", "ord.last")

    /** Its words go on with a name: "puść piosenkę o świcie", "jedź pod most", "zapisz pod nazwą". */
    private val NAMING = setOf("act.play", "act.go", "act.route", "act.find", "act.save", "act.run", "act.show", "obj.track", "obj.music", "obj.rule", "obj.app", "obj.nav")

    /** "na światłach", unlike "na słabo" and "na trasę". */
    private val WHERE = Regex(".*(?:[^n]ie|nie|u|ach|rze|dze|cie|ce|і|ї|ах|ях|[ая]нку|тку)")

    /** "po papiery", "по папери": what for, unlike "po pracy". */
    private val WHEN = Regex(".*(?:u|e|ach|[jilnw]i|cy|szy|ży|rzy|ym|im|ej|і|ї|у|ю|ах|ях|ому|ій|их)")

    /** The one that starts at the word [i] and may go on to [end], [paused] behind a comma; null when none does. */
    fun at(s: NamedWords, i: Int, end: Int, paused: Boolean, ordered: Boolean): Pair<IntRange, Waits>? {
        val said = (i until end).joinToString(" ") { s.words[it].raw }
        val first = paused || i == 0
        val set = SET.matchAt(said, 0)?.takeIf { ordered || (0 until i).none { s.words[it].raw in LIKE } }
        val now = NOW.matchAt(said, 0)
        return when {
            now?.value == said -> i until end to Waits.NOW
            Cause.tells(said.split(' '), EVENT.matchesAt(said, 0)) -> null
            Cause.names(said, first) -> i until end to Waits.NOW
            set != null -> i until i + set.value.split(' ').size to Waits.MAYBE
            now != null -> i until i + now.value.split(' ').size to Waits.NOW
            EVENT.matchesAt(said, 0) || beside(s, i, end, paused, ordered) -> i until end to Waits.MAYBE
            else -> null
        }
    }

    private fun beside(s: NamedWords, i: Int, end: Int, paused: Boolean, ordered: Boolean): Boolean {
        val what = i + 1 until end
        if (what.isEmpty() || idle(s, i, end)) return false
        val word = s.words[i].raw
        val somewhere = ordered && word in AT && strange(s, i, what)
        return (word in NEAR && happens(s, i, what, paused)) || (somewhere && (paused || i == 0 || told(s, i)))
    }

    /** "na spokojnie", "po cichu", "w samochodzie": one phrase of the lexicon, or nothing but politeness. */
    private fun idle(s: NamedWords, i: Int, end: Int): Boolean =
        s.has(i, "manner") || s.lexeme(i).let { it.to > i + 1 && (it.soft || "join" in it || "is.so" in it || it.any("obj.")) } || (i + 1 until end).all { s.lexeme(it).soft }

    /** The words [what] behind the preposition [i] name an event, no place, no way of doing it. */
    private fun happens(s: NamedWords, i: Int, what: IntRange, paused: Boolean): Boolean {
        val counted = s.lexeme(what.first).number != null && what.all { s.known(it) }
        val way = !paused && (goes(s, i) || errand(s, i, what))
        return !place(s, i, what) && !counted && !way && !SAYING.matches(what.joinToString(" ") { s.words[it].raw })
    }

    private fun place(s: NamedWords, i: Int, what: IntRange): Boolean =
        !DONE.matches(s.words[what.first].raw) && (what.firstOrNull { !s.lexeme(it).soft }?.let { s.lexeme(it).run { any("at.") || any("mode.") } } == true || DASH.matches(s.words[what.first].raw) || (s.words[i].raw !in AFTER && s.lexeme(what.first).any(THING)))

    /** "nawiguj do parkingu przy dworcu" says where to. */
    private fun goes(s: NamedWords, i: Int): Boolean =
        s.any("go", "bound", "way", "seek") && s.lexemes.none { it.from < i && it.any(GOAL) } && (0 until i).any { !s.known(it) || s.has(it, "kind") }

    /** "jedź do pracy po papiery" says what for. */
    private fun errand(s: NamedWords, i: Int, what: IntRange): Boolean =
        i > 0 && s.words[i].raw in ERRAND && s.lexeme(what.first).number == null && !WHEN.matches(s.words[what.first].raw)

    /** Nothing in the car is named behind the preposition [i]. */
    private fun strange(s: NamedWords, i: Int, what: IntRange): Boolean {
        val named = what.map(s::lexeme) + listOfNotNull(s.lexeme(i).takeIf { it.to > i + 1 })
        val ours = named.any { l -> l.ids.any { id -> id !in PLACES && OURS.any(id::startsWith) } } || (i..what.last).any { j -> s.forms[j].any { it.id in APPS || it.id.startsWith("app") } }
        val last = s.lexeme(what.last)
        return !ours && last.number == null && !SAYING.matches(what.joinToString(" ") { s.words[it].raw }) && named.any { !it.soft } && !goal(s, what)
    }

    /** "na lotnisko jedź": the only place to go to. */
    private fun goal(s: NamedWords, what: IntRange): Boolean =
        s.any("go", "bound", "seek") && s.lexemes.none { it.any(GOAL) && it.from !in what } && (what.last + 1 until s.words.size).none { !s.known(it) || s.lexeme(it).any("obj.") }

    /** Without a pause behind the command: only a place or a time, never a name or a way of doing it. */
    private fun told(s: NamedWords, i: Int): Boolean {
        if (s.words[i].raw in WITH || s.lexeme(i + 1).number != null || (0 until i).any { s.words[it].raw in LIKE }) return false
        val before = s.lexemes.filter { it.from < i }
        return before.all { it.known } && before.none { it.any(NAMING) } && WHERE.matches(s.words[i + 1].raw)
    }
}
