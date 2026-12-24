package com.bydmate.app.data.automation

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechPlaceholdersTest {

    private val closed = diParsData(
        soc = 45, speed = 52, exteriorTemp = -1, insideTemp = 22,
        windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0, sunroof = 0,
    )

    private fun fill(text: String, data: DiParsData? = closed, rangeKm: Double? = 212.4, uk: Boolean = false) =
        SpeechPlaceholders.fill(text, SpeechReadings(data, rangeKm, "07:05"), if (uk) VoiceLanguage.UK else VoiceLanguage.PL)

    private fun said(text: String) = FilledSpeech(text, missing = false)

    @Test fun `every reading is spoken with its unit in Polish`() {
        assertEquals(
            said("Bateria 45 procent, zasięg 212 kilometrów, na dworze minus 1 stopień, w aucie 22 stopnie, " +
                "jedziesz 52 kilometry na godzinę, jest 07:05."),
            fill("Bateria {bateria}, zasięg {zasięg}, na dworze {temperatura}, w aucie {temperatura_w_aucie}, " +
                "jedziesz {prędkość}, jest {godzina}."),
        )
    }

    @Test fun `every reading is spoken with its unit in Ukrainian`() {
        assertEquals(
            said("Батарея 45 відсотків, запас 212 кілометрів, надворі мінус 1 градус, в авто 22 градуси, " +
                "швидкість 52 кілометри на годину, зараз 07:05."),
            fill("Батарея {батарея}, запас {запас}, надворі {температура}, в авто {температура_в_авто}, " +
                "швидкість {швидкість}, зараз {година}.", uk = true),
        )
    }

    @Test fun `the noun follows the number`() {
        val km = mapOf(1 to "kilometr", 2 to "kilometry", 5 to "kilometrów", 12 to "kilometrów", 21 to "kilometrów", 24 to "kilometry")
        for ((n, noun) in km) assertEquals(said("$n $noun"), fill("{zasięg}", rangeKm = n.toDouble()))
        val uk = mapOf(1 to "відсоток", 2 to "відсотки", 11 to "відсотків", 21 to "відсоток", 100 to "відсотків")
        for ((n, noun) in uk) assertEquals(said("$n $noun"), fill("{батарея}", diParsData(soc = n), uk = true))
        assertEquals(said("0 stopni"), fill("{temperatura}", diParsData(exteriorTemp = 0)))
    }

    @Test fun `a marker works by either name in any case, the units follow the language of the speech`() {
        assertEquals(said("45 відсотків"), fill("{Bateria}", uk = true))
        assertEquals(said("45 procent"), fill("{БАТАРЕЯ}"))
    }

    @Test fun `an unknown marker and plain text stay as written`() {
        assertEquals(said("Uwaga {pogoda}, 45 procent"), fill("Uwaga {pogoda}, {bateria}"))
        assertEquals(said("Zwolnij."), fill("Zwolnij.", data = null, rangeKm = null))
    }

    @Test fun `open windows are named, the sunroof among them`() {
        val open = closed.copy(windowFL = 100, windowRR = 5, sunroof = 30)
        assertEquals(said("Otwarte: okno kierowcy, prawe tylne okno, szyberdach."), fill("Otwarte: {okna}.", open))
        assertEquals(said("Відкрито: вікно водія, праве заднє вікно, люк."), fill("Відкрито: {вікна}.", open, uk = true))
    }

    @Test fun `with every window closed its sentence is left out and nothing is missing`() {
        assertEquals(said("Dobranoc."), fill("Otwarte: {okna}. Dobranoc."))
        assertEquals(said(""), fill("Otwarte: {okna}."))
    }

    @Test fun `a window that does not report is not taken for closed`() {
        assertEquals(FilledSpeech("", missing = true), fill("Otwarte: {okna}.", closed.copy(windowRL = null)))
        assertEquals("an open one is still named", said("okno pasażera"), fill("{okna}", closed.copy(windowRL = null, windowFR = 10)))
    }

    @Test fun `a sentence without its reading is left out, the others are said`() {
        assertEquals(
            FilledSpeech("Dzień dobry! Jest 07:05.", missing = true),
            fill("Dzień dobry! Bateria {bateria}, zasięg {zasięg}. Jest {godzina}.", closed.copy(soc = null)),
        )
        assertEquals(FilledSpeech("", missing = true), fill("Bateria {bateria}.", data = null, rangeKm = null))
    }

    @Test fun `a battery of 0 or above 100 is no reading and is never said`() {
        for (soc in listOf(-1, 0, 101)) {
            assertEquals("$soc", FilledSpeech("Dzień dobry!", missing = true), fill("Dzień dobry! Bateria {bateria}.", closed.copy(soc = soc)))
            assertEquals("$soc", FilledSpeech("Вітаю!", missing = true), fill("Вітаю! Батарея {батарея}.", closed.copy(soc = soc), uk = true))
        }
        assertEquals(said("1 procent"), fill("{bateria}", closed.copy(soc = 1)))
        assertEquals(said("100 procent"), fill("{bateria}", closed.copy(soc = 100)))
    }
}
