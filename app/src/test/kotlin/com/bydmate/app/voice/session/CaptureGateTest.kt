package com.bydmate.app.voice.session

import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.SelfEchoFilter
import com.bydmate.app.voice.TtsEngine
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which frames reach the recognizer around the assistant's own voice. */
class CaptureGateTest {

    private var now = 1_000L
    private var audible = false
    private var firstFrames = 0
    private val echo = mockk<SelfEchoFilter>(relaxed = true)
    private val own = OwnSpeech()
    private val mic = MicTracker { now }.apply { opening() }
    private val gate = CaptureGate(SpeechSource(mockk<TtsEngine> { every { audible() } answers { audible } }, echo, own), mic, { now }) {
        firstFrames++
        mic.open()
    }

    private fun frameAt(ms: Long, speaking: Boolean) = run {
        now = ms
        audible = speaking
        gate.mark(ShortArray(16))
    }

    @Test fun `the microphone counts as open from the first frame, once`() {
        assertEquals(MicPhase.OPENING, mic.status.value.phase)
        assertFalse(frameAt(1_000, speaking = false).gated)
        frameAt(1_100, speaking = false)
        assertEquals(1, firstFrames)
        assertEquals(MicPhase.OPEN, mic.status.value.phase)
    }

    @Test fun `the assistant's voice is gated until 200 ms after its end`() {
        frameAt(1_000, speaking = false)
        assertTrue(frameAt(2_000, speaking = true).gated)
        assertEquals(MicPhase.SPEAKING, mic.status.value.phase)
        assertTrue(frameAt(2_199, speaking = false).gated)
        assertFalse(frameAt(2_200, speaking = false).gated)
        assertEquals(MicPhase.OPEN, mic.status.value.phase)
        assertEquals(2_000L, own.lastSeenMs)
        verify(exactly = 1) { echo.onPlaybackEnd() }
    }

    @Test fun `a frame keeps the time it was captured at`() {
        assertEquals(5_432L, frameAt(5_432, speaking = false).capturedAtMs)
    }
}
