package com.bydmate.app.voice.session

import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.ContinuousAsrEvent
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.awaitTrue
import com.bydmate.app.voice.guess.FakeGuesser
import com.bydmate.app.voice.guess.Guess
import com.bydmate.app.voice.guess.Wording
import com.bydmate.app.voice.guess.withPhrases
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The driver ends the conversation while a command is on its way to the car. */
class CutShortTest {

    private val rigs = mutableListOf<LocalVoiceRig>()
    private val shut = diParsData(speed = 0, acTemp = 22, windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0)

    private fun started(w: Wording) = LocalVoiceRig(w.language, snapshot = shut).also { rigs += it; it.withPhrases(); it.start() }

    @After fun stop() = rigs.forEach { runCatching { it.stop() } }

    /** [text] is on its way to the car when the key ends the conversation; a new one follows. */
    private fun LocalVoiceRig.cutShort(text: String) {
        val sent = actions.size
        dispatchGate = { awaitCancellation() }
        hear(now.get() + LocalVoiceRig.AFTER_VOICE_MS)
        event(ContinuousAsrEvent.Utterance(text))
        awaitTrue { actions.size > sent }
        stop()
        dispatchGate = {}
        start()
    }

    @Test fun `an undo after a command cut short does not touch what was done before it`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.window)
            r.cutShort(w.climate)
            assertEquals(2, r.dispatched.size)
            r.say(w.undo)
            assertEquals("$w ${r.dispatched}", 2, r.dispatched.size)
            assertEquals(w.of("Tego nie umiem cofnąć", "Цього я не вмію скасувати"), r.spoken.last().first)
        }
    }

    @Test fun `after a mere refusal the earlier thing can still be undone`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.window)
            r.dispatchResult = DispatchResult(false, "nie")
            r.say(w.climate)
            r.dispatchResult = DispatchResult(true)
            r.say(w.undo)
            assertEquals("$w", "主驾打开0", r.dispatched.last())
        }
    }

    @Test fun `the command after a choice cut short is not said to be remembered`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.controller.phraseGuesser = FakeGuesser(listOf(Guess(w.wheel, 0.9f)))
            r.say(w.unknown)
            r.cutShort(w.yes)
            r.say(w.closeWindows)
            assertEquals("车窗关闭", r.dispatched.last())
            assertFalse(r.spoken.last().first, w.remember in r.spoken.last().first)
        }
    }
}
