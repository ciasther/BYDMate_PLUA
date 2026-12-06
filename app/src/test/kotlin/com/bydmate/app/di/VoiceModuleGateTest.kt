package com.bydmate.app.di

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceModuleGateTest {

    // Strict: building the gate or reading prefs must not resolve the controller.
    private val controller: javax.inject.Provider<com.bydmate.app.voice.VoiceController> = mockk()

    /** Empty prefs file: every read returns the default the caller passes. */
    private fun emptyPrefsContext(): Context {
        val prefs = mockk<SharedPreferences> {
            every { getBoolean(any(), any()) } answers { secondArg() }
        }
        return mockk { every { getSharedPreferences("voice", Context.MODE_PRIVATE) } returns prefs }
    }

    @Test fun `close after command is off on a fresh install`() {
        assertFalse(VoiceModule.provideVoiceGate(emptyPrefsContext(), controller).closeAfterCommand())
    }

    private fun prefsContext(values: Map<String, Boolean>): Context {
        val prefs = mockk<SharedPreferences> {
            every { getBoolean(any(), any()) } answers { values[firstArg()] ?: secondArg() }
        }
        return mockk { every { getSharedPreferences("voice", Context.MODE_PRIVATE) } returns prefs }
    }

    // The strict context has no other stub: reading the phone-session state would throw.
    @Test fun `a disabled master switch decides without reading the phone session`() {
        val gate = VoiceModule.provideVoiceGate(emptyPrefsContext(), controller)
        assertFalse(gate.masterEnabled())
        assertFalse(gate.isEnabled())
    }

    @Test fun `master, tts and close-after-command read their own keys`() {
        val gate = VoiceModule.provideVoiceGate(
            prefsContext(mapOf("voice_enabled" to true, "tts_enabled" to true, "close_after_command" to true)),
            controller,
        )
        assertTrue(gate.masterEnabled())
        assertTrue(gate.ttsEnabled())
        assertTrue(gate.closeAfterCommand())
        val onlyTts = VoiceModule.provideVoiceGate(prefsContext(mapOf("tts_enabled" to true)), controller)
        assertFalse(onlyTts.masterEnabled())
        assertTrue(onlyTts.ttsEnabled())
        assertFalse(onlyTts.closeAfterCommand())
    }
}
