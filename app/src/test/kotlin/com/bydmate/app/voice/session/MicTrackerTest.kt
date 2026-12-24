package com.bydmate.app.voice.session

import com.bydmate.app.voice.MicPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the strip at the bottom of the card is told about the microphone. */
class MicTrackerTest {

    private var wall = 50_000L
    private val mic = MicTracker { wall }
    private val phase get() = mic.status.value.phase

    private fun opened() = mic.apply { opening(); open() }

    @Test fun `a phrase goes from an opening microphone to a busy one and back to open`() {
        assertEquals(MicPhase.CLOSED, phase)
        mic.opening()
        assertEquals(MicPhase.OPENING, phase)
        mic.open()
        assertEquals(MicPhase.OPEN, phase)
        mic.hearing(true)
        assertEquals(MicPhase.HEARING, phase)
        mic.busy(true)
        assertEquals(MicPhase.BUSY, phase)
        mic.busy(false)
        assertEquals("the voice of the last phrase is over", MicPhase.OPEN, phase)
        mic.close()
        assertEquals(MicPhase.CLOSED, phase)
    }

    @Test fun `the assistant's voice covers everything else and uncovers it when it ends`() {
        opened().busy(true)
        mic.frame(rms = 500.0, gated = true)
        assertEquals(MicPhase.SPEAKING, phase)
        mic.frame(rms = 500.0, gated = false)
        assertEquals(MicPhase.BUSY, phase)
    }

    @Test fun `nothing opens a closed microphone but a new opening`() {
        mic.open()
        assertEquals(MicPhase.CLOSED, phase)
        mic.frame(rms = 9_000.0, gated = false)
        mic.hearing(true)
        assertEquals(MicPhase.CLOSED, phase)
        assertEquals(0f, mic.status.value.level)

        opened().hearing(true)
        mic.opening()
        mic.open()
        assertEquals("a new conversation remembers no voice of the last one", MicPhase.OPEN, phase)
    }

    @Test fun `the countdown is not moved by later ticks and goes away with the first sound of a voice`() {
        opened().countdown(remainingMs = 12_000L, windowMs = 12_000L)
        wall += 1_000
        mic.countdown(remainingMs = 11_500L, windowMs = 12_000L)
        assertEquals(62_000L to 12_000L, mic.status.value.closesAtMs to mic.status.value.windowMs)

        mic.hearing(true)
        assertNull(mic.status.value.closesAtMs)
        mic.countdown(remainingMs = 5_000L, windowMs = 12_000L)
        assertNull("none while somebody speaks", mic.status.value.closesAtMs)
        mic.hearing(false)
        mic.countdown(remainingMs = 5_000L, windowMs = 12_000L)
        assertEquals(wall + 5_000L, mic.status.value.closesAtMs)
    }

    @Test fun `the level rises with the voice and stays between silence and full`() {
        opened()
        repeat(20) { mic.frame(rms = 10.0, gated = false) }
        val quiet = mic.status.value.level
        repeat(20) { mic.frame(rms = 3_000.0, gated = false) }
        val loud = mic.status.value.level
        repeat(20) { mic.frame(rms = 1_000_000.0, gated = false) }
        assertTrue("$quiet $loud", quiet < 0.1f && loud > 0.5f)
        assertTrue(mic.status.value.level in loud..1f)
        repeat(20) { mic.frame(rms = 0.0, gated = false) }
        assertTrue(mic.status.value.level < 0.01f)
    }
}
