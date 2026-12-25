package com.bydmate.app.voice.free

/**
 * Cuts off what stands around a whole command and changes nothing in it: a greeting, a call to the car, thanks, hurry,
 * what it is for. The rest must be a command with a thing of its own, or the words stay. Pure.
 */
internal class Frills(private val lexicon: Lexicon, private val reader: WordReader) {

    /** The bare command, or null when nothing was cut. */
    fun without(tokens: List<String>): List<String>? {
        var at = 0
        while (true) at += AHEAD.find(tokens.drop(at).joinToString(" "))?.value?.trim()?.count { it == ' ' }?.plus(1) ?: break
        var said = tokens.drop(at)
        while (said.lastOrNull() !in FOND || !TITLED.matches(said.getOrNull(said.lastIndex - 1).orEmpty())) said = BEHIND.find(said.joinToString(" "))?.let { said.take(it.range.first.let { end -> said.joinToString(" ").take(end).split(' ').size }) } ?: break
        said = purpose(said) ?: said
        return said.takeIf { it.size < tokens.size && it.isNotEmpty() && it.last() !in OPEN && whole(it) }
    }

    /** "..., żeby dziecko nie marudziło", "..., bo tak": why, when no other wish hides in it. */
    private fun purpose(said: List<String>): List<String>? {
        val at = said.indices.firstOrNull { it > 0 && said[it] in WHY } ?: return null
        val s = named(said)
        val tail = at..said.lastIndex
        val asks = tail.any { i -> (i >= s.lexeme(at).to && s.commands(i, lexicon.pack) && said[i] !in BEG) || s.lexeme(i).let { l -> l.number != null || l.any(MATTERS) || l.any("obj.") || l.any("unit.") } }
        // "puść piosenkę żeby nie było" is a title.
        return if (asks || "obj.track" in s.lexeme(at - 1)) null else said.take(at)
    }

    /** Where a new wish starts in [said]. */
    fun starts(said: List<String>): (Int) -> Boolean = named(said).let { s -> { i -> s.commands(i, lexicon.pack) } }

    /** [said] starts with a verb, unlike "nadmuch na szybę". */
    fun orders(said: List<String>, at: IntRange = 0..0): Boolean = named(said).let { s -> at.any { s.commands(it, lexicon.pack) && !s.lexeme(it).any("obj.") } }

    /** Stopping is all that [said] tells to do. */
    fun halts(said: List<String>): Boolean = named(said).lexemes.filter { it.any("act.") }.let { acts -> acts.isNotEmpty() && acts.all { "act.stop" in it } }

    /** Which words of [said] are another's, or about another time. */
    fun others(said: List<String>): (Int) -> Boolean =
        named(said).let { s -> { i -> s.has(i, "say") || s.has(i, "when") || s.lexeme(i).any(ELSE) || said[i] in BEG } }

    /** A command with a thing of its own. */
    fun whole(said: List<String>): Boolean = named(said).let { s -> s.whole(s.words.indices, lexicon.pack) }

    private fun named(said: List<String>): NamedWords {
        val words = reader.words(said)
        return NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
    }

    private companion object {
        val MATTERS = setOf("later", "is.cond", "is.tell", "is.only")
        val ELSE = setOf("is.tell", "is.third", "is.cond", "later")
        val WHY = setOf("żeby", "żebym", "żebyśmy", "aby", "bo", "bowiem", "щоб", "щоби", "аби", "бо")

        /** "bo dzieci proszą" */
        val BEG = setOf("prosi", "proszą", "просить", "просять")

        /** "zamknij okna nie teraz", "jak już": the cut word belonged to this one. */
        val OPEN = setOf("nie", "jeszcze", "jak", "kiedy", "gdy", "od", "do", "i", "a", "że", "не", "ще", "як", "коли", "від", "до", "і", "та", "що")

        val FOND = setOf("kochanie", "kochany", "kochana", "любий", "люба", "коханий", "кохана")

        /** What follows is a title: "zagraj piosenkę Kochanie". */
        val TITLED = Regex("piosenk.*|utw[oó]r.*|kawałek|пісн.*|трек|композиці.*")

        private const val PL_AHEAD = "(hej|ej|halo|słuchaj|posłuchaj|no) (auto|autko|samochodzie|samochód|wozie|wóz|bryko|maszyno)|" +
            "samochodziku|samochodzie|samochód|bądź (?:tak )?(?:miły|miła|dobry|dobra) i|autko|wozie|bryko|maszyno|hej|ej|halo|siemka|siema|elo|cześć|słuchaj|posłuchaj|kochany|kochana|kochanie|" +
            "(no )?(weź|dawaj)|zapomniałem|zapomniałam|(chciałbym|chciałabym|potrzebuję|proszę) żebyś|(a )?(mógłbyś|mogłabyś|możesz) mi|pomóż mi|pomóż|mi|najpierw|od razu|w tej chwili|bez pośpiechu|bez zwłoki|między nami( mówiąc)?|szczerze mówiąc|krótko mówiąc"
        private const val UK_AHEAD = "(агов|гей|ей|слухай|послухай|алло|ну) (авто|машино|машинко|автівко|тачко)|" +
            "машинко|машино|будь (?:такий |така )?(?:ласкавий|ласкава|добрий|добра|любий|люба) (?:і|та|й)|автівко|тачко|агов|гей|ей|алло|привіт|слухай|послухай|любий|люба|коханий|кохана|" +
            "(ну )?давай|нумо|(я )?(тобі )?кажу( тобі)?|забув|забула|(я )?(хотів би|хотіла б|хочу) щоб ти|(мені )?(треба|потрібно) щоб ти|(а )?(міг би|могла б|можеш) (ти )?мені|допоможи мені|допоможи|мені|спочатку|спершу|одразу|відразу|цієї миті|без поспіху|без зволікань|між нами( кажучи)?|чесно кажучи|коротко кажучи"
        val AHEAD = Regex("^($PL_AHEAD|$UK_AHEAD) (?=.)")

        private const val PL_BEHIND = "(bardzo |uprzejmie |ładnie )?(proszę|dziękuję|dzięki)( cię| ci| bardzo)?|z góry (dziękuję|dzięki)|(dla|do) mnie|mi|co|dobrze|okej|ok|" +
            "już|teraz|zaraz|natychmiast|szybko|(trochę |no )?szybciej|od razu|w tej chwili|w końcu|wreszcie|" +
            "z łaski swojej|kochany|kochana|kochanie|autko|samochodziku|na (chwilę|chwilkę|moment|momencik)|no"
        private const val UK_BEHIND = "((дуже|щиро|красно|наперед|заздалегідь) )?(прошу|дякую|спасибі)( тебе| тобі| дуже)?|будь ласка|(для мене|мені)|добре|окей|ок|" +
            "вже|зараз|негайно|швидко|(трохи |ну )?швидше|одразу|відразу|цієї миті|нарешті|" +
            "любий|люба|коханий|кохана|машинко|на (хвилинку|хвилину|мить|хвильку)|ну"
        val BEHIND = Regex(" ((i|і|та|й) )?($PL_BEHIND|$UK_BEHIND)$")
    }
}
