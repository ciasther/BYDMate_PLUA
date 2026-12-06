package com.bydmate.app.voice

import com.bydmate.app.data.remote.diParsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalVoicePlUkTest {
    @Test fun allLocalDictionaryEntriesAreUnambiguousAndDispatchable() {
        val knownCommands = VoiceCatalog.ALL.flatMap { spec ->
            val range = spec.value
            if (range == null) listOf(spec.command(null))
            else (range.min..range.max).map { spec.command(it) }
        }.toSet()
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val dictionary = VoiceDictionary.load(pack)
            assertEquals(emptyList<String>(), dictionary.conflicts())
            val questions = mutableSetOf<VehicleQuestion>()
            dictionary.phrases().forEach { (phrase, result) ->
                assertEquals(phrase, result, dictionary.match(pack.words(phrase)))
                if (result is ParseResult.Command) {
                    result.commands.forEach { command ->
                        org.junit.Assert.assertTrue(command, command in knownCommands)
                    }
                }
                if (result is ParseResult.Ask) questions.add(result.question)
            }
            assertEquals(VehicleQuestion.entries.toSet(), questions)
        }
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
        assertEquals(ParseResult.Navigate("home"), NluParser.parse("Їдь додому", VoiceLanguage.UK))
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
}
