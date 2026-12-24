package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Replies to "how many?" and "which one?"; yes and no are in [LocalVoiceMediaQuestionsTest]. */
class VoiceContextTest {

    private val pl = VoiceLanguage.PL
    private val uk = VoiceLanguage.UK

    // --- a number ---

    private fun number(text: String, slot: NumberSlot, language: VoiceLanguage = pl) = VoiceContext.answerNumber(text, slot, language)

    private fun assertNumber(n: Int, slot: NumberSlot, language: VoiceLanguage, vararg texts: String) {
        for (text in texts) assertEquals("$language: $text", NumberAnswer.Value(n), number(text, slot, language))
    }

    @Test fun `the answer is one number inside the range of the slot, both borders included`() {
        assertNumber(22, NumberSlot.TEMP, pl, "22", "dwadzieścia dwa", "22 stopnie", "na dwadzieścia dwa", "ustaw 22")
        assertNumber(22, NumberSlot.TEMP, uk, "22", "двадцять два", "22 градуси")
        assertNumber(16, NumberSlot.TEMP, pl, "16")
        assertNumber(33, NumberSlot.TEMP, pl, "33")
        assertNumber(1, NumberSlot.FAN, pl, "1")
        assertNumber(7, NumberSlot.FAN, pl, "7")
    }

    @Test fun `half a degree rounds up`() {
        assertNumber(23, NumberSlot.TEMP, pl, "dwadzieścia dwa i pół")
        assertNumber(23, NumberSlot.TEMP, uk, "двадцять два з половиною")
    }

    @Test fun `the most and the least are the ends of the range`() {
        assertNumber(33, NumberSlot.TEMP, pl, "na maksa")
        assertNumber(7, NumberSlot.FAN, uk, "на максимум")
        assertNumber(1, NumberSlot.FAN, pl, "minimum")
    }

    @Test fun `a number the car cannot be set to is told apart from no number`() {
        for (text in listOf("15", "34", "0", "99", "minus dwadzieścia")) {
            assertEquals(text, NumberAnswer.OutOfRange, number(text, NumberSlot.TEMP))
        }
        for (text in listOf("8", "0")) assertEquals(text, NumberAnswer.OutOfRange, number(text, NumberSlot.FAN))
        for (text in listOf("", "tak", "22 5", "o dwa stopnie", "50 procent", "otwórz okno")) {
            assertEquals(text, NumberAnswer.None, number(text, NumberSlot.TEMP))
        }
    }

    @Test fun `the answer may come in the other of the two languages`() {
        assertNumber(22, NumberSlot.TEMP, pl, "двадцять два")
        assertNumber(22, NumberSlot.TEMP, uk, "dwadzieścia dwa")
    }

    @Test fun `the answer command is the slot command`() {
        assertEquals("设置温度22", NumberSlot.TEMP.command(22))
        assertEquals("风量5", NumberSlot.FAN.command(5))
    }

    // --- a choice ---

    private val lights = listOf(
        ChoiceOption(listOf("w kabinie", "kabina"), listOf("打开车内灯")),
        ChoiceOption(listOf("ambientowe"), listOf("氛围灯打开")),
        ChoiceOption(listOf("dzienne", "drl"), listOf("打开日行灯")),
    )
    private val windows = listOf(
        ChoiceOption(listOf("okno kierowcy"), listOf("主驾打开100")),
        ChoiceOption(listOf("lewe tylne okno"), listOf("后左打开100")),
    )

    private fun choice(text: String, options: List<ChoiceOption> = lights, language: VoiceLanguage = pl) =
        VoiceContext.answerChoice(text, options, language)

    @Test fun `an option is named by any label, alone, in a phrase or inflected`() {
        assertEquals(lights[1], choice("Ambientowe!"))
        assertEquals(lights[1], choice("ambientowego"))
        assertEquals(lights[0], choice("w kabinie"))
        assertEquals(lights[0], choice("kabina"))
        assertEquals(lights[2], choice("drl"))
        assertEquals(lights[2], choice("poproszę dzienne"))
    }

    @Test fun `an option is counted, the last one too`() {
        assertEquals(lights[0], choice("pierwsze"))
        assertEquals(lights[1], choice("ten drugi"))
        assertEquals(lights[2], choice("trzecie"))
        assertEquals(lights[2], choice("ostatnie"))
        assertEquals(lights[1], choice("другий", language = uk))
        assertNull(windows.let { choice("trzecie", it) })
        assertNull(choice("czwarte"))
    }

    @Test fun `a window is named by its place`() {
        assertEquals(windows[1], choice("tył", windows))
        assertEquals(windows[0], choice("to z przodu", windows))
        assertEquals(windows[1], choice("заднє", windows, uk))
        assertNull("both are on the left", choice("po lewej", windows))
    }

    @Test fun `no option, several of them or a new request is no answer`() {
        for (text in listOf("", "klimatyzacja", "ambientowe i dzienne", "kabina drl", "nie dzienne", "zamknij okno")) {
            assertNull(text, choice(text))
        }
        assertNull(choice("dzienne", emptyList()))
    }
}
