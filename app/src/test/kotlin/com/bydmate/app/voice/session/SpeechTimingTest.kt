package com.bydmate.app.voice.session

import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.ContinuousAsrEvent
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceRefusal
import com.bydmate.app.voice.awaitTrue
import com.bydmate.app.voice.guess.FakeGuesser
import com.bydmate.app.voice.guess.Wording
import com.bydmate.app.voice.guess.withPhrases
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a phrase was begun decides what it is: an answer, the assistant's own voice, or speech from before the question. */
class SpeechTimingTest {

    private val rigs = mutableListOf<LocalVoiceRig>()
    private val trunk = "开后备箱"

    private fun started(language: VoiceLanguage) = LocalVoiceRig(language, snapshot = diParsData(speed = 0, acTemp = 22)).also { rigs += it; it.start() }

    @After fun stop() = rigs.forEach { runCatching { it.stop() } }

    /** The driver starts to speak [afterMs] from now. */
    private fun LocalVoiceRig.speechStarts(afterMs: Long) {
        hear(now.get() + afterMs)
        event(ContinuousAsrEvent.SpeechStart)
        awaitTrue { controller.mic.value.phase == MicPhase.HEARING }
    }

    // --- begun before the question ---

    @Test fun `a yes begun before the question confirms nothing, one begun after it does`() {
        for (w in Wording.entries) {
            val r = started(w.language)
            r.speechStarts(afterMs = 10L)
            r.now.addAndGet(500L)
            r.turn { r.controller.runPhrase(w.of("otworz bagaznik prosze cie", "відкрий багажникк")) }
            val asked = r.controller.question.value
            assertNotNull("${r.spoken}", asked)

            r.say(w.yes)
            assertTrue("$w", r.actions.isEmpty())
            assertEquals("the question still waits", asked?.id, r.controller.question.value?.id)

            r.now.addAndGet(1_000L)
            r.speechStarts(afterMs = 10L)
            r.say(w.yes)
            assertEquals("$w", listOf(trunk), r.dispatched)
        }
    }

    @Test fun `a phrase without a speech start does not get the time of the one before it`() {
        for (w in Wording.entries) {
            val r = started(w.language)
            r.speechStarts(afterMs = 10L)
            r.say(w.doubtful)
            assertNotNull("${r.spoken}", r.controller.question.value)
            r.now.addAndGet(1_000L)
            r.say(w.yes)
            assertEquals("$w", listOf("自动空调"), r.dispatched)
        }
    }

    @Test fun `a yes begun while a second courtesy was being recognized confirms, the silent wait moves no time`() {
        for (w in Wording.entries) {
            val r = started(w.language)
            r.say(w.of("otworz bagaznik prosze cie", "відкрий багажникк"))
            val asked = requireNotNull(r.controller.question.value) { "${r.spoken}" }
            r.now.addAndGet(1_000L)
            r.say(w.of("dzięki", "дякую"))
            val spoken = r.spoken.size
            r.now.addAndGet(3_000L)
            r.say(w.of("dzięki", "дякую"), capturedAtMs = r.now.get() - 1_500L)
            assertEquals("$w", asked.id, r.controller.question.value?.id)
            assertEquals("in silence", spoken, r.spoken.size)

            r.speechStarts(afterMs = -1_000L)
            r.say(w.yes, capturedAtMs = null)
            assertEquals("$w", listOf(trunk), r.dispatched)
        }
    }

    // --- its own voice as an answer ---

    /** [text] begun [afterMs] after the assistant fell silent, recognized a second later. */
    private fun LocalVoiceRig.afterItsVoice(text: String, afterMs: Long) {
        speaks()
        now.addAndGet(10L)
        frames.tryEmit(ShortArray(1))
        awaitTrue { echo.isTail(text, startAgeMs = 0L, windowMs = 0L) } // the silence is noted at this very moment
        speechStarts(afterMs)
        now.addAndGet(afterMs + 1_000L)
        say(text, capturedAtMs = null)
    }

    private fun echoIsNoAnswer(w: Wording, ask: (LocalVoiceRig) -> String, answered: (LocalVoiceRig) -> Unit) {
        val r = LocalVoiceRig(w.language).also { rigs += it }
        val store = r.withPhrases()
        r.controller.phraseGuesser = FakeGuesser(w.three)
        r.start()
        val answer = ask(r)
        val asked = requireNotNull(r.controller.question.value) { "${r.spoken}" }
        val saidBefore = r.spoken.size

        r.afterItsVoice(answer, afterMs = 450L)
        assertEquals("$answer ${r.spoken}", VoiceRefusal.ECHO, r.journal.entries.value.first().refusal)
        assertTrue(r.actions.isEmpty())
        assertTrue(runBlocking { store.list() }.isEmpty())
        assertEquals(asked.id, r.controller.question.value?.id)
        assertEquals("not a word about it", saidBefore, r.spoken.size)

        r.afterItsVoice(answer, afterMs = 451L)
        assertNull("$answer ${r.spoken}", r.controller.question.value)
        answered(r)
    }

    @Test fun `the end of a which question heard at once is its echo, later it is the answer`() {
        for (w in Wording.entries) echoIsNoAnswer(w, ask = { r ->
            r.say(w.of("włącz światła", "увімкни світла"))
            r.controller.question.value?.options?.last().orEmpty()
        }) { assertEquals(listOf("打开日行灯"), it.dispatched) }
    }

    @Test fun `the end of a list of offers heard at once is its echo, later it is the choice`() {
        for (w in Wording.entries) echoIsNoAnswer(w, ask = { r ->
            r.say(w.unknown)
            w.of("fotel kierowcy", "сидіння водія")
        }) {
            assertEquals(1, it.dispatched.size)
            assertTrue(it.spoken.last().first, it.spoken.last().first.endsWith(w.remember))
        }
    }

    @Test fun `the no of its own hint heard at once is its echo, later it is a no`() {
        for (w in Wording.entries) echoIsNoAnswer(w, ask = { r ->
            r.controller.phraseGuesser = FakeGuesser()
            r.say(w.doubtful)
            r.say(w.unknown)
            assertTrue("${r.spoken}", r.spoken.last().first.endsWith(w.of("nie", "ні")))
            w.of("nie", "ні")
        }) { assertTrue(it.actions.isEmpty()) }
    }

    // --- the assistant's voice over the driver's ---

    /** The assistant is heard in one frame. */
    private fun LocalVoiceRig.speaks() {
        now.addAndGet(1_000L)
        audibleNow = true
        frames.tryEmit(ShortArray(1))
        awaitTrue { controller.lastSpeakingSeenMs == now.get() }
        audibleNow = false
    }

    @Test fun `one empty frame ends the speech where the assistant starts to be left out, for PL and UK only`() {
        for (language in VoiceLanguage.entries) {
            val each = if (language.localOnly) 1 else 0
            val r = started(language)
            r.speaks()
            r.now.addAndGet(1_000L)
            r.hear(r.now.get())
            assertEquals("$language: nothing was let through before", 0, r.cuts)
            for (time in 1..2) {
                repeat(3) { r.speaks() }
                r.now.addAndGet(1_000L)
                r.hear(r.now.get())
                assertEquals("$language", time * each, r.cuts)
            }
        }
    }

    @Test fun `no empty frame follows once the conversation is stopped`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val r = started(language)
            r.hear(r.now.get())
            r.stop()
            r.audibleNow = true
            r.frames.tryEmit(ShortArray(1))
            Thread.sleep(200)
            assertEquals("$language", 0, r.cuts)
        }
    }
}
