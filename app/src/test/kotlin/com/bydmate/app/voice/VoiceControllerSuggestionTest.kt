package com.bydmate.app.voice

import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.session.SessionTexts
import io.mockk.coEvery
import io.mockk.coVerify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * PL/UK "did you mean" question in [VoiceController]: asked instead of "not understood" for a near
 * miss, open for 30 s, never kept across a session end or a language change, and the confirmed command
 * goes through the usual speed gates read at that moment.
 */
class VoiceControllerSuggestionTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun rig(language: VoiceLanguage): LocalVoiceRig = LocalVoiceRig(language).also { rigs += it }

    private fun LocalVoiceRig.asked(miss: String): LocalVoiceRig {
        start()
        say(miss)
        assertNotNull("no question about \"$miss\": $spoken", controller.question.value)
        assertTrue(dispatched.isEmpty())
        return this
    }

    private fun LocalVoiceRig.endSession(viaSilence: Boolean) = if (viaSilence) endSessionBySilence() else stop()

    /** The last utterance came to nothing: no question is open for it and the cloud agent never saw it. */
    private fun LocalVoiceRig.refusedLocally() {
        assertNull(controller.question.value)
        assertEquals(VoiceJournalEntry.Outcome.NOT_UNDERSTOOD, journal.entries.value.first().outcome)
        assertTrue(journal.entries.value.first().refusal in setOf(VoiceRefusal.UNRECOGNIZED, VoiceRefusal.ASR_EMPTY))
        coVerify(exactly = 0) { agent.ask(any(), any(), any()) }
    }

    /** A yes with nothing to confirm is a courtesy: met in silence, no question is opened and the cloud agent never saw it. */
    private fun LocalVoiceRig.passedOver() {
        assertNull(controller.question.value)
        val entry = journal.entries.value.first()
        assertEquals("courtesy=fine" to VoiceJournalEntry.Outcome.OK, entry.command to entry.outcome)
        assertNull("nothing is said to it", entry.answer)
        coVerify(exactly = 0) { agent.ask(any(), any(), any()) }
    }

    // --- the question itself ---

    @Test fun `a near miss in Polish asks which phrase was meant and runs nothing`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)

        assertEquals(listOf(PL_QUESTION to VoiceLanguage.PL), r.spoken.toList())
        assertTrue(r.dispatched.isEmpty())
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    @Test fun `a near miss in Ukrainian asks in Ukrainian and runs nothing`() {
        val r = rig(VoiceLanguage.UK).asked(UK_MISS)

        assertEquals(listOf(UK_QUESTION to VoiceLanguage.UK), r.spoken.toList())
        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `the cloud agent's follow-up window plays no part`() {
        val r = rig(VoiceLanguage.PL)
        coEvery { r.agent.expectsFollowUp() } returns true
        r.asked(PL_MISS)

        coVerify(exactly = 0) { r.agent.expectsFollowUp() }
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    // --- the answer ---

    @Test fun `yes runs the remembered command exactly once and a second yes does nothing`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
        assertEquals("Zamykam okno kierowcy" to VoiceLanguage.PL, r.spoken.last())

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
        r.passedOver()
    }

    @Test fun `every Polish and Ukrainian yes word confirms`() {
        val yes = listOf(VoiceLanguage.PL to listOf("tak", "Tak!", "tak tak", "potwierdzam", "zgadza się", "no tak"),
            VoiceLanguage.UK to listOf("так", "Так.", "так так", "підтверджую", "саме так", "авжеж"))
        for ((language, words) in yes) for (word in words) {
            val r = rig(language).asked(if (language == VoiceLanguage.PL) PL_MISS else UK_MISS)
            r.say(word)
            assertEquals("$language $word", 1, r.dispatched.size)
        }
    }

    @Test fun `no runs nothing and answers briefly`() {
        for (case in listOf(
            NoCase(VoiceLanguage.PL, PL_MISS, "nie", SessionTexts.declined(VoiceLanguage.PL)),
            NoCase(VoiceLanguage.UK, UK_MISS, "ні", SessionTexts.declined(VoiceLanguage.UK)),
        )) {
            val language = case.language
            val r = rig(language).asked(case.miss)
            r.say(case.no)
            assertTrue("$language", r.dispatched.isEmpty())
            assertEquals("$language", case.reply to language, r.spoken.last())
            r.say(if (language == VoiceLanguage.PL) "tak" else "так")
            assertTrue("a yes after a no finds nothing: $language", r.dispatched.isEmpty())
        }
    }

    private data class NoCase(val language: VoiceLanguage, val miss: String, val no: String, val reply: String)

    @Test fun `an unclear reply that starts with no is a no`() {
        for (other in listOf("nie wiem", "nie tak")) {
            val r = rig(VoiceLanguage.PL).asked(PL_MISS)
            r.say(other)
            assertTrue(other, r.dispatched.isEmpty())
            assertNull(other, r.controller.question.value)
            assertEquals(other, SessionTexts.declined(VoiceLanguage.PL), r.spoken.last().first)
        }
    }

    @Test fun `a reply that only resembles yes runs nothing, is asked again once and then given up`() {
        for (other in listOf("tak czy nie", "taki")) {
            val r = rig(VoiceLanguage.PL).asked(PL_MISS)
            r.say(other)
            assertTrue(other, r.dispatched.isEmpty())
            assertEquals(other, "Powiedz: tak albo nie", r.spoken.last().first)
            r.say(other)
            assertTrue(other, r.dispatched.isEmpty())
            r.refusedLocally()
        }
    }

    @Test fun `yes and no in one breath confirms nothing, the question waits in silence and the third time ends it`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        repeat(2) {
            r.say("tak nie")
            assertNotNull("${r.spoken}", r.controller.question.value)
            assertEquals(listOf(PL_QUESTION, "Powiedz: tak albo nie"), r.spoken.map { it.first })
        }
        r.say("tak nie")
        assertNull(r.controller.question.value)
        r.say("tak")
        assertTrue(r.dispatched.toString(), r.actions.isEmpty())
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    @Test fun `a yes recorded before the question confirms nothing and keeps the proposal, a later yes runs it once`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.now.addAndGet(1_000L)
        r.say("tak", capturedAtMs = LocalVoiceRig.START_MS - 1, earlier = true)

        assertTrue(r.dispatched.isEmpty())
        assertEquals(1, r.spoken.size)
        assertNotNull(r.controller.question.value)

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
    }

    @Test fun `a no recorded before the question does not drop the proposal`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.now.addAndGet(1_000L)
        r.say("nie", capturedAtMs = LocalVoiceRig.START_MS - 1, earlier = true)

        assertEquals("nothing is said about it: ${r.spoken}", 1, r.spoken.size)
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
    }

    @Test fun `a yes recorded before the agent voice was last heard does not count, one recorded after does`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.now.addAndGet(1_000L)
        r.hear(LocalVoiceRig.START_MS + 100L, earlier = true)
        r.controller.lastSpeakingSeenMs = LocalVoiceRig.START_MS + 500L
        r.say("tak", capturedAtMs = null)
        assertTrue(r.dispatched.isEmpty())

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
    }

    @Test fun `a yes with an unknown recording time does not confirm`() {
        val r = rig(VoiceLanguage.PL)
        r.start()
        r.say(PL_MISS, capturedAtMs = null)
        r.say("tak", capturedAtMs = null)

        assertTrue(r.dispatched.isEmpty())
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
    }

    @Test fun `a Ukrainian yes confirms a Polish proposal`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("так")
        assertEquals(listOf(PL_CMD), r.dispatched)
    }

    @Test fun `another utterance is handled normally, drops the proposal and a later yes does nothing`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("włącz klimatyzację")
        assertEquals(listOf("自动空调"), r.dispatched)

        r.say("tak")
        assertEquals(listOf("自动空调"), r.dispatched)
        r.passedOver()
    }

    @Test fun `a second near miss in a row is asked about instead, and yes means that one only`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("zamnij okno pasażera")

        assertTrue(r.dispatched.isEmpty())
        assertEquals("Zamknąć okno pasażera?", r.spoken.last().first)
        assertEquals("the card shows what yes means now", "Zamknąć okno pasażera?", r.controller.question.value?.text)
        r.say("tak")
        assertEquals(listOf("副驾打开0"), r.dispatched)
    }

    @Test fun `yes without any proposal goes the usual way`() {
        val r = rig(VoiceLanguage.PL)
        r.start()
        r.say("tak")

        assertTrue(r.dispatched.isEmpty())
        r.passedOver()
    }

    @Test fun `the echo of its own question is neither a command nor a yes`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.echoOf(PL_QUESTION)

        assertTrue(r.dispatched.isEmpty())
        assertEquals(VoiceRefusal.ECHO, r.journal.entries.value.first().refusal)
        assertNotNull(r.controller.question.value)
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    // --- the proposal's lifetime ---

    @Test fun `yes after 30 seconds does nothing and at exactly 30 seconds still runs`() {
        val late = rig(VoiceLanguage.PL).asked(PL_MISS)
        late.now.addAndGet(30_001L)
        late.say("tak")
        assertTrue(late.dispatched.isEmpty())
        late.passedOver()

        val inTime = rig(VoiceLanguage.PL).asked(PL_MISS)
        inTime.now.addAndGet(30_000L)
        inTime.say("tak")
        assertEquals(listOf(PL_CMD), inTime.dispatched)
    }

    @Test fun `yes in a new session does nothing after a manual stop`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.endSession(viaSilence = false)
        r.start()
        r.say("tak")

        assertTrue(r.dispatched.isEmpty())
        r.passedOver()
    }

    @Test fun `yes in a new session does nothing after the silence auto-stop`() {
        val r = rig(VoiceLanguage.UK).asked(UK_MISS)
        r.endSession(viaSilence = true)
        r.start()
        r.say("так")

        assertTrue(r.dispatched.isEmpty())
        r.passedOver()
    }

    @Test fun `changing the settings language between the question and the answer drops the proposal`() {
        val r = rig(VoiceLanguage.PL).asked(PL_MISS)
        r.language = VoiceLanguage.UK
        r.say("так")

        assertTrue(r.dispatched.isEmpty())
        r.passedOver()
    }

    // --- the confirmed command passes the usual gates, evaluated when it runs ---

    @Test fun `a confirmed window opening is blocked while the speed is unknown`() {
        val r = rig(VoiceLanguage.PL)
        r.snapshot = null
        r.asked(PL_WINDOW_MISS)
        r.say("tak")

        assertTrue(r.dispatched.isEmpty())
        val entry = r.journal.entries.value.first()
        assertEquals(VoiceJournalEntry.Outcome.BLOCKED, entry.outcome)
        assertEquals(VoiceRefusal.gate("speed_unknown"), entry.refusal)
    }

    @Test fun `the speed is read when the confirmed command runs, not when it was asked`() {
        val r = rig(VoiceLanguage.PL).asked(PL_WINDOW_MISS)
        r.snapshot = diParsData(speed = 120)
        r.answerTo = { _, car -> if (car?.speed == 0) DispatchResult(true) else DispatchResult(false, "too fast") }
        r.say("tak")

        assertEquals(listOf<Int?>(120), r.speeds.toList())
        assertEquals(VoiceJournalEntry.Outcome.BLOCKED, r.journal.entries.value.first().outcome)

        val standing = rig(VoiceLanguage.PL).asked(PL_WINDOW_MISS)
        standing.say("tak")
        assertEquals(listOf("主驾打开100"), standing.dispatched)
        assertEquals(VoiceJournalEntry.Outcome.OK, standing.journal.entries.value.first().outcome)
    }

    // --- nothing unsure runs by itself ---

    private fun assertNothingWithoutYes(language: VoiceLanguage, misses: List<String>) {
        for (miss in misses) {
            val r = rig(language)
            r.start()
            r.say(miss)
            assertTrue("$miss ran ${r.dispatched}", r.actions.isEmpty())
            r.say(if (language == VoiceLanguage.PL) "nie" else "ні")
            r.say(if (language == VoiceLanguage.PL) "tak" else "так")
            assertTrue("$miss ran after a no: ${r.dispatched}", r.actions.isEmpty())
            coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
        }
    }

    @Test fun `Polish unlock, trunks, drive modes and lights one typo away never run without a yes`() {
        assertNothingWithoutYes(
            VoiceLanguage.PL,
            listOf(
                "odblokuj drzwii", "otwórz bagaznik", "otwórz przedni bagaznik", "zamknij bagażnikk",
                "włącz tryb sportwy", "włącz tryb ekonomiczy", "wyłącz światła dzienee", "podnieś spoiller",
            ),
        )
    }

    @Test fun `Ukrainian unlock, trunks, drive modes and lights one typo away never run without a yes`() {
        assertNothingWithoutYes(
            VoiceLanguage.UK,
            listOf(
                "розблокуй дверіі", "відкрий багажнік", "відкрий передній багажнікк", "закрий багажникк",
                "увімкни спортивний режимм", "вимкни денні ходові вогніі",
            ),
        )
    }

    @Test fun `a trunk opening is asked about in its own words and yes opens it once`() {
        val r = rig(VoiceLanguage.PL).asked("otwórz bagaznik")
        r.say("tak")
        r.say("tak")

        assertEquals(1, r.dispatched.size)
    }

    // --- single mode: the session stays for one answer, then closes ---

    @Test fun `in single mode the question keeps the session open and the answer closes it`() {
        val r = rig(VoiceLanguage.PL).also { it.closeAfterCommand = true }.asked(PL_MISS)
        Thread.sleep(OPEN_CHECK_MS)
        assertTrue(r.controller.listening.value)

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched)
        awaitTrue(CLOSE_WAIT_MS) { !r.controller.listening.value }
    }

    @Test fun `in single mode a no closes the session too`() {
        val r = rig(VoiceLanguage.UK).also { it.closeAfterCommand = true }.asked(UK_MISS)
        Thread.sleep(OPEN_CHECK_MS)
        assertTrue(r.controller.listening.value)

        r.say("ні")
        assertTrue(r.dispatched.isEmpty())
        awaitTrue(CLOSE_WAIT_MS) { !r.controller.listening.value }
    }

    private companion object {
        const val OPEN_CHECK_MS = 1_500L
        const val CLOSE_WAIT_MS = 20_000L
        const val PL_MISS = "zamnij okno kierowcy"
        const val PL_QUESTION = "Zamknąć okno kierowcy?"
        const val PL_CMD = "主驾打开0"
        const val UK_MISS = "Встановить температуру на 22 градуси"
        const val UK_QUESTION = "Встановити 22 градуси?"
        const val PL_WINDOW_MISS = "otwórz oknoo kierowcy"
    }
}
