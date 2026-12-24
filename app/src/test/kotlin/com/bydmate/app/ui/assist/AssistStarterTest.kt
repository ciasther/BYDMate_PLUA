package com.bydmate.app.ui.assist

import com.bydmate.app.voice.ContinuousAsr
import com.bydmate.app.voice.VoiceController
import com.bydmate.app.voice.VoiceGate
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistStarterTest {

    private var enabled = true
    private var speechFiles = true
    private val voice = mockk<VoiceController>(relaxed = true)
    private val starter = AssistStarter(
        voice,
        mockk<VoiceGate> { every { masterEnabled() } answers { enabled } },
        mockk<ContinuousAsr> { every { isReady() } answers { speechFiles } },
    )

    @Test fun `ready - the button talks and a suggestion runs as spoken`() {
        assertTrue(starter.talk())
        assertTrue(starter.say("zamknij okna"))
        verify(exactly = 1) { voice.onPttPressed() }
        verify(exactly = 1) { voice.runPhrase("zamknij okna") }
    }

    @Test fun `switched off or without speech files nothing starts, and works once that is fixed`() {
        for ((on, files) in listOf(false to true, true to false, false to false)) {
            enabled = on
            speechFiles = files
            assertFalse(starter.isReady())
            assertFalse(starter.talk())
            assertFalse(starter.say("zamknij okna"))
        }
        verify(exactly = 0) { voice.onPttPressed() }
        verify(exactly = 0) { voice.runPhrase(any()) }

        enabled = true
        speechFiles = true
        assertTrue(starter.talk())
        verify(exactly = 1) { voice.onPttPressed() }
    }

    @Test fun `missing speech files leave the assistant switched on`() {
        speechFiles = false
        assertTrue(starter.isEnabled())
        assertFalse(starter.isReady())
    }
}
