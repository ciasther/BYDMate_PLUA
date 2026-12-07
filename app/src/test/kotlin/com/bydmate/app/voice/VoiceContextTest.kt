package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceContextTest {

    private var now = 1_000_000L
    private val context = VoiceContext { now }
    private val pl = VoiceLangPack.PL
    private val uk = VoiceLangPack.UK

    private fun words(text: String, pack: VoiceLangPack) = pack.words(text)

    @Test fun `a remembered step repeats for every repeat word of its language`() {
        context.remember(VoiceContext.Step.Temp(1))
        for (text in listOf("jeszcze", "jeszcze trochę", "bardziej", "jeszcze raz", "Jeszcze!")) {
            assertEquals(text, VoiceContext.Step.Temp(1), context.repeatStep(words(text, pl), pl))
        }
        for (text in listOf("ще", "ще трохи", "ще раз")) {
            assertEquals(text, VoiceContext.Step.Temp(1), context.repeatStep(words(text, uk), uk))
        }
    }

    @Test fun `a repeat word of the other language or another phrase repeats nothing`() {
        context.remember(VoiceContext.Step.Temp(1))
        assertNull(context.repeatStep(words("ще", uk), pl))
        assertNull(context.repeatStep(words("jeszcze", pl), uk))
        assertNull(context.repeatStep(words("jeszcze raz dwa", pl), pl))
        assertNull(context.repeatStep(words("nie jeszcze", pl), pl))
        assertNull(context.repeatStep(emptyList(), pl))
    }

    @Test fun `nothing remembered repeats nothing`() {
        assertNull(context.repeatStep(words("jeszcze", pl), pl))
    }

    @Test fun `the step keeps its sign or payload`() {
        context.remember(VoiceContext.Step.Temp(-1))
        assertEquals(VoiceContext.Step.Temp(-1), context.repeatStep(words("jeszcze", pl), pl))
        context.remember(VoiceContext.Step.Volume("+1"))
        assertEquals(VoiceContext.Step.Volume("+1"), context.repeatStep(words("jeszcze", pl), pl))
    }

    @Test fun `the step lives 30 seconds inclusive and then is gone`() {
        context.remember(VoiceContext.Step.Temp(1))
        now += 30_000L
        assertEquals(VoiceContext.Step.Temp(1), context.repeatStep(words("jeszcze", pl), pl))
        now += 1L
        assertNull(context.repeatStep(words("jeszcze", pl), pl))
    }

    @Test fun `a new step restarts the clock`() {
        context.remember(VoiceContext.Step.Temp(1))
        now += 20_000L
        context.remember(VoiceContext.Step.Temp(1))
        now += 20_000L
        assertEquals(VoiceContext.Step.Temp(1), context.repeatStep(words("jeszcze", pl), pl))
    }

    @Test fun `clear forgets the step`() {
        context.remember(VoiceContext.Step.Temp(1))
        context.clear()
        assertNull(context.repeatStep(words("jeszcze", pl), pl))
    }

    @Test fun `a clock that moves back does not extend nor break the step`() {
        context.remember(VoiceContext.Step.Temp(1))
        now -= 5_000L
        assertEquals(VoiceContext.Step.Temp(1), context.repeatStep(words("jeszcze", pl), pl))
    }

    @Test fun `other packs never repeat`() {
        context.remember(VoiceContext.Step.Temp(1))
        for (pack in listOf(VoiceLangPack.RU, VoiceLangPack.EN, VoiceLangPack.ES)) {
            assertNull(pack.name, context.repeatStep(listOf("jeszcze"), pack))
            assertNull(pack.name, context.repeatStep(listOf("ще"), pack))
        }
    }

    // --- the missing number ---

    @Test fun `ustaw temperature without a number asks for the temperature`() {
        for (text in listOf("ustaw temperaturę", "ustawić temperaturę", "zmień temperaturę", "ustaw temperaturę klimatyzacji")) {
            assertEquals(text, NumberSlot.TEMP, VoiceContext.missingNumber(words(text, pl), pl))
        }
        for (text in listOf("встанови температуру", "постав температуру", "зміни температуру клімату")) {
            assertEquals(text, NumberSlot.TEMP, VoiceContext.missingNumber(words(text, uk), uk))
        }
    }

    @Test fun `ustaw fan without a number asks for the fan level`() {
        for (text in listOf("ustaw siłę nawiewu", "ustaw wentylator", "ustaw prędkość wentylatora")) {
            assertEquals(text, NumberSlot.FAN, VoiceContext.missingNumber(words(text, pl), pl))
        }
        for (text in listOf("встанови вентилятор", "постав швидкість обдуву")) {
            assertEquals(text, NumberSlot.FAN, VoiceContext.missingNumber(words(text, uk), uk))
        }
    }

    @Test fun `a phrase with a number or something else asks nothing`() {
        assertNull(VoiceContext.missingNumber(words("ustaw temperaturę na 22", pl), pl))
        assertNull(VoiceContext.missingNumber(words("ustaw temperaturę i wentylator", pl), pl))
        assertNull(VoiceContext.missingNumber(words("nie ustawiaj temperatury", pl), pl))
        assertNull(VoiceContext.missingNumber(emptyList(), pl))
        assertNull(VoiceContext.missingNumber(words("встанови температуру", uk), pl))
        for (pack in listOf(VoiceLangPack.RU, VoiceLangPack.EN, VoiceLangPack.ES)) {
            assertNull(VoiceContext.missingNumber(listOf("ustaw", "temperaturę"), pack))
        }
    }

    // --- the answer ---

    @Test fun `the answer is one number inside the range of the slot`() {
        assertEquals(22, VoiceContext.answerNumber(words("22", pl), NumberSlot.TEMP))
        assertEquals(22, VoiceContext.answerNumber(words("dwadzieścia dwa", pl), NumberSlot.TEMP))
        assertEquals(22, VoiceContext.answerNumber(words("двадцять два", uk), NumberSlot.TEMP))
        assertEquals(16, VoiceContext.answerNumber(listOf("16"), NumberSlot.TEMP))
        assertEquals(33, VoiceContext.answerNumber(listOf("33"), NumberSlot.TEMP))
        assertEquals(1, VoiceContext.answerNumber(listOf("1"), NumberSlot.FAN))
        assertEquals(7, VoiceContext.answerNumber(listOf("7"), NumberSlot.FAN))
    }

    @Test fun `a number outside the range, a word or several words is no answer`() {
        for (bad in listOf("15", "34", "0", "99", "1000", "-5", "tak")) {
            assertNull(bad, VoiceContext.answerNumber(listOf(bad), NumberSlot.TEMP))
        }
        assertNull(VoiceContext.answerNumber(listOf("8"), NumberSlot.FAN))
        assertNull(VoiceContext.answerNumber(listOf("0"), NumberSlot.FAN))
        assertNull(VoiceContext.answerNumber(listOf("22", "5"), NumberSlot.TEMP))
        assertNull(VoiceContext.answerNumber(listOf("22", "stopnie"), NumberSlot.TEMP))
        assertNull(VoiceContext.answerNumber(emptyList(), NumberSlot.TEMP))
    }

    @Test fun `the answer command is the slot command`() {
        assertEquals("设置温度22", NumberSlot.TEMP.command(22))
        assertEquals("风量5", NumberSlot.FAN.command(5))
    }

    // --- answerChoice ---

    private val lights = listOf(
        ChoiceOption(listOf("w kabinie", "kabina"), listOf("打开车内灯")),
        ChoiceOption(listOf("ambientowe"), listOf("氛围灯打开")),
        ChoiceOption(listOf("dzienne", "drl"), listOf("打开日行灯")),
    )

    private fun answer(text: String) = VoiceContext.answerChoice(words(text, pl), lights, pl)

    @Test fun `an answer names the option by any of its labels, alone or inside a phrase`() {
        assertEquals(lights[1], answer("ambientowe"))
        assertEquals(lights[0], answer("w kabinie"))
        assertEquals(lights[0], answer("kabina"))
        assertEquals(lights[2], answer("drl"))
        assertEquals(lights[2], answer("poproszę dzienne"))
        assertEquals(lights[1], answer("Ambientowe!"))
    }

    @Test fun `an answer naming no option or several is no answer`() {
        assertNull(answer("klimatyzacja"))
        assertNull(answer(""))
        assertNull(answer("ambientowe i dzienne"))
        assertNull(answer("kabina drl"))
        assertNull(answer("w kabin"))
    }

    @Test fun `a label is matched as whole words and Ukrainian labels need the Ukrainian pack`() {
        assertNull(answer("ambientowego"))
        val options = listOf(ChoiceOption(listOf("передню"), listOf("主驾打开100")), ChoiceOption(listOf("задню"), listOf("后左打开100")))
        assertEquals(options[1], VoiceContext.answerChoice(words("задню", uk), options, uk))
        assertNull(VoiceContext.answerChoice(words("tylną", pl), options, pl))
    }
}
