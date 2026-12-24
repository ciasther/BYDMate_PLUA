package com.bydmate.app.cluster

import android.app.Application
import android.content.Context
import android.view.KeyEvent
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.voice.VoiceController
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** One press of the voice key starts or ends the conversation once, however long the key is held. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class SteeringWheelVoiceKeyRepeatTest {

    private val voice = mockk<VoiceController>(relaxed = true)
    private val service = Robolectric.buildService(SteeringWheelKeyService::class.java).get().also { s ->
        val entry = mockk<ClusterEntryPoint>(relaxed = true) { every { voiceController() } returns voice }
        SteeringWheelKeyService::class.java.getDeclaredField("cachedEntryPoint").apply { isAccessible = true }.set(s, entry)
        s.applicationContext.getSharedPreferences("voice", Context.MODE_PRIVATE).edit()
            .putBoolean(SettingsRepository.KEY_VOICE_ENABLED, true).commit()
    }

    private fun key(action: Int, repeat: Int): Boolean =
        SteeringWheelKeyService::class.java.getDeclaredMethod("onKeyEvent", KeyEvent::class.java).apply { isAccessible = true }
            .invoke(service, KeyEvent(0L, 0L, action, DEFAULT_VOICE_KEYCODE, repeat)) as Boolean

    @After fun countersOff() = ClusterProcessState.clearKeyCounters()

    @Test fun `a held key counts once and its repeats are swallowed`() {
        assertTrue(key(KeyEvent.ACTION_DOWN, 0))
        for (repeat in 1..5) assertTrue("repeat $repeat reaches no other assistant", key(KeyEvent.ACTION_DOWN, repeat))
        assertTrue(key(KeyEvent.ACTION_UP, 0))
        verify(exactly = 1) { voice.onPttPressed() }

        key(KeyEvent.ACTION_DOWN, 0)
        verify(exactly = 2) { voice.onPttPressed() }
    }
}
