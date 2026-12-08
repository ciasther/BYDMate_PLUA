package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL_TRIP: List<Pair<String, VehicleQuestion>> = listOf(
    "ile przejechałem w ostatniej podróży" to VehicleQuestion.LAST_TRIP_DISTANCE,
    "ile przejechałam w ostatniej trasie" to VehicleQuestion.LAST_TRIP_DISTANCE,
    "ile kilometrów miała ostatnia trasa" to VehicleQuestion.LAST_TRIP_DISTANCE,
    "jaki był dystans ostatniej podróży" to VehicleQuestion.LAST_TRIP_DISTANCE,
    "jakie było zużycie w ostatniej podróży" to VehicleQuestion.LAST_TRIP_CONSUMPTION,
    "ile prądu zużyła ostatnia trasa" to VehicleQuestion.LAST_TRIP_CONSUMPTION,
    "ile zużyłem w ostatniej trasie" to VehicleQuestion.LAST_TRIP_CONSUMPTION,
    "podsumuj ostatnią podróż" to VehicleQuestion.LAST_TRIP_SUMMARY,
    "jak wyglądała ostatnia trasa" to VehicleQuestion.LAST_TRIP_SUMMARY,
    "podsumowanie ostatniej podróży" to VehicleQuestion.LAST_TRIP_SUMMARY,
)

private val UK_TRIP: List<Pair<String, VehicleQuestion>> = listOf(
    "скільки я проїхав в останній поїздці" to VehicleQuestion.LAST_TRIP_DISTANCE,
    "яка дистанція останньої поїздки" to VehicleQuestion.LAST_TRIP_DISTANCE,
    "скільки кілометрів становила остання поїздка" to VehicleQuestion.LAST_TRIP_DISTANCE,
    "яка була витрата в останній поїздці" to VehicleQuestion.LAST_TRIP_CONSUMPTION,
    "скільки енергії витратила остання поїздка" to VehicleQuestion.LAST_TRIP_CONSUMPTION,
    "підсумуй останню поїздку" to VehicleQuestion.LAST_TRIP_SUMMARY,
    "як пройшла остання поїздка" to VehicleQuestion.LAST_TRIP_SUMMARY,
)

class LocalVoiceTripPhrasesTest {

    private fun nlu(text: String, pack: VoiceLangPack): ParseResult =
        NluParser.parse(text, TestDictionaries.of(pack), pack, false)

    @Test fun `Polish trip phrases ask the right question`() {
        for ((phrase, q) in PL_TRIP) assertEquals(phrase, ParseResult.Ask(q), nlu(phrase, VoiceLangPack.PL))
    }

    @Test fun `Ukrainian trip phrases ask the right question`() {
        for ((phrase, q) in UK_TRIP) assertEquals(phrase, ParseResult.Ask(q), nlu(phrase, VoiceLangPack.UK))
    }

    @Test fun `trip phrases do not take over mileage, range and charge questions`() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        assertEquals(ParseResult.Ask(VehicleQuestion.MILEAGE), nlu("jaki jest przebieg", pl))
        assertEquals(ParseResult.Ask(VehicleQuestion.RANGE), nlu("jaki mam zasięg", pl))
        assertEquals(ParseResult.Ask(VehicleQuestion.RANGE), nlu("ile kilometrów mogę przejechać", pl))
        assertEquals(ParseResult.Ask(VehicleQuestion.SOC), nlu("ile mam procent baterii", pl))
        assertEquals(ParseResult.Ask(VehicleQuestion.MILEAGE), nlu("який пробіг", uk))
        assertEquals(ParseResult.Ask(VehicleQuestion.RANGE), nlu("який запас ходу", uk))
        assertEquals(ParseResult.Ask(VehicleQuestion.SOC), nlu("який заряд батареї", uk))
    }

    @Test fun `how many kilometres are left is not a trip question`() {
        val isTrip = { r: ParseResult -> (r as? ParseResult.Ask)?.question?.isTrip == true }
        assertFalse(isTrip(nlu("ile kilometrów zostało", VoiceLangPack.PL)))
        assertFalse(isTrip(nlu("скільки кілометрів залишилось", VoiceLangPack.UK)))
    }

    @Test fun `a trip phrase never joins a compound and never runs a command`() {
        for (text in listOf("włącz klimatyzację i podsumuj ostatnią podróż", "podsumuj ostatnią trasę i jaki jest przebieg")) {
            assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.PL))
        }
        assertEquals(ParseResult.Unrecognized, nlu("увімкни кондиціонер і підсумуй останню поїздку", VoiceLangPack.UK))
    }

    @Test fun `a trip phrase with an extra word or a negation is not a trip question`() {
        assertFalse(nlu("nie podsumowuj ostatniej podróży", VoiceLangPack.PL) is ParseResult.Ask)
        assertFalse(nlu("podsumuj ostatnią podróż rowerem", VoiceLangPack.PL) is ParseResult.Ask)
        assertFalse(nlu("не підсумовуй останню поїздку", VoiceLangPack.UK) is ParseResult.Ask)
    }

    @Test fun `trip questions are asked only by Polish and Ukrainian`() {
        val trips = VehicleQuestion.entries.filter { it.isTrip }.toSet()
        assertEquals(3, trips.size)
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val asked = TestDictionaries.of(pack).phrases().mapNotNull { (it.second as? ParseResult.Ask)?.question }.toSet()
            assertTrue(pack.name, asked.containsAll(trips))
        }
        for (pack in listOf(VoiceLangPack.RU, VoiceLangPack.EN, VoiceLangPack.ES)) {
            val asked = VoiceDictionary.load(pack).phrases().mapNotNull { (it.second as? ParseResult.Ask)?.question }.toSet()
            assertTrue(pack.name, asked.none { it.isTrip })
        }
    }
}
