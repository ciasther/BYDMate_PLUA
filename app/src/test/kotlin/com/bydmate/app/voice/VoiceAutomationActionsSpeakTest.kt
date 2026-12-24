package com.bydmate.app.voice

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.util.AppStrings
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric: the refusal reasons come from the app strings, the Russian texts below are the real ones.
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VoiceAutomationActionsSpeakTest {

    private val strings = AppStrings(ApplicationProvider.getApplicationContext())

    private fun lang(tag: String) = LocalePreferences(ApplicationProvider.getApplicationContext()).setLanguage(tag)

    init {
        lang("ru")
    }

    @After fun restoreLanguage() = lang("ru")

    private var phoneSession: PhoneSession? = null
    private var gate = mockk<VoiceGate>()
    private var conversation = false

    private fun engineSpeaking(speakOk: Boolean): TtsEngine = mockk(relaxed = true) {
        every { speaking } returns MutableStateFlow(false)
        every { speak(any(), any()) } returns speakOk
    }

    private fun makeActions(
        ttsEnabled: Boolean = true,
        voiceEnabled: Boolean = true,
        listening: Boolean = false,
        ttsEngine: TtsEngine = engineSpeaking(true),
        audioCapture: AudioCapture = mockk(relaxed = true),
    ): Pair<VoiceAutomationActions, TtsEngine> {
        every { gate.masterEnabled() } returns voiceEnabled
        every { gate.phoneSession() } answers { phoneSession }
        every { gate.ttsEnabled() } returns ttsEnabled
        val controller = mockk<VoiceController>()
        every { controller.listening } returns MutableStateFlow(listening)
        every { controller.sessionActive() } answers { listening || conversation }
        val actions = VoiceAutomationActions(
            ttsEngine = ttsEngine,
            audioCapture = audioCapture,
            gate = gate,
            agentOrchestrator = dagger.Lazy { mockk<AgentOrchestrator>(relaxed = true) },
            voiceController = dagger.Lazy { controller },
            context = mockk<Context>(relaxed = true),
            strings = strings,
        )
        // Never touch the real static overlay in JVM tests.
        actions.isOrbShowing = { false }
        actions.canShowOrb = { false }
        actions.voiceLanguage = { VoiceLanguage.RU }
        return actions to ttsEngine
    }

    private fun withSession(session: PhoneSession, voiceEnabled: Boolean = true, audioCapture: AudioCapture = mockk(relaxed = true)) =
        makeActions(voiceEnabled = voiceEnabled, audioCapture = audioCapture).also { phoneSession = session }

    @Test fun `speaks the raw text and reports success`() = runTest {
        val (actions, tts) = makeActions()
        val r = actions.speak("Позвони жене")
        assertTrue(r.success)
        verify(exactly = 1) { tts.speak("Позвони жене", null) }  // raw, no persona wrapper
    }

    @Test fun `ducks music and restores it after speech`() = runTest {
        val capture = mockk<AudioCapture>(relaxed = true)
        io.mockk.every { capture.duckMusic() } returns 20
        val (actions, _) = makeActions(audioCapture = capture)
        actions.speak("тест")
        io.mockk.verifyOrder {
            capture.duckMusic()
            capture.restoreMusic(20)
        }
    }

    @Test fun `voice master off - refused with reason`() = runTest {
        val (actions, tts) = makeActions(voiceEnabled = false)
        val r = actions.speak("тест")
        assertFalse(r.success)
        assertEquals("голосовой помощник выключен в настройках", r.reason)
        verify(exactly = 0) { tts.speak(any(), any()) }
    }

    @Test fun `a call in progress - refused with reason, nothing spoken or ducked`() = runTest {
        val capture = mockk<AudioCapture>(relaxed = true)
        val (actions, tts) = withSession(PhoneSession.CALL, audioCapture = capture)
        val r = actions.speak("тест")
        assertFalse(r.success)
        assertEquals("идёт звонок, действие пропущено", r.reason)
        verify(exactly = 0) { tts.speak(any(), any()) }
        verify(exactly = 0) { capture.duckMusic() }
    }

    @Test fun `a phone projection on screen does not stop the speech`() = runTest {
        val (actions, tts) = withSession(PhoneSession.PROJECTION)
        val r = actions.speak("тест")
        assertTrue(r.reason, r.success)
        verify(exactly = 1) { tts.speak("тест", null) }
    }

    @Test fun `master off wins over a call as the refusal reason`() = runTest {
        val (actions, _) = withSession(PhoneSession.CALL, voiceEnabled = false)
        assertEquals("голосовой помощник выключен в настройках", actions.speak("тест").reason)
    }

    @Test fun `tts toggle off - refused with reason`() = runTest {
        val (actions, tts) = makeActions(ttsEnabled = false)
        val r = actions.speak("тест")
        assertFalse(r.success)
        assertEquals("озвучка ответов выключена в настройках", r.reason)
        verify(exactly = 0) { tts.speak(any(), any()) }
    }

    @Test fun `live voice session - dropped, not queued`() = runTest {
        val (actions, tts) = makeActions(listening = true)
        val r = actions.speak("тест")
        assertFalse(r.success)
        assertEquals("идёт голосовая сессия, действие пропущено", r.reason)
        verify(exactly = 0) { tts.speak(any(), any()) }
    }

    // Fix 3: legacy one-shot startSession() sets only busy, not _listening. sessionActive()
    // must cover that path; the gate must drop the speak with the same reason.
    @Test fun `legacy session active (sessionActive=true, listening=false) - speak dropped`() = runTest {
        val gate = mockk<VoiceGate>()
        every { gate.masterEnabled() } returns true
        every { gate.phoneSession() } returns null
        every { gate.ttsEnabled() } returns true
        val controller = mockk<VoiceController>()
        every { controller.listening } returns MutableStateFlow(false) // continuous session NOT active
        every { controller.sessionActive() } returns true              // legacy busy IS active
        val tts = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns MutableStateFlow(false)
        }
        val actions = VoiceAutomationActions(
            ttsEngine = tts,
            audioCapture = mockk(relaxed = true),
            gate = gate,
            agentOrchestrator = dagger.Lazy { mockk(relaxed = true) },
            voiceController = dagger.Lazy { controller },
            context = mockk(relaxed = true),
            strings = strings,
        )
        actions.isOrbShowing = { false }
        actions.canShowOrb = { false }
        actions.voiceLanguage = { VoiceLanguage.RU }
        val r = actions.speak("тест")
        assertFalse(r.success)
        assertEquals("идёт голосовая сессия, действие пропущено", r.reason)
        verify(exactly = 0) { tts.speak(any(), any()) }
    }

    @Test fun `blank text - refused`() = runTest {
        val (actions, _) = makeActions()
        val r = actions.speak("   ")
        assertFalse(r.success)
        assertEquals("не задан текст", r.reason)
    }

    @Test fun `tts refusing to start reports failure but still restores music`() = runTest {
        val capture = mockk<AudioCapture>(relaxed = true)
        io.mockk.every { capture.duckMusic() } returns 12
        val (actions, _) = makeActions(ttsEngine = engineSpeaking(false), audioCapture = capture)
        val r = actions.speak("тест")
        assertFalse(r.success)
        assertEquals("озвучка не запустилась", r.reason)
        verify(exactly = 1) { capture.restoreMusic(12) }
    }

    @Test fun `speak timeout stops tts and returns failure`() = runTest {
        // speaking stuck at true: start-wait (first { it }) resolves immediately;
        // drain (first { !it }) suspends forever. runTest's virtual clock advances
        // SPEAK_TIMEOUT_MS so withTimeoutOrNull fires, stop() must be called and
        // the result must be failure with the expected reason.
        val tts = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns MutableStateFlow(true)
            every { speak(any(), any()) } returns true
        }
        val (actions, _) = makeActions(ttsEngine = tts)
        val r = actions.speak("тест")
        assertFalse(r.success)
        assertEquals("озвучка прервана по таймауту", r.reason)
        verify(exactly = 1) { tts.stop() }
    }

    @Test fun `music duck is restored on cancellation mid-drain`() = runTest {
        val capture = mockk<AudioCapture>(relaxed = true)
        io.mockk.every { capture.duckMusic() } returns 15
        // speaking = true: start-wait (first { it }) completes immediately;
        // drain (first { !it }) suspends forever -- coroutine hangs there until cancelled.
        val tts = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns MutableStateFlow(true)
            every { speak(any(), any()) } returns true
        }
        val (actions, _) = makeActions(ttsEngine = tts, audioCapture = capture)
        val job = launch { actions.speak("тест") }
        testScheduler.runCurrent()    // start coroutine, run until suspended in drain
        job.cancelAndJoin()           // cancel while suspended; finally must fire
        io.mockk.verify(exactly = 1) { capture.restoreMusic(15) }
    }

    // --- Two rules at once: one utterance after another ---

    /** Speech that lasts until [finish]. */
    private class Speech {
        val said = mutableListOf<String>()
        private val playing = MutableStateFlow(false)
        val engine = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns playing
            every { speak(any(), any()) } answers { said += firstArg<String>(); playing.value = true; true }
        }

        fun finish() {
            playing.value = false
        }
    }

    private fun TestScope.saying(actions: VoiceAutomationActions, text: String) = async { actions.speak(text) }.also { runCurrent() }

    @Test fun `two rules at once are both spoken, one after the other`() = runTest {
        val speech = Speech()
        val (actions, _) = makeActions(ttsEngine = speech.engine)
        val first = saying(actions, "раз")
        val second = saying(actions, "два")
        assertEquals("the second waits", listOf("раз"), speech.said)
        speech.finish()
        runCurrent()
        assertEquals(listOf("раз", "два"), speech.said)
        assertTrue(first.isCompleted && !second.isCompleted)
        speech.finish()
        assertEquals(listOf(DispatchResult(true), DispatchResult(true)), listOf(first, second).awaitAll())
    }

    @Test fun `the second rule reads the car after its wait, not before`() = runTest {
        gate = carGate(ageMs = 0)
        val speech = Speech()
        val (actions, _) = makeActions(ttsEngine = speech.engine)
        actions.voiceLanguage = { VoiceLanguage.PL }
        saying(actions, "Zwolnij.")
        val second = saying(actions, "Bateria {bateria}.")
        every { gate.vehicleSnapshot() } returns diParsData(soc = 30)
        speech.finish()
        runCurrent()
        assertEquals(listOf("Zwolnij.", "Bateria 30 procent."), speech.said)
        speech.finish()
        assertTrue(second.await().success)
    }

    @Test fun `a conversation begun during the wait drops the second rule`() = runTest {
        val speech = Speech()
        val (actions, _) = makeActions(ttsEngine = speech.engine)
        saying(actions, "раз")
        val second = saying(actions, "два")
        conversation = true
        speech.finish()
        assertEquals(DispatchResult(false, "идёт голосовая сессия, действие пропущено"), second.await())
        conversation = false
        val third = saying(actions, "три")
        speech.finish()
        assertTrue("the turn is free again", third.await().success)
        assertEquals(listOf("раз", "три"), speech.said)
    }

    @Test fun `a rule waits for its turn 30 seconds and is refused as busy only then`() = runTest {
        val speech = Speech()   // never finished: each utterance is stopped after 30 s
        val (actions, _) = makeActions(ttsEngine = speech.engine)
        // Started apart: the first ends at 30 s, the second waits up to 31 s and the third up to 32 s.
        saying(actions, "раз")
        advanceTimeBy(1_000)
        val second = saying(actions, "два")
        advanceTimeBy(1_000)
        val third = saying(actions, "три")
        advanceTimeBy(29_999)
        runCurrent()
        assertFalse("still waiting after 29.999 s", third.isCompleted)
        assertEquals(DispatchResult(false, "другое голосовое действие ещё выполняется"), third.await())
        assertEquals(32_000L, currentTime)
        assertEquals("the second got its turn meanwhile", listOf("раз", "два"), speech.said)
        second.cancelAndJoin()
    }

    @Test fun `a rule cancelled while waiting or speaking does not hold up the next one`() = runTest {
        val speech = Speech()
        val (actions, _) = makeActions(ttsEngine = speech.engine)
        val first = saying(actions, "раз")
        val waiting = saying(actions, "два")
        val third = saying(actions, "три")
        waiting.cancelAndJoin()
        first.cancelAndJoin()
        runCurrent()
        assertEquals(listOf("раз", "три"), speech.said)
        speech.finish()
        assertTrue(third.await().success)
    }

    @Test fun `refusals follow the app language`() = runTest {
        lang("en")
        val stuck = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns MutableStateFlow(true)
            every { speak(any(), any()) } returns true
        }
        val (playing, _) = makeActions(ttsEngine = stuck)
        // Each utterance is stopped after 30 s, so only the third in the queue runs out of its own 30 s of waiting.
        val ahead = listOf("one", "two").map { text -> launch { playing.speak(text) }.also { advanceTimeBy(1_000) } }
        val reasons = listOf(
            makeActions(voiceEnabled = false).first.speak("x").reason!!,
            makeActions(ttsEnabled = false).first.speak("x").reason!!,
            makeActions(listening = true).first.speak("x").reason!!,
            makeActions().first.speak(" ").reason!!,
            makeActions(ttsEngine = engineSpeaking(false)).first.speak("x").reason!!,
            playing.speak("three").reason!!,
        )
        ahead.forEach { it.cancelAndJoin() }
        val timedOut = makeActions(ttsEngine = stuck).first.speak("x").reason!!

        assertEquals("the voice assistant is off in settings", reasons[0])
        assertEquals("another voice action is still running", reasons[5])
        (reasons + timedOut).forEach { assertFalse(it, it.hasCyrillic()) }
    }

    // --- The card on screen ---

    private class Card(shown: Boolean = true) {
        val said = mutableListOf<String>()
        var ended = 0
        val answer = shown
    }

    private fun VoiceAutomationActions.showOn(card: Card, someoneElses: Boolean = false) {
        isOrbShowing = { someoneElses }
        canShowOrb = { true }
        announce = { card.said += it; card.answer }
        endAnnouncement = { card.ended++ }
    }

    @Test fun `the card shows the spoken text and goes away after it, also when speech failed`() = runTest {
        for (ok in listOf(true, false)) {
            val card = Card()
            val (actions, _) = makeActions(ttsEngine = engineSpeaking(ok))
            actions.showOn(card)
            assertEquals(ok, actions.speak("Zwolnij").success)
            assertEquals(listOf("Zwolnij"), card.said)
            assertEquals(1, card.ended)
        }
    }

    @Test fun `someone else's card is neither replaced nor closed`() = runTest {
        val card = Card()
        val (actions, tts) = makeActions()
        actions.showOn(card, someoneElses = true)
        assertTrue(actions.speak("Zwolnij").success)
        assertTrue(card.said.isEmpty())
        assertEquals(0, card.ended)
        verify(exactly = 1) { tts.speak("Zwolnij", null) }
    }

    @Test fun `a card that did not appear is not closed and the text is still spoken`() = runTest {
        val refused = Card(shown = false)
        val (actions, tts) = makeActions()
        actions.showOn(refused)
        assertTrue(actions.speak("raz").success)
        actions.announce = { error("no window") }
        assertTrue(actions.speak("dwa").success)
        assertEquals(0, refused.ended)
        verify(exactly = 1) { tts.speak("raz", null) }
        verify(exactly = 1) { tts.speak("dwa", null) }
    }

    @Test fun `cancelled mid-speech - the card is closed`() = runTest {
        val card = Card()
        val tts = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns MutableStateFlow(true)
            every { speak(any(), any()) } returns true
        }
        val (actions, _) = makeActions(ttsEngine = tts)
        actions.showOn(card)
        val job = launch { actions.speak("Zwolnij") }
        testScheduler.runCurrent()
        assertEquals(0, card.ended)
        job.cancelAndJoin()
        assertEquals(1, card.ended)
    }

    // --- The language and the {markers} of the rule ---

    @Test fun `a rule is read in the language it is written in, whichever of the two is set`() = runTest {
        for (setting in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val (actions, tts) = makeActions()
            actions.voiceLanguage = { setting }
            actions.speak("Zamknij okna, zaczyna padać")
            actions.speak("Зачиніть вікна, починається дощ")
            verify(exactly = 1) { tts.speak("Zamknij okna, zaczyna padać", VoiceLanguage.PL) }
            verify(exactly = 1) { tts.speak("Зачиніть вікна, починається дощ", VoiceLanguage.UK) }
        }
    }

    private fun carGate(ageMs: Long?, data: DiParsData? = diParsData(soc = 45, windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0)) =
        mockk<VoiceGate> {
            every { snapshotAgeMs() } returns ageMs
            every { vehicleSnapshot() } returns data
            every { rangeKm() } returns 212.0
        }

    @Test fun `markers are filled from a reading up to 30 seconds old`() = runTest {
        gate = carGate(ageMs = 30_000)
        val (actions, tts) = makeActions()
        actions.voiceLanguage = { VoiceLanguage.PL }
        assertTrue(actions.speak("Bateria {bateria}, zasięg {zasięg}.").success)
        verify(exactly = 1) { tts.speak("Bateria 45 procent, zasięg 212 kilometrów.", VoiceLanguage.PL) }
    }

    @Test fun `an old, undated or missing reading is never spoken as the current one`() = runTest {
        for (car in listOf(carGate(ageMs = 30_001), carGate(ageMs = null), carGate(ageMs = 0, data = null))) {
            gate = car
            val (actions, tts) = makeActions()
            val r = actions.speak("Bateria {bateria}.")
            assertFalse(r.success)
            assertEquals("Не сказано: нет свежих данных от машины", r.reason)
            verify(exactly = 0) { tts.speak(any(), any()) }
        }
    }

    @Test fun `an alert about open windows is silent and successful when all are closed`() = runTest {
        val capture = mockk<AudioCapture>(relaxed = true)
        gate = carGate(ageMs = 0)
        val (actions, tts) = makeActions(audioCapture = capture)
        assertEquals(DispatchResult(true), actions.speak("Otwarte: {okna}."))
        verify(exactly = 0) { tts.speak(any(), any()) }
        verify(exactly = 0) { capture.duckMusic() }
    }

    private fun String.hasCyrillic() = any { it in 'Ѐ'..'ӿ' }
}
