package com.bydmate.app.voice

import io.mockk.coVerify
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * PL/UK context in [VoiceController]: "jeszcze" repeats the last relative temperature step, and
 * "ustaw temperaturę" without a number asks for it and takes one bare number as the answer.
 */
class VoiceControllerLocalContextTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun started(lang: VoiceLanguage = VoiceLanguage.PL): LocalVoiceRig =
        LocalVoiceRig(lang).also { rigs += it; it.start() }

    private fun LocalVoiceRig.questionsAsked(question: String) = spoken.count { it.first == question }

    @Test fun `jeszcze repeats the temperature step once more`() {
        val r = started()
        r.say("cieplej")
        r.say("jeszcze")

        assertEquals(listOf("设置温度23", "设置温度23"), r.dispatched)
    }

    @Test fun `jeszcze repeats a cooler step with its sign`() {
        val r = started()
        r.say("zimniej")
        r.say("jeszcze")

        assertEquals(listOf("设置温度21", "设置温度21"), r.dispatched)
    }

    @Test fun `Ukrainian ще repeats the temperature step`() {
        val r = started(VoiceLanguage.UK)
        r.say("тепліше")
        r.say("ще")

        assertEquals(listOf("设置温度23", "设置温度23"), r.dispatched)
    }

    @Test fun `jeszcze after a command that is not a step never goes back to an earlier step`() {
        val r = started()
        r.say("cieplej")
        r.say("włącz klimatyzację")
        r.say("jeszcze")

        assertEquals(setOf("自动空调"), r.dispatched.drop(1).toSet())
        assertFalse(r.dispatched.drop(1).any { it.startsWith("设置温度") })
    }

    @Test fun `jeszcze with nothing before it repeats nothing`() {
        val r = started()
        r.say("jeszcze")

        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `jeszcze after 60 seconds repeats nothing, within 60 it does`() {
        val r = started()
        r.say("cieplej")
        r.now.addAndGet(60_000L)
        r.say("jeszcze")
        assertEquals(2, r.dispatched.size)

        r.now.addAndGet(60_001L)
        r.say("jeszcze")
        assertEquals(2, r.dispatched.size)
    }

    @Test fun `jeszcze goes on in a new session`() {
        val r = started()
        r.say("cieplej")
        r.endSessionBySilence()
        r.start()
        r.say("jeszcze")

        assertEquals(listOf("设置温度23", "设置温度23"), r.dispatched)
    }

    @Test fun `ustaw temperaturę asks and a number answers once`() {
        val r = started()
        r.say("ustaw temperaturę")
        assertEquals(1, r.questionsAsked("Na ile stopni?"))
        assertTrue(r.dispatched.isEmpty())

        r.say("22")
        assertEquals(listOf("设置温度22"), r.dispatched)
        assertNull(r.controller.question.value)
        r.say("tak")
        assertEquals(listOf("设置温度22"), r.dispatched)
    }

    @Test fun `a number in words answers the question`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.say("dwadzieścia dwa")

        assertEquals(listOf("设置温度22"), r.dispatched)
    }

    @Test fun `Ukrainian question and answer`() {
        val r = started(VoiceLanguage.UK)
        r.say("встанови температуру")
        assertEquals(1, r.questionsAsked("На скільки градусів?"))
        r.say("двадцять два")

        assertEquals(listOf("设置温度22"), r.dispatched)
    }

    @Test fun `numbers out of range and yes are not an answer and dispatch nothing`() {
        for (bad in listOf("15", "34", "tak")) {
            val r = started()
            r.say("ustaw temperaturę")
            r.say(bad)
            assertFalse("$bad ${r.dispatched}", r.dispatched.any { it == "设置温度15" || it == "设置温度34" })
            assertTrue("$bad ${r.dispatched}", r.dispatched.isEmpty())
            r.stop()
        }
    }

    @Test fun `a number recorded before the question is not its answer`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.say("22", capturedAtMs = r.now.get() - 1_000L, earlier = true)

        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `another command cancels the question`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.say("włącz klimatyzację")

        assertEquals(listOf("自动空调"), r.dispatched)
        assertNull(r.controller.question.value)
    }

    @Test fun `the question is gone after 30 seconds`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.now.addAndGet(60_000L)
        r.say("22")

        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `the fan question takes 1 to 7 and refuses 8`() {
        val r = started()
        r.say("ustaw siłę nawiewu")
        assertEquals(1, r.questionsAsked("Jaka siła, od 1 do 7?"))
        r.say("8")
        assertTrue(r.dispatched.isEmpty())

        val r2 = started()
        r2.say("ustaw siłę nawiewu")
        r2.say("5")
        assertEquals(listOf("风量5"), r2.dispatched)
    }

    @Test fun `the Ukrainian fan question takes a number`() {
        val r = started(VoiceLanguage.UK)
        r.say("встанови вентилятор")
        assertEquals(1, r.questionsAsked("Яка потужність, від 1 до 7?"))
        r.say("три")

        assertEquals(listOf("风量3"), r.dispatched)
    }

    @Test fun `an answer that is no number is asked about once more, the second one ends the question`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.say("no tak")
        assertEquals("Od 16 do 33 stopni", r.spoken.last().first)
        r.say("kiełbasa")
        assertNull(r.controller.question.value)
        r.say("22")

        assertTrue(r.dispatched.toString(), r.dispatched.isEmpty())
    }

    @Test fun `a courtesy leaves the number question asked again open, a number then answers it`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.say("no tak")
        val asked = requireNotNull(r.controller.question.value)
        r.say("dobra")
        assertEquals(asked.id, r.controller.question.value?.id)
        r.say("22")

        assertEquals(listOf("设置温度22"), r.dispatched)
    }

    @Test fun `a number the car cannot be set to tells the range twice, the third in a row ends the question`() {
        val right = started()
        right.say("ustaw temperaturę")
        for (n in listOf("15", "34")) {
            right.say(n)
            assertEquals("Od 16 do 33 stopni", right.spoken.last().first)
        }
        right.say("22")
        assertEquals(listOf("设置温度22"), right.dispatched)

        val r = started()
        r.say("ustaw temperaturę")
        listOf("15", "34", "50").forEach { r.say(it) }
        assertEquals("Dobrze, zostawiam", r.spoken.last().first)
        assertNull(r.controller.question.value)
        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `another answer or a new question starts the count of wrong numbers over`() {
        val answered = started()
        answered.say("ustaw temperaturę")
        for (said in listOf("15", "34", "no tak", "15", "34")) {
            answered.say(said)
            assertEquals(said, "Od 16 do 33 stopni", answered.spoken.last().first)
        }
        answered.say("50")
        assertEquals("Dobrze, zostawiam", answered.spoken.last().first)

        val asked = started()
        asked.say("ustaw temperaturę")
        listOf("15", "34").forEach { asked.say(it) }
        asked.say("ustaw temperaturę")
        for (n in listOf("15", "34")) {
            asked.say(n)
            assertEquals("Od 16 do 33 stopni", asked.spoken.last().first)
        }
        asked.say("22")
        assertEquals(listOf("设置温度22"), asked.dispatched)
    }

    @Test fun `a filler only utterance does nothing`() {
        val r = started()
        r.say("no to teraz")

        assertTrue(r.dispatched.isEmpty())
        assertTrue(r.actions.isEmpty())
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    @Test fun `a closed gate starts no session and plays and says nothing`() {
        val r = LocalVoiceRig(VoiceLanguage.PL, gateEnabled = false).also { rigs += it }
        r.controller.onPttPressed()
        Thread.sleep(300)

        assertFalse(r.controller.sessionActive())
        assertTrue(r.spoken.isEmpty())
        verify(exactly = 0) { r.earcon.start() }
        verify(exactly = 0) { r.earcon.fail() }
        verify(exactly = 0) { r.earcon.off() }
    }
}
