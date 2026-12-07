package com.bydmate.app.di

import android.content.Context
import android.content.SharedPreferences
import com.bydmate.app.data.local.dao.TripDao
import com.bydmate.app.data.local.entity.TripEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class VoiceModuleGateTest {

    // Strict: the gate must touch the DAO only to read the last trip.
    private val tripDao: TripDao = mockk()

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
        assertFalse(VoiceModule.provideVoiceGate(emptyPrefsContext(), controller, tripDao).closeAfterCommand())
    }

    private fun prefsContext(values: Map<String, Boolean>): Context {
        val prefs = mockk<SharedPreferences> {
            every { getBoolean(any(), any()) } answers { values[firstArg()] ?: secondArg() }
        }
        return mockk { every { getSharedPreferences("voice", Context.MODE_PRIVATE) } returns prefs }
    }

    // The strict context has no other stub: reading the phone-session state would throw.
    @Test fun `a disabled master switch decides without reading the phone session`() {
        val gate = VoiceModule.provideVoiceGate(emptyPrefsContext(), controller, tripDao)
        assertFalse(gate.masterEnabled())
        assertFalse(gate.isEnabled())
    }

    @Test fun `master, tts and close-after-command read their own keys`() {
        val gate = VoiceModule.provideVoiceGate(
            prefsContext(mapOf("voice_enabled" to true, "tts_enabled" to true, "close_after_command" to true)),
            controller,
            tripDao,
        )
        assertTrue(gate.masterEnabled())
        assertTrue(gate.ttsEnabled())
        assertTrue(gate.closeAfterCommand())
        val onlyTts = VoiceModule.provideVoiceGate(prefsContext(mapOf("tts_enabled" to true)), controller, tripDao)
        assertFalse(onlyTts.masterEnabled())
        assertTrue(onlyTts.ttsEnabled())
        assertFalse(onlyTts.closeAfterCommand())
    }

    @Test fun `the last trip is the newest closed one from the DAO and a missing one is null`() = runTest {
        val gate = VoiceModule.provideVoiceGate(emptyPrefsContext(), controller, tripDao)
        val trip = TripEntity(startTs = 1L, endTs = 2L, distanceKm = 12.0)
        coEvery { tripDao.getLastClosed() } returns trip
        assertEquals(trip, gate.lastTrip())
        coEvery { tripDao.getLastClosed() } returns null
        assertNull(gate.lastTrip())
        coVerify(exactly = 2) { tripDao.getLastClosed() }
    }

    @Test fun `a failing DAO is not swallowed by the gate`() = runTest {
        val gate = VoiceModule.provideVoiceGate(emptyPrefsContext(), controller, tripDao)
        coEvery { tripDao.getLastClosed() } throws IllegalStateException("db closed")
        try {
            gate.lastTrip()
            fail("the failure must reach the caller that decides what to say")
        } catch (e: IllegalStateException) {
            assertEquals("db closed", e.message)
        }
    }
}
