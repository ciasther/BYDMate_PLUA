package com.bydmate.app.voice

import io.mockk.coVerify
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * PL/UK in [VoiceController]: a phrase that is not understood never reaches the cloud agent, filler-only
 * speech is the empty-transcript refusal, and a pending number question keeps its first deadline.
 */
class VoiceControllerLocalRefusalTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun started(lang: VoiceLanguage = VoiceLanguage.PL): LocalVoiceRig =
        LocalVoiceRig(lang).also { rigs += it; it.start() }

    private fun LocalVoiceRig.refusals(): List<String?> = journal.entries.value.map { it.refusal }

    @Test fun `an unknown Polish sentence says not understood and never asks the agent`() {
        val r = started()
        r.say("kiełbasa z grilla ze szparagami")

        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
        assertTrue(r.spoken.toString(), r.spoken.any { it.first.startsWith(VoiceLanguage.PL.notUnderstood) })
        assertTrue(r.dispatched.isEmpty())
        verify(exactly = 1) { r.earcon.fail() }
    }

    @Test fun `an unknown Ukrainian sentence says not understood and never asks the agent`() {
        val r = started(VoiceLanguage.UK)
        r.say("ковбаса з грилю зі спаржею")

        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
        assertTrue(r.spoken.toString(), r.spoken.any { it.first.startsWith(VoiceLanguage.UK.notUnderstood) })
        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `filler only speech is the empty transcript refusal and never asks the agent`() {
        for ((lang, text) in listOf(VoiceLanguage.PL to "no to teraz", VoiceLanguage.UK to "ну добре")) {
            val r = started(lang)
            r.say(text)

            assertEquals(text, listOf(VoiceRefusal.ASR_EMPTY), r.refusals())
            coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
            assertTrue(r.dispatched.isEmpty())
            r.stop()
        }
    }

    @Test fun `a number question survives filler yes and no with its first deadline`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.now.addAndGet(20_000L)
        r.say("tak")
        r.say("nie")
        r.say("dobra")
        r.now.addAndGet(11_000L)
        r.say("22")

        assertTrue(r.dispatched.toString(), r.dispatched.isEmpty())
    }

    @Test fun `a number question is still answered before its first deadline after a filler`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.now.addAndGet(20_000L)
        r.say("no tak")
        r.now.addAndGet(9_000L)
        r.say("22")

        assertEquals(listOf("设置温度22"), r.dispatched)
    }

    @Test fun `another recognized command runs and deletes the number question`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.say("włącz klimatyzację")
        assertEquals(listOf("自动空调"), r.dispatched)
        r.say("22")

        assertEquals(listOf("自动空调"), r.dispatched)
    }

    @Test fun `chłodniej is the same step as zimniej and jeszcze repeats it`() {
        val r = started()
        r.say("chłodniej")
        r.say("jeszcze")

        assertEquals(listOf("设置温度21", "设置温度21"), r.dispatched)
    }
}
