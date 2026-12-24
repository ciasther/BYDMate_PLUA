package com.bydmate.app.voice.session

import com.bydmate.app.voice.ContinuousAsrEvent
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a session makes of the recognizer's events, and how long it waits ([ListenWindow]). */
class SessionEventsTest {

    private class Session(language: VoiceLanguage) : SessionEvents.Host {
        val mic = MicTracker { 0L }.apply { opening(); open() }
        val shown = mutableListOf<String>()
        override var inTurn = false
        override var asking = false
        override fun showWaiting() { shown += "waiting" }
        override fun showRecognizing() { shown += "recognizing" }
        val events = SessionEvents(language, mic, this)

        fun silence(ms: Long) = events.on(ContinuousAsrEvent.SilenceTick(ms))

        /** A phrase was carried out; the recognizer's silence starts from zero after it. */
        fun turn(speech: String = "zamknij okna") {
            events.on(ContinuousAsrEvent.SpeechStart)
            events.on(ContinuousAsrEvent.Utterance(speech))
            events.turnOver(restarts = speech.isNotBlank())
        }

        /** [ms] of sound without a tick: somebody makes a noise. */
        fun noise(ms: Long) = events.onFrame(gated = false, samples = (ms * 16).toInt())
    }

    private val local = listOf(VoiceLanguage.PL, VoiceLanguage.UK)

    // --- how long it waits ---

    @Test fun `PL and UK wait 12 s for the first phrase, 10 s for the next one and 15 s for an answer`() {
        for (language in local) {
            val first = Session(language)
            assertFalse(first.silence(11_999))
            assertTrue(first.silence(12_000))

            val next = Session(language)
            next.turn()
            assertFalse(next.silence(100))
            assertFalse(next.silence(9_999))
            assertTrue(next.silence(10_100))

            val answer = Session(language)
            answer.asking = true
            answer.turn()
            assertFalse(answer.silence(100))
            assertFalse(answer.silence(14_999))
            assertTrue(answer.silence(15_100))
        }
    }

    @Test fun `other languages wait 30 s all the time`() {
        for (language in listOf(VoiceLanguage.RU, VoiceLanguage.EN, VoiceLanguage.DE)) {
            val s = Session(language)
            assertFalse(s.silence(29_999))
            assertTrue(s.silence(30_000))
        }
    }

    @Test fun `noise without words never keeps a local session longer than twice its window`() {
        val s = Session(VoiceLanguage.PL)
        repeat(23) {
            s.noise(1_000)
            s.events.on(ContinuousAsrEvent.SpeechStart)
            assertFalse("after ${it + 1} s", s.events.on(ContinuousAsrEvent.NothingRecognized))
        }
        s.noise(1_000)
        assertTrue("after 24 s", s.events.on(ContinuousAsrEvent.NothingRecognized))
    }

    @Test fun `a turn costs the driver no time, however long it takes`() {
        val s = Session(VoiceLanguage.UK)
        s.silence(8_000)
        s.inTurn = true
        assertFalse(s.silence(60_000))
        s.inTurn = false
        s.events.turnOver(restarts = true)
        assertFalse(s.silence(60_100))
        assertFalse(s.silence(69_999))
        assertTrue(s.silence(70_000))
    }

    @Test fun `the time starts when the microphone opens after the assistant's own voice`() {
        val s = Session(VoiceLanguage.PL)
        s.silence(11_000)
        assertFalse("its own voice is not listened to", s.events.onFrame(gated = true, samples = 1_600))
        assertTrue(s.events.onFrame(gated = false, samples = 1_600))
        assertFalse(s.silence(22_900))
        assertTrue(s.silence(23_000))
    }

    @Test fun `only PL and UK cut the speech, once, where the assistant's voice starts to be left out`() {
        val gated = listOf(true, false, true, true, false, false, true)
        fun cuts(language: VoiceLanguage) = Session(language).events.let { events ->
            gated.map { events.onFrame(it, samples = 1_600); events.cutsSpeech }
        }
        for (language in local) assertEquals("$language", listOf(false, false, true, false, false, false, true), cuts(language))
        for (language in VoiceLanguage.entries - local.toSet()) assertEquals("$language", gated.map { false }, cuts(language))
    }

    // --- what the card shows ---

    @Test fun `a noise that held no words leaves the microphone open, not hearing for ever`() {
        val s = Session(VoiceLanguage.PL)
        s.events.on(ContinuousAsrEvent.SpeechStart)
        assertEquals(MicPhase.HEARING, s.mic.status.value.phase)
        s.events.on(ContinuousAsrEvent.Decoding)
        assertEquals(MicPhase.BUSY, s.mic.status.value.phase)
        s.events.on(ContinuousAsrEvent.NothingRecognized)
        assertEquals(MicPhase.OPEN, s.mic.status.value.phase)
        assertEquals(listOf("waiting", "recognizing", "waiting"), s.shown)
    }

    @Test fun `a voice that ends without decoding is over with the next silence`() {
        val s = Session(VoiceLanguage.PL)
        s.events.on(ContinuousAsrEvent.SpeechStart)
        s.silence(500)
        assertEquals(MicPhase.OPEN, s.mic.status.value.phase)
    }

    @Test fun `a failed decode waits for the driver again`() {
        val s = Session(VoiceLanguage.DE)
        s.events.on(ContinuousAsrEvent.Decoding)
        s.events.on(ContinuousAsrEvent.DecodeFailed("timeout"))
        assertEquals(MicPhase.OPEN, s.mic.status.value.phase)
        assertEquals("waiting", s.shown.last())
    }

    @Test fun `while a phrase is carried out the recognizer changes nothing on the card`() {
        val s = Session(VoiceLanguage.PL)
        s.inTurn = true
        s.mic.busy(true)
        for (event in listOf(ContinuousAsrEvent.SpeechStart, ContinuousAsrEvent.Decoding, ContinuousAsrEvent.NothingRecognized)) {
            assertFalse(s.events.on(event))
        }
        assertTrue(s.shown.isEmpty())
        assertEquals(MicPhase.BUSY, s.mic.status.value.phase)
    }

    @Test fun `only noise is told apart from a session with phrases or without any sound`() {
        val quiet = Session(VoiceLanguage.PL)
        quiet.silence(1_000)
        assertFalse(quiet.events.heardOnlyNoise)
        val noisy = Session(VoiceLanguage.PL)
        noisy.events.on(ContinuousAsrEvent.SpeechStart)
        assertTrue(noisy.events.heardOnlyNoise)
        noisy.turn()
        assertFalse(noisy.events.heardOnlyNoise)
    }
}
