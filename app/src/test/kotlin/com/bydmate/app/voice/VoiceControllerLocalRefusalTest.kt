package com.bydmate.app.voice

import io.mockk.coVerify
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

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

    private fun LocalVoiceRig.shown(): List<VoiceUiState> = statuses.map { it.first }.filter { it != VoiceUiState.Idle }

    @Test fun `a recognised command reaches the status hook as Working, held while it runs, then Done`() {
        val r = started()
        val release = CountDownLatch(1)
        r.dispatchGate = { release.await(5, TimeUnit.SECONDS) }
        val speaker = thread { r.say("zamknij wszystkie okna") }
        try {
            awaitTrue { r.statuses.any { it.first is VoiceUiState.Working } }
            assertTrue(r.shown().toString(), r.shown().none { it is VoiceUiState.Done })
        } finally {
            release.countDown()
        }
        speaker.join(10_000)
        awaitTrue { r.statuses.any { it.first is VoiceUiState.Done } }

        val seen = r.shown().filter { it is VoiceUiState.Working || it is VoiceUiState.Done }
        assertEquals(seen.toString(), listOf(VoiceUiState.Working("zamknij wszystkie okna"), VoiceUiState.Done("zamknij wszystkie okna")), seen)
        assertTrue(r.statuses.filter { it.first is VoiceUiState.Working || it.first is VoiceUiState.Done }.all { it.second == null })
    }

    @Test fun `an empty utterance gives a NotUnderstood with no transcript and no agent call`() {
        val r = started()
        r.say("")

        awaitTrue { r.statuses.any { it.first is VoiceUiState.NotUnderstood } }
        assertEquals(VoiceUiState.NotUnderstood(""), r.shown().filterIsInstance<VoiceUiState.NotUnderstood>().last())
        assertTrue(r.shown().toString(), r.shown().none { it is VoiceUiState.Working || it is VoiceUiState.Done })
        assertTrue(r.dispatched.isEmpty())
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    @Test fun `an unrecognised phrase gives NotUnderstood with its transcript and the help hint, never Working`() {
        for ((lang, text) in listOf(VoiceLanguage.PL to "kiełbasa z grilla ze szparagami", VoiceLanguage.UK to "ковбаса з грилю зі спаржею")) {
            val r = started(lang)
            r.say(text)

            awaitTrue { r.statuses.any { it.first == VoiceUiState.NotUnderstood(text) } }
            val hint = r.statuses.first { it.first == VoiceUiState.NotUnderstood(text) }.second
            assertEquals(lang.toString(), VoiceRefusalText.hint(lang), hint)
            assertTrue(r.shown().toString(), r.shown().none { it is VoiceUiState.Working || it is VoiceUiState.Done })
            r.stop()
        }
    }

    @Test fun `a command the car refuses ends Blocked after Working, not Done`() {
        val r = started()
        r.dispatchResult = com.bydmate.app.data.automation.DispatchResult(false, "okno zablokowane")
        r.dispatchGate = { awaitTrue { r.statuses.any { it.first is VoiceUiState.Working } } }
        r.say("zamknij wszystkie okna")

        awaitTrue { r.statuses.any { it.first is VoiceUiState.Blocked } }
        val seen = r.shown().filter { it is VoiceUiState.Working || it is VoiceUiState.Blocked || it is VoiceUiState.Done }
        assertTrue(seen.toString(), seen.first() is VoiceUiState.Working && seen.last() is VoiceUiState.Blocked && seen.none { it is VoiceUiState.Done })
    }
}
