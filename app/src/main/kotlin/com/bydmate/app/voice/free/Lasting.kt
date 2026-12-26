package com.bydmate.app.voice.free

/** For how long or for how many, which nothing in the car can keep: "podgrzej fotel na 5 minut", "dla dwóch" are no level. Pure. */
internal class Lasting(private val lexicon: Lexicon, private val reader: WordReader) {

    /** The command without the time it should last and whom it is for, or null when none is said or no whole command is left. */
    fun without(tokens: List<String>): List<String>? {
        val said = tokens.joinToString(" ")
        val time = TIME.find(said) ?: OTHERS.firstNotNullOfOrNull { it.find(said) }?.takeIf { ordered(said.take(it.range.first).trim()) } ?: return null
        val rest = said.removeRange(time.range).trim().split(' ')
        val words = reader.words(rest)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        return rest.takeIf { s.words.indices.any { i -> s.commands(i, lexicon.pack) } }
    }

    /** The words [said] ahead order something, unlike "mam", "bo za" and "puść piosenkę", which go on with a name. */
    private fun ordered(said: String): Boolean {
        if (said.isEmpty()) return true
        val words = reader.words(said.split(' '))
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        // "вікна на хвилину відкрий"
        if (s.lexemes.all(Lexeme::names)) return true
        return words.indices.any { s.ordered(it, lexicon.pack) } && words.indices.none(s::because) && s.lexemes.none { it.any(NAMING) }
    }

    private companion object {
        val NAMING = setOf("obj.track", "act.play", "act.go", "act.find", "act.route", "act.save", "act.run", "obj.rule", "obj.app")
        private const val LONG = "minut[aęy]?|minutk[ięa]|minutek|godzin[aęy]?|godzink[ęi]|sekund[ęay]?|хвилин[уиа]?|хвилинок|хвилинк[иу]|годин[уиа]?|годинк[уи]|секунд[уиа]?"
        private const val MANY = "\\d+|[^ ]*(?:dzieścia|dzieści|naście|dziesiąt|дцять|десят|надцять)|jedną|dwie|trzy|cztery|pięć|sześć|siedem|osiem|dziewięć|dziesięć|sto|parę|kilka|pół|" +
            "одну|дві|три|чотири|п ?ять|шість|сім|вісім|дев ?ять|десять|сорок|кілька|пару|пів"
        val TIME = Regex("(?:^| )(?:na|przez|на|протягом|упродовж) (?:(?:jakieś|około|якихось|десь|приблизно) )?(?:(?:$MANY) ){1,3}(?:$LONG)(?= |$)")

        private const val MINUTES = "minut[aęy]?|minutk[ięa]|minutek|хвилин[уиа]?|хвилинок|хвилинк[иу]"
        private const val ABOUT = "maksimum|maks|maksymalnie|minimum|co najmniej|przynajmniej|najwyżej|jakieś|około|gdzieś|tak z|z|mniej więcej|chociaż|co|dobre|" +
            "десь|приблизно|близько|якихось|максимум|максимально|мінімум|не більше|щонайменше|хоч|хоча б|кожні|кожних"
        private const val COUNT = "dwóch|dwojga|trzech|trojga|czterech|czworga|pięciu|pięciorga|sześciu|dwójki|trójki|czwórki|piątki|szóstki|двох|трьох|чотирьох|п ?яти|п ?ятьох|шести|шістьох|двійки|трійки|четвірки|п ?ятірки|\\d"
        private const val WITH = "dwoma|dwiema|dwójką|trzema|trójką|czterema|czwórką|pięcioma|piątką|sześcioma|szóstką|двома|трьома|чотирма|п ?ятьма|шістьма|двійкою|трійкою|четвіркою|п ?ятіркою"
        private const val PEOPLE = "osób|osoby|osobami|dzieci|dziećmi|dzieciaków|dzieciakami|ludzi|ludźmi|pasażerów|pasażerami|осіб|людей|людьми|дітей|дітьми|пасажирів|пасажирами"

        /** "podgrzej fotel pięć minut", "підігрій сидіння п'ять хвилин", "хвилин на п'ять", "dla dwóch", "z piątką dzieci", "do końca trasy". */
        val OTHERS = listOf(
            "(?:(?:$ABOUT) )*(?:(?:$MANY) ){1,3}(?:$MINUTES)",
            "(?:десь )?(?:$MINUTES) (?:на )?(?:$MANY)(?: (?:$MANY))?",
            "(?<!на )хвилинку$|на хвилину",
            "(?:dla|для) (?:nas |нас )?(?:$COUNT)(?: (?:$PEOPLE))?",
            "(?:z|ze|з|із|зі) (?:(?:$WITH)(?: (?:$PEOPLE))?|\\d (?:$PEOPLE))",
            "(?:do końca|до кінця) (?:(?:tej|całej|цієї|всієї) )?(?:trasy|drogi|jazdy|podróży|dnia|wyjazdu|piosenki|маршруту|дороги|поїздки|подорожі|шляху|дня|пісні)",
        ).map { Regex("(?:^| )(?:$it)(?= |$)") }
    }
}
