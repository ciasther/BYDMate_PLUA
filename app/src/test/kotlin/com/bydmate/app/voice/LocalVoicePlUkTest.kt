package com.bydmate.app.voice

import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.data.vehicle.CommandTranslator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LocalVoicePlUkTest {
    @Test fun allLocalDictionaryEntriesAreUnambiguousAndDispatchable() {
        val knownCommands = VoiceCatalog.ALL.flatMap { spec ->
            val range = spec.value
            if (range == null) listOf(spec.command(null))
            else (range.min..range.max).map { spec.command(it) }
        }.toSet()
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) assertPackIsDispatchable(pack, knownCommands)
    }

    /** The catalog, or what the real translator resolves: the dispatcher handles more than the catalog lists. */
    private fun isDispatchable(command: String, known: Set<String>): Boolean =
        command in known || CommandTranslator.resolveRearSeatHeat(command) != null ||
            CommandTranslator.resolveSeat(command) != null || CommandTranslator.resolve(command).isNotEmpty()

    @Test fun theDispatchOracleRejectsInventedCommands() {
        for (bad in listOf("后左座椅加热9档", "完全胡编乱造", "", "主驾座椅加热99档")) {
            assertTrue(bad, !isDispatchable(bad, emptySet()))
        }
        for (good in listOf("后左座椅加热2档", "主驾座椅加热4档")) assertTrue(good, isDispatchable(good, emptySet()))
    }

    private fun assertChoiceIsDispatchable(phrase: String, choice: ParseResult.Choice, knownCommands: Set<String>) {
        assertTrue(phrase, choice.options.size >= 2 && !choice.approx)
        for (o in choice.options) {
            assertTrue("$phrase: an option with no label", o.labels.isNotEmpty())
            assertTrue("$phrase: an option with no command", o.commands.isNotEmpty())
            o.commands.forEach { assertTrue("$phrase: $it", isDispatchable(it, knownCommands)) }
        }
    }

    private fun assertPackIsDispatchable(pack: VoiceLangPack, knownCommands: Set<String>) {
        val dictionary = TestDictionaries.of(pack)
        assertEquals(emptyList<String>(), dictionary.conflicts())
        val questions = mutableSetOf<VehicleQuestion>()
        dictionary.phrases().forEach { (phrase, result) ->
            assertEquals(phrase, result, dictionary.match(pack.words(phrase)))
            if (result is ParseResult.Command) {
                result.commands.forEach { command ->
                    assertTrue(command, isDispatchable(command, knownCommands))
                }
            }
            if (result is ParseResult.Choice) assertChoiceIsDispatchable(phrase, result, knownCommands)
            if (result is ParseResult.Ask) questions.add(result.question)
        }
        assertEquals(VehicleQuestion.entries.toSet(), questions)
    }

    @Test fun dictionariesLoadAndAnswerWithoutAgent() {
        for ((language, phrases) in listOf(
            VoiceLanguage.PL to listOf("Ile mam procent baterii?", "Jaka jest temperatura na zewnątrz?", "Jaki mam zasięg?"),
            VoiceLanguage.UK to listOf("Який заряд батареї?", "Яка температура на вулиці?", "Який запас ходу?"),
        )) {
            NluParser.warmUp(language)
            val questions = listOf(VehicleQuestion.SOC, VehicleQuestion.OUTSIDE_TEMP, VehicleQuestion.RANGE)
            phrases.zip(questions).forEach { (phrase, question) ->
                assertEquals(phrase, ParseResult.Ask(question), NluParser.parse(phrase, language))
            }
        }
    }

    @Test fun normalizationAndCommands() {
        assertEquals(ParseResult.Command("设置温度22"), NluParser.parse("Proszę ustaw temperaturę na dwadzieścia dwa stopnie", VoiceLanguage.PL))
        assertEquals(ParseResult.Command("设置温度22"), NluParser.parse("Встанови температуру на двадцять два градуси", VoiceLanguage.UK))
        assertEquals(ParseResult.Volume("25"), NluParser.parse("Ustaw głośność na 25%", VoiceLanguage.PL))
        assertEquals(ParseResult.Volume("25"), NluParser.parse("Встанови гучність на 25%", VoiceLanguage.UK))
        assertEquals(ParseResult.OpenNavigator, NluParser.parse("Uruchom nawigację", VoiceLanguage.PL))
        assertEquals(ParseResult.Navigate("home", go = true), NluParser.parse("Їдь додому", VoiceLanguage.UK))
    }

    @Test fun refusesNegationsAndOutOfRangeValues() {
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Nie otwieraj szyberdachu", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Не відкривай люк", VoiceLanguage.UK))
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Ustaw temperaturę na 99", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Ustaw temperaturę na -22", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Ustaw temperaturę na-22", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Ustaw temperaturę na 22,5", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Встанови температуру на -22", VoiceLanguage.UK))
        assertEquals(ParseResult.Unrecognized, NluParser.parse("Встанови гучність на 999", VoiceLanguage.UK))
    }

    @Test fun hybridTelemetryUsesSeparateReadings() {
        val d = diParsData().copy(fuelPercent = 45, fuelRangeKm = 420, evRangeKm = 85)
        assertEquals(ParseResult.Ask(VehicleQuestion.FUEL_PERCENT), NluParser.parse("Ile mam paliwa?", VoiceLanguage.PL))
        assertEquals(ParseResult.Ask(VehicleQuestion.EV_RANGE), NluParser.parse("Який запас ходу на батареї?", VoiceLanguage.UK))
        assertEquals("Poziom paliwa to 45 procent.", VehicleQuestion.FUEL_PERCENT.answer(d, null, VoiceLanguage.PL))
        assertEquals("Zasięg na paliwie wynosi 420 kilometrów.", VehicleQuestion.FUEL_RANGE.answer(d, null, VoiceLanguage.PL))
        assertEquals("Запас ходу на електриці 85 кілометрів.", VehicleQuestion.EV_RANGE.answer(d, null, VoiceLanguage.UK))
        assertNull(VehicleQuestion.FUEL_PERCENT.answer(diParsData(), null, VoiceLanguage.PL))
    }

    @Test fun telemetryUsesRealValuesAndUnknownStaysUnknown() {
        val d = diParsData(soc = 72, exteriorTemp = -3)
        assertEquals("Poziom naładowania baterii to 72 procent.", VehicleQuestion.SOC.answer(d, null, VoiceLanguage.PL))
        assertEquals("Заряд батареї 72 відсотки.", VehicleQuestion.SOC.answer(d, null, VoiceLanguage.UK))
        assertEquals("Na zewnątrz jest minus 3 stopnie.", VehicleQuestion.OUTSIDE_TEMP.answer(d, null, VoiceLanguage.PL))
        assertEquals("На вулиці мінус 3 градуси.", VehicleQuestion.OUTSIDE_TEMP.answer(d, null, VoiceLanguage.UK))
        assertNull(VehicleQuestion.SOC.answer(null, null, VoiceLanguage.PL))
        assertNull(VehicleQuestion.OUTSIDE_TEMP.answer(null, null, VoiceLanguage.UK))
    }

    private fun ask(text: String, language: VoiceLanguage) = NluParser.parse(text, language)

    private fun assertAsks(language: VoiceLanguage, question: VehicleQuestion, phrases: List<String>) {
        phrases.forEach { assertEquals(it, ParseResult.Ask(question), ask(it, language)) }
    }

    private fun commandsOf(text: String, language: VoiceLanguage): List<String> {
        val result = NluParser.parse(text, language)
        assertTrue("$text -> $result", result is ParseResult.Command)
        return (result as ParseResult.Command).commands
    }

    @Test fun ownerQuestionAboutBatteryPercentIsSoc() {
        assertEquals(ParseResult.Ask(VehicleQuestion.SOC), ask("Ile procent baterii ma samochód?", VoiceLanguage.PL))
        assertEquals(ParseResult.Ask(VehicleQuestion.SOC), ask("Скільки відсотків батареї має машина?", VoiceLanguage.UK))
    }

    @Test fun polishQuestionsResolveToTheirReading() {
        val pl = VoiceLanguage.PL
        assertAsks(pl, VehicleQuestion.SOC, listOf(
            "ile procent baterii", "ile procent baterii ma auto", "ile procent ma bateria", "ile procent baterii mam",
            "ile procent baterii zostało", "ile mam procent baterii", "ile baterii", "ile mam baterii", "ile jest baterii",
            "ile zostało baterii", "ile mam prądu", "ile zostało prądu", "jaki jest stan baterii", "jaki stan baterii",
            "stan baterii", "poziom baterii", "jaki jest poziom baterii", "podaj poziom baterii",
            "jaki jest poziom naładowania", "jaki jest poziom naładowania baterii", "jaki jest poziom naładowania akumulatora",
            "jak naładowana jest bateria", "naładowanie baterii", "ile procent naładowania",
            "Hej, powiedz mi proszę ile mam baterii?", "POZIOM BATERII?", "Ile procent baterii ma samochód?",
        ))
        assertAsks(pl, VehicleQuestion.RANGE, listOf(
            "jaki zasięg", "zasięg", "jaki mam zasięg", "jaki jest zasięg", "podaj zasięg", "ile mam zasięgu",
            "ile zostało zasięgu", "ile kilometrów mogę przejechać", "ile kilometrów przejadę", "ile jeszcze przejadę",
            "ile kilometrów zasięgu", "Poproszę, jaki jest zasięg?",
        ))
        assertAsks(pl, VehicleQuestion.OUTSIDE_TEMP, listOf(
            "jaka jest temperatura na zewnątrz", "jaka temperatura na zewnątrz", "temperatura na zewnątrz",
            "ile stopni na zewnątrz", "ile jest stopni na zewnątrz", "jaka temperatura na dworze", "ile stopni na dworze",
            "jaka jest temperatura zewnętrzna", "Dziękuję, ile stopni na dworze?",
        ))
        assertAsks(pl, VehicleQuestion.CABIN_TEMP, listOf(
            "jaka jest temperatura w środku", "jaka temperatura w środku", "ile stopni w środku", "jaka temperatura w aucie",
            "jaka jest temperatura w samochodzie", "jaka jest temperatura w kabinie", "ile jest stopni w kabinie",
        ))
    }

    @Test fun ukrainianQuestionsResolveToTheirReading() {
        val uk = VoiceLanguage.UK
        assertAsks(uk, VehicleQuestion.SOC, listOf(
            "скільки відсотків батареї", "скільки відсотків батареї в машині", "скільки відсотків заряду", "скільки заряду",
            "скільки заряду батареї", "скільки заряду залишилося", "скільки залишилося заряду", "який заряд",
            "який заряд батареї", "заряд батареї", "рівень заряду", "який рівень заряду", "який рівень заряду батареї",
            "який заряд акумулятора", "скільки батареї", "на скільки заряджена батарея",
            "Скажи мені, будь ласка, який заряд батареї?", "Дякую, гей, ЗАРЯД БАТАРЕЇ",
        ))
        assertAsks(uk, VehicleQuestion.RANGE, listOf(
            "який запас ходу", "який у мене запас ходу", "запас ходу", "скільки кілометрів я можу проїхати",
            "скільки кілометрів проїду", "скільки ще проїду",
        ))
        assertAsks(uk, VehicleQuestion.OUTSIDE_TEMP, listOf(
            "яка температура зовні", "яка температура надворі", "яка температура на вулиці", "температура на вулиці",
            "скільки градусів зовні", "скільки градусів надворі", "скільки градусів на вулиці",
        ))
        assertAsks(uk, VehicleQuestion.CABIN_TEMP, listOf(
            "яка температура в салоні", "яка температура у салоні", "яка температура всередині",
            "скільки градусів в салоні", "скільки градусів у салоні", "яка температура в машині",
        ))
    }

    @Test fun plAndUkReachEverythingRuReaches() {
        val ru = Parity.ru
        assertTrue(ru.isNotEmpty())
        assertEquals("PL missing", emptySet<String>(), ru - Parity.pl)
        assertEquals("UK missing", emptySet<String>(), ru - Parity.uk)
    }

    @Test fun plAndUkReachExactlyTheSameOutputs() {
        assertEquals("only PL", emptySet<String>(), Parity.pl - Parity.uk)
        assertEquals("only UK", emptySet<String>(), Parity.uk - Parity.pl)
    }

    @Test fun plAndUkHaveMusicAndMediaKeys() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val results = TestDictionaries.of(pack).phrases().map { it.second }.toSet()
            assertTrue(pack.name, ParseResult.Music in results)
            for (key in listOf("next", "prev", "pause", "play")) {
                assertTrue("${pack.name} $key", ParseResult.Media(key) in results)
            }
        }
    }

    @Test fun negationsAndForeignPhrasesAreRefused() {
        val pl = VoiceLanguage.PL
        val uk = VoiceLanguage.UK
        listOf("nie otwieraj szyberdachu", "proszę nie otwieraj okna", "nie włączaj klimatyzacji", "Nie zamykaj okna", "otwórz").forEach {
            assertEquals(it, ParseResult.Unrecognized, ask(it, pl))
        }
        listOf("не відкривай люк", "будь ласка не відкривай вікно", "не вмикай кондиціонер").forEach {
            assertEquals(it, ParseResult.Unrecognized, ask(it, uk))
        }
        listOf("włącz", "nie", "", "   ", "proszę", "hej powiedz mi", "powiedz mi proszę", "открой люк", "otwórz szyberdach")
            .forEach { assertEquals(it, ParseResult.Unrecognized, ask(it, uk)) }
        listOf("włącz", "nie", "", "   ", "proszę", "hej powiedz mi", "powiedz mi proszę", "открой люк", "відкрий люк")
            .forEach { assertEquals(it, ParseResult.Unrecognized, ask(it, pl)) }
        listOf("дякую", "скажи мені будь ласка", "увімкни", "не", "відкрий").forEach {
            assertEquals(it, ParseResult.Unrecognized, ask(it, uk))
        }
    }

    @Test fun outOfRangeAndFractionalNumbersAreRefused() {
        listOf(
            "Ustaw temperaturę na 99", "Ustaw temperaturę na 15", "Ustaw temperaturę na 34", "Ustaw temperaturę na -22",
            "Ustaw temperaturę na 22,5", "Ustaw nawiew na 8", "Ustaw głośność na 101", "Ustaw głośność na -1",
        ).forEach { assertEquals(it, ParseResult.Unrecognized, ask(it, VoiceLanguage.PL)) }
        listOf(
            "Встанови температуру на 99", "Встанови температуру на 15", "Встанови температуру на 22,5",
            "Встанови гучність на 101",
        ).forEach { assertEquals(it, ParseResult.Unrecognized, ask(it, VoiceLanguage.UK)) }
        assertEquals(ParseResult.Command("设置温度16"), ask("Ustaw temperaturę na 16", VoiceLanguage.PL))
        assertEquals(ParseResult.Command("设置温度33"), ask("Встанови температуру на 33", VoiceLanguage.UK))
    }

    @Test fun veryLongTextIsUnrecognizedQuicklyWithoutException() {
        val random = Random(7)
        val vocab = mapOf(
            VoiceLanguage.PL to listOf("otwórz", "i", "oraz", "a", "także", "okno", "nie", "ile", "baterii", "zasięg", "proszę", "123"),
            VoiceLanguage.UK to listOf("відкрий", "і", "та", "а", "також", "вікно", "не", "скільки", "заряду", "запас", "будь", "ласка", "123"),
        )
        for ((language, words) in vocab) {
            NluParser.warmUp(language)
            val text = List(5000) { words[random.nextInt(words.size)] }.joinToString(" ")
            val start = System.nanoTime()
            val result = ask(text, language)
            assertTrue("took ${(System.nanoTime() - start) / 1_000_000} ms", System.nanoTime() - start < 10_000_000_000L)
            assertEquals(ParseResult.Unrecognized, result)
        }
    }

    @Test fun soloPhrasesNeverJoinACompound() {
        listOf("otwórz szyberdach i zasięg", "włącz klimatyzację i stan baterii", "włącz klimatyzację oraz poziom baterii").forEach {
            assertEquals(it, ParseResult.Unrecognized, ask(it, VoiceLanguage.PL))
        }
        listOf("відкрий люк і запас ходу", "увімкни кондиціонер та заряд батареї", "увімкни кондиціонер а також який заряд")
            .forEach { assertEquals(it, ParseResult.Unrecognized, ask(it, VoiceLanguage.UK)) }
    }

    @Test fun compoundRunsEveryPartInOrderForEveryJoiner() {
        val plOn = commandsOf("włącz klimatyzację", VoiceLanguage.PL)
        val plRoof = commandsOf("otwórz szyberdach", VoiceLanguage.PL)
        assertTrue(plOn.isNotEmpty() && plRoof.isNotEmpty() && plOn != plRoof)
        for (joiner in listOf("i", "oraz", "a także")) {
            assertEquals(joiner, plOn + plRoof, commandsOf("włącz klimatyzację $joiner otwórz szyberdach", VoiceLanguage.PL))
            assertEquals(joiner, plRoof + plOn, commandsOf("otwórz szyberdach $joiner włącz klimatyzację", VoiceLanguage.PL))
        }
        val ukOn = commandsOf("увімкни кондиціонер", VoiceLanguage.UK)
        val ukRoof = commandsOf("відкрий люк", VoiceLanguage.UK)
        assertTrue(ukOn.isNotEmpty() && ukRoof.isNotEmpty() && ukOn != ukRoof)
        for (joiner in listOf("і", "та", "а також")) {
            assertEquals(joiner, ukOn + ukRoof, commandsOf("увімкни кондиціонер $joiner відкрий люк", VoiceLanguage.UK))
            assertEquals(joiner, ukRoof + ukOn, commandsOf("відкрий люк $joiner увімкни кондиціонер", VoiceLanguage.UK))
        }
        assertEquals(ParseResult.Unrecognized, ask("włącz klimatyzację i", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, ask("увімкни кондиціонер та", VoiceLanguage.UK))
        assertEquals(ParseResult.Unrecognized, ask("włącz klimatyzację i otwórz szyberdach", VoiceLanguage.UK))
    }

    @Test fun feminineNumeralsAndPercentSign() {
        assertEquals(ParseResult.Volume("22"), ask("Ustaw głośność na dwadzieścia dwie", VoiceLanguage.PL))
        assertEquals(ParseResult.Volume("22"), ask("Встанови гучність на двадцять дві", VoiceLanguage.UK))
        assertEquals(ParseResult.Volume("25"), ask("Ustaw głośność na 25%", VoiceLanguage.PL))
        assertEquals(ParseResult.Command("设置温度22"), ask("ustaw temperaturę na dwadzieścia dwa stopnie", VoiceLanguage.PL))
        assertEquals(ParseResult.Volume("0"), ask("Ustaw głośność na zero", VoiceLanguage.PL))
        assertEquals(ParseResult.Volume("100"), ask("Ustaw głośność na sto procent", VoiceLanguage.PL))
    }

    @Test fun remainingDistanceIsNotTheRangeQuestion() {
        assertEquals(ParseResult.Unrecognized, ask("ile kilometrów zostało", VoiceLanguage.PL))
        listOf("скільки залишилося кілометрів", "скільки кілометрів залишилося").forEach {
            assertEquals(it, ParseResult.Unrecognized, ask(it, VoiceLanguage.UK))
        }
    }

    private class Phrase(val ru: String, val pl: String, val uk: String)

    private fun assertMatchesRu(phrase: Phrase): ParseResult {
        val canon = ask(phrase.ru, VoiceLanguage.RU)
        assertTrue(phrase.ru, canon != ParseResult.Unrecognized)
        assertEquals(phrase.pl, canon, ask(phrase.pl, VoiceLanguage.PL))
        assertEquals(phrase.uk, canon, ask(phrase.uk, VoiceLanguage.UK))
        return canon
    }

    @Test fun `new feeling phrases only change the temperature and never open a window`() {
        for (text in listOf("jest za zimno", "tu jest za gorąco", "zbyt zimno mi", "zimno tutaj", "gorąco w aucie", "ale upał", "ale ziąb")) {
            assertTrue(text, NluParser.parse(text, VoiceLanguage.PL) is ParseResult.RelativeTemp)
            assertTrue(text, NluParser.parse(text, VoiceLanguage.PL, fuzzy = true) is ParseResult.RelativeTemp)
        }
        for (text in listOf("тут занадто холодно", "мені надто холодно", "в салоні занадто жарко", "жарко тут", "оце холоднеча", "яка спека")) {
            assertTrue(text, NluParser.parse(text, VoiceLanguage.UK) is ParseResult.RelativeTemp)
            assertTrue(text, NluParser.parse(text, VoiceLanguage.UK, fuzzy = true) is ParseResult.RelativeTemp)
        }
    }

    @Test fun `open everything and the bare door never run in any wording or filler`() {
        for (text in listOf("otwórz wszystko", "otwórz wszystko już", "ej otwórz wszystko", "zamknij drzwi", "ej zamknij drzwi", "otwórz drzwi")) {
            assertEquals(text, ParseResult.Unrecognized, NluParser.parse(text, VoiceLanguage.PL, fuzzy = true))
        }
        for (text in listOf("відкрий все", "відкрий усе", "не відкривай все", "закрий двері", "швидко закрий двері")) {
            assertEquals(text, ParseResult.Unrecognized, NluParser.parse(text, VoiceLanguage.UK, fuzzy = true))
        }
    }

    private val oppositePairs = listOf(
        Phrase("открой окно водителя", "otwórz okno kierowcy", "відкрий вікно водія") to
            Phrase("закрой окно водителя", "zamknij okno kierowcy", "закрий вікно водія"),
        Phrase("открой окно пассажира", "otwórz okno pasażera", "відкрий вікно пасажира") to
            Phrase("закрой окно пассажира", "zamknij okno pasażera", "закрий вікно пасажира"),
        Phrase("открой заднее левое окно", "otwórz tylne lewe okno", "відкрий заднє ліве вікно") to
            Phrase("закрой заднее левое окно", "zamknij tylne lewe okno", "закрий заднє ліве вікно"),
        Phrase("открой заднее правое окно", "otwórz tylne prawe okno", "відкрий заднє праве вікно") to
            Phrase("закрой заднее правое окно", "zamknij tylne prawe okno", "закрий заднє праве вікно"),
        Phrase("открой все окна", "otwórz wszystkie okna", "відкрий всі вікна") to
            Phrase("закрой все окна", "zamknij wszystkie okna", "закрий всі вікна"),
        Phrase("открой люк", "otwórz szyberdach", "відкрий люк") to
            Phrase("закрой люк", "zamknij szyberdach", "закрий люк"),
        Phrase("заблокируй машину", "zablokuj auto", "заблокуй авто") to
            Phrase("разблокируй машину", "odblokuj auto", "розблокуй авто"),
        Phrase("открой багажник", "otwórz bagażnik", "відкрий багажник") to
            Phrase("закрой багажник", "zamknij bagażnik", "закрий багажник"),
        Phrase("открой передний багажник", "otwórz przedni bagażnik", "відкрий передній багажник") to
            Phrase("закрой передний багажник", "zamknij przedni bagażnik", "закрий передній багажник"),
        Phrase("включи кондиционер", "włącz klimatyzację", "увімкни кондиціонер") to
            Phrase("выключи кондиционер", "wyłącz klimatyzację", "вимкни кондиціонер"),
        Phrase("включи подогрев сиденья водителя", "włącz ogrzewanie fotela kierowcy", "увімкни підігрів сидіння водія") to
            Phrase("выключи подогрев сиденья водителя", "wyłącz ogrzewanie fotela kierowcy", "вимкни підігрів сидіння водія"),
        Phrase("включи подогрев сиденья пассажира", "włącz ogrzewanie fotela pasażera", "увімкни підігрів сидіння пасажира") to
            Phrase("выключи подогрев сиденья пассажира", "wyłącz ogrzewanie fotela pasażera", "вимкни підігрів сидіння пасажира"),
        Phrase("включи подогрев руля", "włącz ogrzewanie kierownicy", "увімкни підігрів керма") to
            Phrase("выключи подогрев руля", "wyłącz ogrzewanie kierownicy", "вимкни підігрів керма"),
    )

    @Test fun directionsAndOppositesMatchTheRussianCanon() {
        for ((a, b) in oppositePairs) {
            val ra = assertMatchesRu(a)
            val rb = assertMatchesRu(b)
            assertTrue("${a.ru} vs ${b.ru}", ra != rb)
            assertTrue(ask(a.pl, VoiceLanguage.PL) != ask(b.pl, VoiceLanguage.PL))
            assertTrue(ask(a.uk, VoiceLanguage.UK) != ask(b.uk, VoiceLanguage.UK))
        }
    }

    @Test fun everyDirectionOfTheSameVerbIsADifferentOutput() {
        val windows = oppositePairs.take(5)
        for (side in listOf(0, 1)) {
            for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
                val results = windows.map { pair ->
                    val p = if (side == 0) pair.first else pair.second
                    ask(if (language == VoiceLanguage.PL) p.pl else p.uk, language)
                }
                assertEquals("$language side=$side", results.size, results.toSet().size)
            }
        }
    }

    @Test fun ukrainianTrunkLidIsTheRearTrunk() {
        assertEquals(ask("відкрий багажник", VoiceLanguage.UK), ask("відкрий кришку багажника", VoiceLanguage.UK))
        assertEquals(ask("закрий багажник", VoiceLanguage.UK), ask("закрий кришку багажника", VoiceLanguage.UK))
        assertEquals(ask("відкрити багажник", VoiceLanguage.UK) , ask("відкрий кришку багажника", VoiceLanguage.UK))
        assertTrue(ask("відкрий кришку багажника", VoiceLanguage.UK) != ask("відкрий передній багажник", VoiceLanguage.UK))
        assertEquals(ask("відкрий багажник", VoiceLanguage.UK), assertMatchesRu(Phrase("открой багажник", "otwórz bagażnik", "відкрий кришку багажника")))
    }

    @Test fun selfTestPhrasesMatchTheirDictionary() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val result = TestDictionaries.of(pack).match(pack.words(pack.selfTestPhrase))
            assertNotNull(pack.name, result)
            assertTrue(pack.name, result != ParseResult.Unrecognized)
        }
    }

    // --- detectLocalLanguage: the script of the utterance decides, the setting breaks a tie ---

    private fun lang(text: String, default: VoiceLanguage) = detectLocalLanguage(text, default)

    @Test fun latinScriptIsPolishAndCyrillicScriptIsUkrainianWhateverTheSetting() {
        for (default in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            assertEquals(default.name, VoiceLanguage.PL, lang("Ile mam procent baterii", default))
            assertEquals(default.name, VoiceLanguage.UK, lang("який заряд батареї", default))
            assertEquals(default.name, VoiceLanguage.PL, lang("zażółć gęślą jaźń", default))
            assertEquals(default.name, VoiceLanguage.UK, lang("їжак є ґанок", default))
        }
    }

    @Test fun theScriptWithMoreLettersWinsInAMixedUtterance() {
        assertEquals(VoiceLanguage.UK, lang("відкрий window", VoiceLanguage.PL))
        assertEquals(VoiceLanguage.PL, lang("otwórz вікно", VoiceLanguage.UK))
        assertEquals(VoiceLanguage.UK, lang("ustaw температуру на 22", VoiceLanguage.PL))
    }

    @Test fun aTieOrNoLettersKeepsTheSettingLanguage() {
        for (default in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            assertEquals(default, lang("ab вг", default))
            assertEquals(default, lang("22", default))
            assertEquals(default, lang("", default))
            assertEquals(default, lang("   ", default))
            assertEquals(default, lang("?! 2,5 %", default))
            assertEquals(default, lang("αβγ", default))
        }
    }

    @Test fun everyNonLocalSettingKeepsItsLanguageForAnyText() {
        val texts = listOf("open the window", "відкрий вікно", "otwórz okno", "", "123", "ab вг")
        for (default in VoiceLanguage.entries.filter { !it.localOnly }) {
            texts.forEach { assertEquals("$default $it", default, lang(it, default)) }
        }
    }

    @Test fun russianOnlyLettersCountAsCyrillicAndCaseDoesNotMatter() {
        assertEquals(VoiceLanguage.UK, lang("ы э ъ", VoiceLanguage.PL))
        assertEquals(VoiceLanguage.UK, lang("объём", VoiceLanguage.PL))
        assertEquals(VoiceLanguage.UK, lang("ЯКИЙ ЗАРЯД", VoiceLanguage.PL))
        assertEquals(VoiceLanguage.PL, lang("JAKI ZARYAD", VoiceLanguage.UK))
        assertEquals(VoiceLanguage.PL, lang("ŁÓDŹ", VoiceLanguage.UK))
        assertEquals(VoiceLanguage.PL, lang("a1", VoiceLanguage.UK))
    }
}

private fun outputs(dictionary: VoiceDictionary): Set<String> {
    val out = HashSet<String>()
    dictionary.phrases().forEach { (_, r) ->
        when (r) {
            is ParseResult.Command -> r.commands.forEach { out.add("cmd:$it") }
            is ParseResult.RelativeTemp -> out.add("temp:${r.sign}")
            is ParseResult.Volume -> out.add("vol:${r.payload}")
            is ParseResult.Navigate -> out.add("nav:${r.shortcut}:${r.go}")
            is ParseResult.Ask -> out.add("ask:${r.question}")
            ParseResult.OpenNavigator -> out.add("openNavigator")
            ParseResult.Music -> out.add("music")
            is ParseResult.Media -> out.add("media:${r.key}")
            is ParseResult.NavigateSearch, is ParseResult.PlayMusic, is ParseResult.YouTube -> out.add("tail:${r::class.simpleName}")
            is ParseResult.AppLaunch, is ParseResult.AppInstall -> out.add("app:${r::class.simpleName}")
            is ParseResult.Unsupported -> out.add("unsupported:${r.id}")
            is ParseResult.AppAction -> out.add("action:${r.action.kind}:${r.action.payload}")
            ParseResult.Help -> out.add("help")
            is ParseResult.Choice -> out.add("choice:" + r.options.joinToString("|") { it.commands.joinToString("+") })
            ParseResult.Unrecognized -> out.add("unrecognized")
        }
    }
    return out
}

private object Parity {
    val ru: Set<String> by lazy { outputs(VoiceDictionary.load(VoiceLangPack.RU)) }
    val pl: Set<String> by lazy { outputs(TestDictionaries.pl) }
    val uk: Set<String> by lazy { outputs(TestDictionaries.uk) }
}
