package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/**
 * "proszę zamknąć okna, dach zostawić", "chcę, żebyś zamknął okna", "zamknąłbyś okna?", "okna zamknąć" as "zamknij okna, dach zostaw":
 * asked kindly, the same is meant. What is told, forbidden or wondered about stays as it was said. Pure.
 */
internal class Polite(private val lexicon: Lexicon) {
    private val pack = lexicon.pack
    private val reader = WordReader(lexicon)
    private val orders = lexicon.orders

    fun plain(text: String): String {
        val spans = WORD.findAll(text).toList()
        val gaps = spans.indices.map { i -> text.substring(if (i == 0) 0 else spans[i - 1].range.last + 1, spans[i].range.first) }
        val said = Asked(Heard(spans.map { it.value.lowercase() }, gaps.map(PAUSE::containsMatchIn))).read()
        if (said.none { it != null }) return text
        val tail = text.substring(spans.last().range.last + 1)
        return spans.indices.joinToString("") { i -> gaps[i] + (said[i] ?: spans[i].value) }.trimStart(' ', ',') + tail
    }

    /** How the verbs still to come are bent: as nobody knows yet, "zamknąć", "zamknął", or never mind. */
    private enum class Bent { OPEN, NAMED, PAST, NO }

    /** The words of one sentence, by themselves. Pure. */
    private inner class Heard(val said: List<String>, val paused: List<Boolean>) {
        /** "zadzwonić", unlike "część" and "діти" */
        fun verb(i: Int): Boolean = VERB.matches(said[i]) && said[i] !in NOUNS && ids(said[i]).none(PLACED::containsMatchIn)

        fun start(i: Int): Int = (i downTo 1).firstOrNull { paused[it] } ?: 0

        /** "żeby zamknąć sprawę" says what for. */
        fun aims(i: Int): Boolean = said[i] in WHAT_FOR && (i + 1 until said.size).takeWhile { !paused[it] }.any(::verb)

        /** What the word at [i] says of the verbs behind it; null when it is no plea. */
        fun asks(i: Int): Bent? = when {
            said[i] in THAT || (said[i] == "щоб" && said.getOrNull(i + 1) in YOU) -> Bent.PAST
            said[i] in PLEAS || (said[i] in WOULD && said.getOrNull(i + 1) in BY) -> Bent.NAMED
            else -> null
        }

        /** "zamknąłbyś", "закрив би ти" */
        fun would(i: Int): Boolean = (YOU_WOULD.matches(said[i]) || (said.getOrNull(i + 1) in BY && said.getOrNull(i + 2) in YOU))

        /** Without a plea only things, places and small words stand ahead of "zamknąć": not "mąż chciał" nor "po co mam". */
        fun bare(i: Int): Boolean = (start(i) until i).all { k -> said[k] in LEAD || said[k] in SMALL || (k > 0 && said[k - 1] in WITHOUT) || said[k].all(Char::isDigit) || ids(said[k]).any(PLACED::containsMatchIn) }

        /** What may be told first: "zimno mi, zamknąć okna". */
        fun plain(i: Int): Boolean = said[i] in SMALL || (i > 0 && said[i - 1] in WITHOUT) || ids(said[i]).let { l -> l.isNotEmpty() && l.none { it in TELLS || it.startsWith("act.") } } || said[i].all(Char::isDigit)

        /** "вимкнув підігрів", "…, підігрів керма": the word is a thing as well as a past, and here it is the thing. */
        fun thing(i: Int): Boolean {
            if (ids(said[i]).none { it.startsWith("obj.") }) return false
            val from = (i downTo 1).firstOrNull { paused[it] || said[it - 1] in JOINS } ?: 0
            val to = (i + 1 until said.size).firstOrNull { paused[it] || said[it] in JOINS } ?: said.size
            return paused[i] || (from until to).any { it != i && orders.ofPast(said[it]) != null }
        }
    }

    /** One sentence on its way from word to word; [out] is what each is to be put as, null when it stays. */
    private inner class Asked(private val heard: Heard) {
        private val said = heard.said
        private val paused = heard.paused
        private val out = arrayOfNulls<String>(said.size)
        private var bent = Bent.OPEN
        private var intro = emptySet<Int>()
        private var clause = 0
        private var title = false

        /** "zadzwonić do mamy i zamknąć okna": without a command for each verb none is changed. */
        private var whole = true

        /** Nothing is changed behind a word that tells of somebody, wonders, or says when. */
        fun read(): List<String?> {
            // "włączyć muzykę czy zostawić", "jechać do Krakowa, żeby zamknąć sprawę"
            if (said.drop(1).any { it in WHETHER } && said.indices.none { heard.asks(it) != null } || said.indices.any(heard::aims)) return out.asList()
            said.indices.takeWhile(::goes)
            return if (whole) out.asList() else said.map { null }
        }

        /** False when nothing from [i] on is to be changed. */
        private fun goes(i: Int): Boolean {
            if (paused[i]) {
                clause = i
                title = false
            }
            val plea = heard.asks(i)
            val ordered = bent == Bent.OPEN && orders.has(said[i])
            if (ordered || shuts(i) || plea?.let { begs(i, it) } == false) return false
            if (plea != null) begin(i, plea) else verb(i)
            return whole
        }

        private fun begin(i: Int, how: Bent) {
            bent = how
            val from = (i downTo clause + 1).firstOrNull { said[it - 1] !in AUX } ?: clause
            val to = (i + 1 until said.size).firstOrNull { said[it] !in YOU } ?: said.size
            // "lepiej zamknij okna" is said as well.
            if (said[i] !in RATHER) intro = intro + (from until to)
        }

        /** "nie wiem", "mąż chciał", "dzieci pytają", "jak otworzyć okna", "щоб ти знав, я закрив вікна" */
        private fun shuts(i: Int): Boolean = when {
            heard.asks(i) != null || said.getOrNull(i + 1)?.startsWith("naj") == true -> false
            // "zimno mi, czy możesz zamknąć okna", unlike "dziadek ciekaw, czy możesz" and "czy chcę"
            said[i] in WHETHER -> bent == Bent.NO || (i + 1 until said.size).firstOrNull { said[it] !in YOU }?.let { said[it] in CAN } != true
            said[i] in HOW -> out.none { it != null } || said.getOrNull(i + 1)?.let(::named) == true
            else -> BLOCKS.matches(said[i]) || (bent == Bent.PAST && said[i] in ME)
        }

        /** The car is asked, by the one who speaks: nothing but a greeting stands ahead of the plea, or another plea does. */
        private fun begs(i: Int, plea: Bent): Boolean {
            val ahead = said.subList(clause, i)
            val more = bent == Bent.NAMED || bent == Bent.PAST
            val led = ahead.all { it in LEAD } || (more && ahead.last() in JOINS && ahead.none { it in HOW || it in WHY })
            // "zimno mi, żebyś zmarzł" asks for nothing; "чи хотів би ти" asks the one who listens.
            val whose = if (plea == Bent.PAST) i == clause && i == 0 || more else said[i] !in WANT || said.getOrNull(i + 2) !in YOU
            return led && whose && said.getOrNull(i + 1) !in LATER
        }

        private fun verb(i: Int) {
            if (said[i] in JOINS) title = false
            if ("obj.track" in ids(said[i])) title = true
            val told = if (title) null else order(i)
            if (told == null) {
                if (bent == Bent.OPEN && !heard.plain(i)) bent = Bent.NO
                whole = bent != Bent.NAMED || title || leans(i) || !heard.verb(i)
                return
            }
            intro.forEach { out[it] = "" }
            out[i] = told
            intro = emptySet()
            // "puść Otworzyć drzwi"
            title = "act.play" in ids(told)
            if (bent == Bent.OPEN) bent = Bent.NAMED
        }

        private fun order(i: Int): String? = when {
            bent == Bent.OPEN && heard.would(i) -> conditional(i)
            i in intro -> null
            bent == Bent.PAST -> orders.ofPast(said[i]).takeUnless { heard.thing(i) }
            bent == Bent.NO || leans(i) || (bent == Bent.OPEN && !heard.bare(i)) -> null
            else -> orders.of(said[i])
        }

        private fun conditional(i: Int): String? {
            val told = orders.ofPast(said[i].replace(YOU_WOULD, "$1"))?.takeIf { heard.bare(i) } ?: return null
            begin(i, Bent.PAST)
            return told
        }

        /** "przestać grzać", "pomóc zamknąć": the second verb goes with the first. */
        private fun leans(i: Int): Boolean = i > 0 && !paused[i] && named(said[i - 1]) && (out[i - 1] != null || PHASE.containsMatchIn(said[i - 1]))

    }

    private fun ids(word: String): Set<String> = reader.read(reader.words(listOf(word))).flatMapTo(HashSet()) { it.ids + if (it.number != null) setOf("number") else emptySet() }

    private fun named(word: String): Boolean = Mood.of(lexicon.word(word), pack) == Mood.NAMED

    private companion object {
        fun set(words: String): Set<String> = words.split(' ').toSet()

        val WORD = Regex("[\\p{L}\\d'’]+")
        val PAUSE = Regex("[,.;:!?]")
        val PLEAS = set(
            "proszę poproszę prosiłbym prosiłabym możesz możecie mógłbyś mogłabyś moglibyście chcę chcemy chciałbym chciałabym chcielibyśmy trzeba należy lepiej można " +
                "прошу можеш можете хочу хочемо треба потрібно краще можна",
        )
        val WOULD = set("міг могла могли хотів хотіла хотіли")
        val VERB = Regex(".*(?:[aiyąu]ć|jeść|móc|[аиіуя]ти)")
        val NOUNS = set("діти карти хати карпати габарити")
        val WANT = set("хотів хотіла хотіли")
        val ME = set("ja я")
        val BY = set("би б")
        val YOU = set("ty ти ви би б")
        val AUX = set("czy чи ja я ty ти bardzo дуже uprzejmie щиро ласкаво") + PLEAS
        val THAT = set("żebyś żebyście abyś abyście")
        val RATHER = set("lepiej краще")
        val CAN = set("możesz możecie mógłbyś mogłabyś moglibyście można можеш можете міг могла могли можна")
        val WHAT_FOR = set("żeby aby by щоб щоби")
        val PLACED = Regex("^(?:obj|at|zone|num|ord|unit|amt|mode|after)")
        val WHETHER = set("czy чи")
        val NOT = set("nie не")
        val LEAD = AUX + set("a i to no hej halo cześć witaj słuchaj dobra dobrze ok okej dzień dobry cię ciebie was o а і й то ну гей привіт слухай добре добрий день тебе вас про це")
        val WHY = set("bo gdyż ponieważ że jeśli jeżeli gdy бо що якщо коли тому")
        val LATER = set("będzie było буде було")
        val HOW = set("jak gdzie kiedy czemu dlaczego gdy gdyby jeśli jeżeli zanim dopiero як де коли чому навіщо якщо якби щойно перш")
        val JOINS = set("i oraz a і й та а")
        val SMALL = JOINS + NOT + set("mi мені stop w we z ze bez na do po od przy o u z стоп в у з із без на до по від при")
        val WITHOUT = set("bez без")
        val TELLS = set("is.q is.if is.want")
        val YOU_WOULD = Regex("(.+(?:ł|ła|li|ły))by(?:ś|ście)")
        val BLOCKS = Regex(
            "chce|chcą|chcia.*|хоче|хочуть|хоті.*|żeby|żebym|żebyśmy|aby|abym|że|щоб|щоби|(?:nie)?(?:mogę|możemy|umiem|potrafię|muszę|musimy|musisz|wolno|wiem|wie|wiemy)|можу|можемо|вмію|мушу|мусиш|знаю|знає|" +
                "miał.*|мав|мала|pew(?:ien|na|ny)|впевнен.*|певен|(?:za|s)?pyta.*|(?:за|с)?пита.*|mówi.*|каза.*|каже.*|kaza.*|każe.*|twierdz.*|тверд.*|(?:po)?prosi.*|(?:по)?прос.*|zastanawia.*|zamierza.*|збира.*|вага.*|дума.*|myśl.*|" +
                "(?:zapom|przypom|pamięt|powie|spróbuj|pomóż|забу|нагада|пам'ята|скаж|спробуй|допомож).*",
        )

        /** "zacząć grzać" */
        val PHASE = Regex("^(?:zacz|pomó|pomag|pozwol|spróbow|поча|допомо|дозвол|спробув|ста[тв])")
    }
}

/** The command each verb of the lexicon has: "zamknij" for "zamknąć", "zostaw" for "zostawić". Pure. */
internal class Orders(private val pack: VoiceLangPack, forms: List<Form>) {
    private class Verb(val word: Word, val ids: Set<String>)

    private val verbs: Map<Mood, List<Verb>> = forms.flatMap { f -> f.words.filterNot { it.stem }.map { Triple(it.raw, it.folded, f.id.takeIf { _ -> f.words.size == 1 }) } }
        .groupBy { it.first }.map { (raw, all) -> Verb(Word(raw, all[0].second), all.mapNotNullTo(HashSet()) { it.third }) }
        .groupBy { Mood.of(it.word, pack) }
    private val named = verbs[Mood.NAMED].orEmpty().filter { pack == VoiceLangPack.PL || it.word.raw.endsWith("ти") }.associateBy { it.word.raw }
    private val told = verbs[Mood.COMMAND].orEmpty().filterNot { MANY.matches(it.word.raw) }
    private val pairs = named.mapNotNull { (raw, verb) -> command(verb)?.let { raw to it } }.toMap() + IRREGULAR
    private val commands = pairs.values.toSet()

    /** "zamknij" of "zamknąć"; null when it is no verb the lexicon knows. */
    fun of(word: String): String? = pairs[word]

    /** "zamknij" of "zamknął", "zamknęła" */
    fun ofPast(word: String): String? = (ODD.firstNotNullOfOrNull { (from, to) -> to.takeIf { from.matches(word) } } ?: AskedFor.named(word, pack))?.let(pairs::get)

    fun has(word: String): Boolean = word in commands

    private fun command(verb: Verb): String? {
        val near = verb.ids.filterTo(HashSet()) { it.startsWith("act.") || it.startsWith("is.") || it.startsWith("cmp.") }.takeIf { it.isNotEmpty() } ?: return null
        fun shared(v: Verb): Int = v.word.folded.commonPrefixWith(verb.word.folded).length
        fun left(v: Verb): Int = v.word.folded.length - shared(v)
        return told.filter { v -> v.ids.any(near::contains) && shared(v) >= MIN && left(v) <= MOST && verb.word.folded.length - shared(v) <= ENDING }
            .minWithOrNull(compareBy({ left(it) - shared(it) }, { left(it) }, { it.word.raw.length }))?.word?.raw
    }

    private companion object {
        const val MIN = 2
        const val MOST = 3
        const val ENDING = 5
        val MANY = Regex(".*(?:cie|my|że|am|[eay]sz|(?<!c)isz|uścisz|те|мо|м|лі|юс[ья]|[єеї]ш|(?<!л)иш|ння|ття|nie|nia)")
        val IRREGULAR = (
            "jechać jedź zostawić zostaw poprowadzić poprowadź wrócić wróć zabrać zabierz odebrać odbierz zapisać zapisz wziąć weź zacząć zacznij dać daj złożyć złóż rozłożyć rozłóż ruszać ruszaj naładować naładuj podwyższyć podwyższ " +
                "їхати їдь залишити залиш лишити лиши відкрити відкрий поставити постав показати покажи вести веди чіпати чіпай взяти візьми дати дай відхилити відхили повернути поверни " +
                "скласти склади розкласти розклади завезти завези прокласти проклади"
            ).split(' ').chunked(2).associate { (named, told) -> named to told }
        val ODD = listOf(
            "znalazła?" to "znaleźć", "знайш(?:ов|ла)" to "знайти", "zawi(?:ózł|ozła)" to "zawieźć", "podni(?:ósł|osła)" to "podnieść", "відв(?:із|езла)" to "відвезти", "завезла|завіз" to "завезти",
            "збер(?:іг|егла)" to "зберегти", "в(?:ів|ела)" to "вести", "склала?" to "скласти", "склав" to "скласти",
        ).map { (from, to) -> Regex(from) to to }
    }
}
