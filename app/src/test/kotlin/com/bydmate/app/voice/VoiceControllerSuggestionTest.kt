package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.agent.AgentResult
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.AutomationEngine
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.util.appStringsOver
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * PL/UK "did you mean" question in [VoiceController]: asked instead of "not understood" for a
 * near miss, answered by the very next utterance within 15 s, never kept across a session end,
 * a language change or a second question in a row, and the confirmed command goes through the
 * usual speed gates read at that moment.
 */
class VoiceControllerSuggestionTest {

    private class FakeContinuousAsr : ContinuousAsr {
        val events = MutableSharedFlow<ContinuousAsrEvent>(extraBufferCapacity = 16)
        val framesRead = AtomicInteger(0)
        override fun isReady(): Boolean = true
        override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = channelFlow {
            launch { pcm.collect { framesRead.incrementAndGet() } }
            events.collect { send(it) }
        }
    }

    /** One controller over fakes that record what it said and dispatched. */
    private class Rig(
        @Volatile var language: VoiceLanguage,
        closeAfterCommand: Boolean = false,
        @Volatile var followUp: Boolean = false,
    ) {
        val asr = FakeContinuousAsr()
        val frames = MutableSharedFlow<ShortArray>(extraBufferCapacity = 16)
        val journal = VoiceJournal()
        val spoken: MutableList<Pair<String, VoiceLanguage?>> = CopyOnWriteArrayList()
        val dispatched: MutableList<String> = CopyOnWriteArrayList()
        val dispatchedSpeeds: MutableList<Int?> = CopyOnWriteArrayList()
        val overlayUpdates = AtomicInteger(0)
        val now = AtomicLong(START_MS)
        @Volatile var snapshot: DiParsData? = diParsData(speed = 0)
        val agent = mockk<AgentOrchestrator>(relaxed = true)
        val controller: VoiceController

        init {
            val gate = mockk<VoiceGate> {
                every { isEnabled() } returns true
                every { vehicleSnapshot() } answers { snapshot }
                every { snapshotAgeMs() } returns 1_000L
                every { rangeKm() } returns null
                every { ttsEnabled() } returns true
                every { closeAfterCommand() } returns closeAfterCommand
            }
            val audioCapture = mockk<AudioCapture>(relaxed = true)
            audioCapture.stubFrames(frames)
            val resolver = mockk<VoiceAutomationResolver>()
            coEvery { resolver.match(any()) } returns null
            coEvery { resolver.isNear(any()) } returns false
            coEvery { agent.ask(any(), any(), any()) } returns AgentResult.Disabled
            coEvery { agent.expectsFollowUp() } answers { followUp }
            val ctx = mockk<Context>(relaxed = true)
            val tts = mockk<TtsEngine>(relaxed = true) {
                every { speaking } returns MutableStateFlow(false)
                every { speak(any(), any()) } answers {
                    spoken += firstArg<String>() to secondArg<VoiceLanguage?>()
                    true
                }
            }
            val dispatcher = mockk<ActionDispatcher>(relaxed = true)
            coEvery { dispatcher.dispatch(any<ActionDef>(), any()) } answers {
                val data = secondArg<DiParsData?>()
                dispatched += firstArg<ActionDef>().command
                dispatchedSpeeds += data?.speed
                if ((data?.speed ?: 0) > MAX_SPEED) DispatchResult(false, "too fast") else DispatchResult(true)
            }
            controller = VoiceController(
                audioCapture, dispatcher, mockk(relaxed = true), gate,
                mockk<AutomationEngine>(relaxed = true), resolver, agent, ctx, tts, journal, asr,
                agentIdentity = { AgentIdentity("", AgentPersona.NAVIGATOR, language = this.language) },
                ttsModelManager = mockk(relaxed = true),
                ruStressMarker = RuStressMarker { null },
                selectedTtsVoice = { TtsVoiceCatalog.byId("dmitri") },
                appStrings = appStringsOver(ctx),
            )
            controller.clock = { now.get() }
            controller.showListeningOverlay = { }
            controller.hideListeningOverlay = { }
            controller.updateListeningOverlay = { overlayUpdates.incrementAndGet() }
            controller.dialogClearDelayMs = 50L
        }

        val questions: List<String>
            get() = spoken.map { it.first }.filter { it.startsWith(PL_ASK) || it.startsWith(UK_ASK) }
    }

    private val rigs = CopyOnWriteArrayList<Rig>()

    @After fun closeSessions() {
        rigs.filter { it.controller.sessionActive() }.forEach { it.controller.onPttPressed() }
        rigs.forEach { r ->
            val deadline = System.currentTimeMillis() + CLEANUP_MS
            while (r.controller.sessionActive() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        }
        rigs.clear()
    }

    private fun awaitTrue(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        fail("condition not met within ${timeoutMs}ms")
    }

    private fun Rig.start() {
        rigs += this
        controller.onPttPressed()
        awaitTrue { controller.listening.value }
        awaitTrue { asr.events.subscriptionCount.value >= 1 }
        awaitTrue { frames.subscriptionCount.value >= 1 }
    }

    /** One mic frame stamped [capturedAtMs] by the controller's clock, returned once it was consumed.
     *  The controller drops frames read within [ECHO_GRACE_MS] of its own voice, so a frame that must
     *  count as recorded earlier than that ([earlier]) is read with the playback window open and the
     *  window stamp is put back afterwards. */
    private fun Rig.hear(capturedAtMs: Long, earlier: Boolean = false) {
        val seen = asr.framesRead.get()
        val restoreNow = now.get()
        val restoreSpeaking = controller.lastSpeakingSeenMs
        now.set(capturedAtMs)
        if (earlier) controller.lastSpeakingSeenMs = 0L
        try {
            frames.tryEmit(ShortArray(1))
            awaitTrue { asr.framesRead.get() > seen }
        } finally {
            controller.lastSpeakingSeenMs = restoreSpeaking
            now.set(restoreNow)
        }
    }

    /** One utterance recorded at [capturedAtMs] (default: [AFTER_VOICE_MS] past now, so after any
     *  question already asked and outside its echo window; [earlier] reads that frame through an open
     *  window, to model a recording older than the agent's voice; null: no new frame, so the last one
     *  read, or none, sets the time), returned once its routing (two overlay updates) is over. */
    private fun Rig.say(text: String, capturedAtMs: Long? = now.get() + AFTER_VOICE_MS, earlier: Boolean = false) {
        capturedAtMs?.let { hear(it, earlier) }
        val before = overlayUpdates.get()
        asr.events.tryEmit(ContinuousAsrEvent.Utterance(text))
        awaitTrue { overlayUpdates.get() >= before + 2 }
    }

    private fun Rig.endSession(viaSilence: Boolean) {
        if (viaSilence) asr.events.tryEmit(ContinuousAsrEvent.SilenceTick(30_000L)) else controller.onPttPressed()
        awaitTrue { !controller.sessionActive() }
    }

    private fun Rig.asked(miss: String): Rig {
        start()
        say(miss)
        assertEquals(1, questions.size)
        return this
    }

    /** The last utterance was refused locally: the short "not understood" was the last speech, nothing was
     *  asked back and the cloud agent never saw it. */
    private fun Rig.refusedLocally() {
        assertEquals(language, spoken.last().second)
        assertTrue(spoken.last().first, spoken.last().first in notUnderstoodSpoken(language))
        coVerify(exactly = 0) { agent.ask(any(), any(), any()) }
    }

    // --- the question itself ---

    @Test fun `a near miss in Polish asks which phrase was meant and runs nothing`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)

        assertEquals(listOf(PL_QUESTION to VoiceLanguage.PL), r.spoken.toList())
        assertTrue(r.dispatched.isEmpty())
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    @Test fun `a near miss in Ukrainian asks in Ukrainian and runs nothing`() {
        val r = Rig(VoiceLanguage.UK).asked(UK_MISS)

        val question = r.spoken.single()
        assertTrue(question.first, question.first.startsWith(UK_ASK) && question.first.endsWith("?"))
        assertEquals(VoiceLanguage.UK, question.second)
        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `a near miss that the agent follow-up window owns is not asked about`() {
        val r = Rig(VoiceLanguage.PL, followUp = true)
        r.start()
        r.say(PL_MISS)

        assertTrue(r.questions.isEmpty())
        r.refusedLocally()
    }

    // --- the answer ---

    @Test fun `yes runs the remembered command exactly once and a second yes does nothing`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
        assertEquals(VoiceLanguage.PL.done to VoiceLanguage.PL, r.spoken.last())

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
        r.refusedLocally()
    }

    @Test fun `every Polish and Ukrainian yes word confirms`() {
        val yes = listOf(VoiceLanguage.PL to listOf("tak", "Tak!", "tak tak", "potwierdzam", "zgadza się", "no tak"),
            VoiceLanguage.UK to listOf("так", "Так.", "так так", "підтверджую", "саме так", "авжеж"))
        for ((language, words) in yes) for (word in words) {
            val r = Rig(language).asked(if (language == VoiceLanguage.PL) PL_MISS else UK_MISS)
            r.say(word)
            assertEquals("$language $word", 1, r.dispatched.size)
        }
    }

    @Test fun `no runs nothing and answers briefly`() {
        for (case in listOf(
            NoCase(VoiceLanguage.PL, PL_MISS, "nie", "Dobrze."),
            NoCase(VoiceLanguage.UK, UK_MISS, "ні", "Гаразд."),
        )) {
            val language = case.language
            val r = Rig(language).asked(case.miss)
            r.say(case.no)
            assertTrue("$language", r.dispatched.isEmpty())
            assertEquals("$language", case.reply to language, r.spoken.last())
            r.say(if (language == VoiceLanguage.PL) "tak" else "так")
            assertTrue("a yes after a no finds nothing: $language", r.dispatched.isEmpty())
        }
    }

    private data class NoCase(val language: VoiceLanguage, val miss: String, val no: String, val reply: String)

    @Test fun `words that only resemble yes or no are ordinary utterances`() {
        for (other in listOf("nie wiem", "tak nie", "taki", "nie tak")) {
            val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
            r.say(other)
            assertTrue(other, r.dispatched.isEmpty())
            assertTrue(other, r.spoken.none { it.first == "Dobrze." })
            r.refusedLocally()
        }
    }

    @Test fun `a yes recorded before the question confirms nothing and keeps the proposal, a later yes runs it once`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.now.addAndGet(1_000L)
        r.say("tak", capturedAtMs = START_MS - 1, earlier = true)

        assertTrue(r.dispatched.isEmpty())
        assertEquals(1, r.questions.size)
        r.refusedLocally()

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
    }

    @Test fun `a no recorded before the question does not drop the proposal`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.now.addAndGet(1_000L)
        r.say("nie", capturedAtMs = START_MS - 1, earlier = true)

        assertTrue(r.spoken.none { it.first == "Dobrze." })
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
    }

    @Test fun `a yes recorded before the agent voice was last heard does not count, one recorded after does`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.now.addAndGet(1_000L)
        r.hear(START_MS + 100L, earlier = true)
        r.controller.lastSpeakingSeenMs = START_MS + 500L
        r.say("tak", capturedAtMs = null)
        assertTrue(r.dispatched.isEmpty())

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
    }

    @Test fun `a yes with an unknown recording time does not confirm`() {
        val r = Rig(VoiceLanguage.PL)
        r.start()
        r.say(PL_MISS, capturedAtMs = null)
        assertEquals(1, r.questions.size)
        r.say("tak", capturedAtMs = null)

        assertTrue(r.dispatched.isEmpty())
        r.refusedLocally()
        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
    }

    @Test fun `a Ukrainian yes confirms a Polish proposal`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("так")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
    }

    @Test fun `another utterance is handled normally, drops the proposal and a later yes does nothing`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("włącz klimatyzację")
        assertEquals(listOf("自动空调"), r.dispatched.toList())

        r.say("tak")
        assertEquals(listOf("自动空调"), r.dispatched.toList())
        r.refusedLocally()
    }

    @Test fun `a second near miss in a row is not asked about but a later one is`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say("zamnij okno pasażera")
        assertEquals(1, r.questions.size)
        r.refusedLocally()
        assertTrue(r.spoken.last().first, r.spoken.last().first in notUnderstoodSpoken(VoiceLanguage.PL))

        r.say("tak")
        assertTrue("the unanswered proposal is gone", r.dispatched.isEmpty())
        r.say("zamnij okno kierowcy")
        assertEquals(2, r.questions.size)
    }

    @Test fun `yes without any proposal goes the usual way`() {
        val r = Rig(VoiceLanguage.PL)
        r.start()
        r.say("tak")

        assertTrue(r.dispatched.isEmpty())
        assertTrue(r.questions.isEmpty())
        r.refusedLocally()
    }

    @Test fun `the echo of its own question is neither a command nor a yes`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.say(PL_QUESTION)

        assertTrue(r.dispatched.isEmpty())
        assertEquals(1, r.questions.size)
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    // --- the proposal's lifetime ---

    @Test fun `yes after 15 seconds does nothing and at exactly 15 seconds still runs`() {
        val late = Rig(VoiceLanguage.PL).asked(PL_MISS)
        late.now.addAndGet(15_001L)
        late.say("tak")
        assertTrue(late.dispatched.isEmpty())
        late.refusedLocally()

        val inTime = Rig(VoiceLanguage.PL).asked(PL_MISS)
        inTime.now.addAndGet(15_000L)
        inTime.say("tak")
        assertEquals(listOf(PL_CMD), inTime.dispatched.toList())
    }

    @Test fun `yes in a new session does nothing after a manual stop`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.endSession(viaSilence = false)
        r.start()
        r.say("tak")

        assertTrue(r.dispatched.isEmpty())
        r.refusedLocally()
    }

    @Test fun `yes in a new session does nothing after the silence auto-stop`() {
        val r = Rig(VoiceLanguage.UK).asked(UK_MISS)
        r.endSession(viaSilence = true)
        r.start()
        r.say("так")

        assertTrue(r.dispatched.isEmpty())
        r.refusedLocally()
    }

    @Test fun `changing the settings language between the question and the answer drops the proposal`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_MISS)
        r.language = VoiceLanguage.UK
        r.say("так")

        assertTrue(r.dispatched.isEmpty())
        r.refusedLocally()
    }

    // --- the confirmed command passes the usual gates, evaluated when it runs ---

    @Test fun `a confirmed window opening is blocked while the speed is unknown`() {
        val r = Rig(VoiceLanguage.PL)
        r.snapshot = null
        r.start()
        r.say(PL_WINDOW_MISS)
        assertEquals(1, r.questions.size)
        r.say("tak")

        assertTrue(r.dispatched.isEmpty())
        val entry = r.journal.entries.value.first()
        assertEquals(VoiceJournalEntry.Outcome.BLOCKED, entry.outcome)
        assertEquals(VoiceRefusal.gate("speed_unknown"), entry.refusal)
    }

    @Test fun `the speed is read when the confirmed command runs, not when it was asked`() {
        val r = Rig(VoiceLanguage.PL).asked(PL_WINDOW_MISS)
        r.snapshot = diParsData(speed = 120)
        r.say("tak")

        assertEquals(listOf<Int?>(120), r.dispatchedSpeeds.toList())
        assertEquals(VoiceJournalEntry.Outcome.BLOCKED, r.journal.entries.value.first().outcome)

        val standing = Rig(VoiceLanguage.PL).asked(PL_WINDOW_MISS)
        standing.say("tak")
        assertEquals(listOf("主驾打开100"), standing.dispatched.toList())
        assertEquals(VoiceJournalEntry.Outcome.OK, standing.journal.entries.value.first().outcome)
    }

    // --- what is never offered ---

    private fun assertNeverOffered(language: VoiceLanguage, misses: List<String>) {
        for (miss in misses) {
            val r = Rig(language)
            r.start()
            r.say(miss)
            assertTrue("$miss was offered: ${r.questions}", r.questions.isEmpty())
            assertTrue("$miss ran ${r.dispatched}", r.dispatched.isEmpty())
            val appRefusal = VoiceRefusalText.appNotFound(language, "").trim()
            assertTrue(
                "$miss was not refused: ${r.spoken}",
                r.spoken.any { it.first in notUnderstoodSpoken(language) || it.first.startsWith(appRefusal) },
            )
            r.say(if (language == VoiceLanguage.PL) "tak" else "так")
            assertTrue("$miss was confirmed", r.dispatched.isEmpty())
        }
    }

    @Test fun `Polish unlock, trunks and navigation one typo away are never offered`() {
        assertNeverOffered(
            VoiceLanguage.PL,
            listOf("odblokuj drzwii", "otwórz bagaznik", "otwórz przedni bagaznik", "uruchom nawigacje"),
        )
    }

    @Test fun `Ukrainian unlock, trunks and navigation one typo away are never offered`() {
        assertNeverOffered(
            VoiceLanguage.UK,
            listOf("розблокуй дверіі", "відкрий багажнік", "відкрий передній багажнікк", "запусти навігацыю"),
        )
    }

    @Test fun `Polish drive modes, lights, spoiler, mirrors and trunk closing one typo away are never offered`() {
        assertNeverOffered(
            VoiceLanguage.PL,
            listOf(
                "włącz tryb sportwy", "włącz tryb ekonomiczy", "wyłącz światła dzienee", "podnieś spoiller",
                "zamknij bagażnikk",
            ),
        )
    }

    @Test fun `Ukrainian drive modes, lights, mirrors and trunk closing one typo away are never offered`() {
        assertNeverOffered(
            VoiceLanguage.UK,
            listOf("увімкни спортивний режимм", "вимкни денні ходові вогніі", "закрий багажникк"),
        )
    }

    // --- single mode: the session stays for one answer, then closes ---

    @Test fun `in single mode the question keeps the session open and the answer closes it`() {
        val r = Rig(VoiceLanguage.PL, closeAfterCommand = true).asked(PL_MISS)
        Thread.sleep(OPEN_CHECK_MS)
        assertTrue(r.controller.listening.value)

        r.say("tak")
        assertEquals(listOf(PL_CMD), r.dispatched.toList())
        awaitTrue(CLOSE_WAIT_MS) { !r.controller.listening.value }
    }

    @Test fun `in single mode a no closes the session too`() {
        val r = Rig(VoiceLanguage.UK, closeAfterCommand = true).asked(UK_MISS)
        Thread.sleep(OPEN_CHECK_MS)
        assertTrue(r.controller.listening.value)

        r.say("ні")
        assertTrue(r.dispatched.isEmpty())
        awaitTrue(CLOSE_WAIT_MS) { !r.controller.listening.value }
    }

    private companion object {
        const val START_MS = 1_000_000L
        const val MAX_SPEED = 80
        const val ECHO_GRACE_MS = 200L
        const val AFTER_VOICE_MS = ECHO_GRACE_MS + 50L
        const val OPEN_CHECK_MS = 1_500L
        const val CLOSE_WAIT_MS = 20_000L
        const val CLEANUP_MS = 2_000L
        const val PL_ASK = "Czy chodziło o:"
        const val UK_ASK = "Ви мали на увазі:"
        const val PL_MISS = "zamnij okno kierowcy"
        const val PL_QUESTION = "$PL_ASK zamknij okno kierowcy?"
        const val PL_CMD = "主驾打开0"
        const val UK_MISS = "Увімкний кондиціонер"
        const val PL_WINDOW_MISS = "otwórz oknoo kierowcy"
    }
}
