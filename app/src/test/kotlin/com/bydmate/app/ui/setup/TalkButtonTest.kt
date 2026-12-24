package com.bydmate.app.ui.setup

import com.bydmate.app.ui.EntryPointApp
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.assist.AssistEntryPoint
import com.bydmate.app.ui.assist.AssistStarter
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.theme.BYDMateTheme
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceController
import com.bydmate.app.voice.VoiceUiState
import dagger.hilt.internal.GeneratedComponent
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], application = EntryPointApp::class)
class TalkButtonTest {

    private val voiceState = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    private val voice = mockk<VoiceController>(relaxed = true) {
        every { state } returns voiceState
        every { mic } returns MutableStateFlow(MicStatus())
        every { listening } returns MutableStateFlow(false)
        every { endByTouch() } answers { voiceState.value = VoiceUiState.Idle }
    }

    // The microphone is still warming up after the press: the conversation is not listening yet.
    private val starter = mockk<AssistStarter> { every { talk() } answers { voiceState.value = VoiceUiState.Preparing; true } }

    @Test fun `a press while the microphone warms up ends the conversation instead of starting another`() {
        val entry = mockk<AssistEntryPoint>(moreInterfaces = arrayOf(GeneratedComponent::class))
        every { entry.voiceController() } returns voice
        every { entry.assistStarter() } returns starter
        (RuntimeEnvironment.getApplication() as EntryPointApp).entry = entry
        var notReady = 0
        showScreen("pl", WindowSize.HALF, { BYDMateTheme { TalkButton(onNotReady = { notReady++ }) } }) { screen ->
            screen.tap("Mów")
            verify(exactly = 1) { starter.talk() }
            screen.tap("Zakończ")
            verify(exactly = 1) { voice.endByTouch() }
            verify(exactly = 1) { starter.talk() }
            screen.tap("Mów")
            verify(exactly = 2) { starter.talk() }
        }
        assertEquals(0, notReady)
    }
}
