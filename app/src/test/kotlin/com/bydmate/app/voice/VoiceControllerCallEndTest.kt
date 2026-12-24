package com.bydmate.app.voice

import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** [VoiceController.endSessionForCall]: ends a running session silently and forgets the pending question, but not what was last done. */
class VoiceControllerCallEndTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun started(): LocalVoiceRig = LocalVoiceRig(VoiceLanguage.PL).also { rigs += it; it.start() }

    private fun LocalVoiceRig.endForCall() {
        controller.endSessionForCall()
        awaitTrue { !controller.sessionActive() }
    }

    @Test fun `a call ends the session with no speech and releases the microphone`() {
        val r = started()
        r.endForCall()

        assertFalse(r.controller.listening.value)
        assertTrue(r.spoken.isEmpty())
        assertTrue(r.actions.isEmpty())
        verify(exactly = 1) { r.audioCapture.restoreMusic(any()) }
        verify(exactly = 0) { r.earcon.fail() }
    }

    @Test fun `without a session a call does nothing and does not throw`() {
        val r = LocalVoiceRig(VoiceLanguage.PL).also { rigs += it }
        r.controller.endSessionForCall()

        assertFalse(r.controller.sessionActive())
        assertTrue(r.spoken.isEmpty())
        verify(exactly = 0) { r.earcon.off() }
        verify(exactly = 0) { r.audioCapture.restoreMusic(any()) }
    }

    @Test fun `a second call end is idempotent`() {
        val r = started()
        r.endForCall()
        r.controller.endSessionForCall()

        assertFalse(r.controller.sessionActive())
        assertTrue(r.spoken.isEmpty())
        verify(exactly = 1) { r.earcon.off() }
    }

    @Test fun `a pending did you mean question is gone after the call`() {
        val r = started()
        r.say("łącz klimatyzację")
        assertEquals(1, r.spoken.size)
        assertTrue("the first utterance ran nothing", r.dispatched.isEmpty())
        r.endForCall()
        val spokenBefore = r.spoken.size

        r.start()
        r.say("tak")
        assertTrue(r.dispatched.isEmpty())
        assertEquals(spokenBefore, r.spoken.count { it.first == r.spoken.first().first })
    }

    @Test fun `a pending number question is gone after the call`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.endForCall()
        r.start()
        r.say("22")

        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `the last step can still be repeated right after a short call`() {
        val r = started()
        r.say("cieplej")
        r.endForCall()
        r.start()
        r.say("jeszcze")

        assertEquals(listOf("设置温度23", "设置温度23"), r.dispatched)
    }
}
