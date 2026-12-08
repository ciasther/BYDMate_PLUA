package com.bydmate.app.voice

import android.media.AudioManager
import com.bydmate.app.ui.widget.WidgetPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneSessionGuardTest {

    private val builtin = WidgetPreferences.BUILTIN_PROJECTION_PACKAGES
    private val user = setOf("org.user.mirror")
    private val all = builtin + user

    private fun session(mode: Int, sdk: Int = 30, pkg: String? = null, packages: Set<String> = all) =
        phoneSessionOf(mode, sdk, pkg, packages)

    @Test fun `call audio modes are a call on every api level`() {
        for (mode in listOf(AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE)) {
            for (sdk in listOf(29, 30, 31)) assertEquals("$mode $sdk", PhoneSession.CALL, session(mode, sdk))
        }
    }

    @Test fun `call screening is a call from api 30 only`() {
        assertNull(session(AudioManager.MODE_CALL_SCREENING, 29))
        assertEquals(PhoneSession.CALL, session(AudioManager.MODE_CALL_SCREENING, 30))
        assertEquals(PhoneSession.CALL, session(AudioManager.MODE_CALL_SCREENING, 31))
    }

    @Test fun `normal mode with no projection app is no session`() {
        for (sdk in listOf(29, 30, 31)) {
            assertNull(session(AudioManager.MODE_NORMAL, sdk))
            assertNull(session(AudioManager.MODE_NORMAL, sdk, pkg = null))
            assertNull(session(AudioManager.MODE_NORMAL, sdk, pkg = "ru.yandex.yandexnavi"))
        }
    }

    @Test fun `builtin and user projection apps in the foreground are a projection`() {
        for (pkg in builtin + user) {
            assertEquals(pkg, PhoneSession.PROJECTION, session(AudioManager.MODE_NORMAL, pkg = pkg))
        }
    }

    @Test fun `a similar package name is not a projection`() {
        for (pkg in listOf("com.shihab.diplay2", "com.shihab.dipla", "com.byd.carplay.ui.x", "COM.SHIHAB.DIPLAY", "", " com.shihab.diplay")) {
            assertNull("«$pkg»", session(AudioManager.MODE_NORMAL, pkg = pkg))
        }
    }

    @Test fun `an empty package list means compatibility off`() {
        assertNull(session(AudioManager.MODE_NORMAL, pkg = "com.shihab.diplay", packages = emptySet()))
    }

    @Test fun `a call wins over a projection`() {
        assertEquals(PhoneSession.CALL, session(AudioManager.MODE_IN_CALL, pkg = "com.shihab.diplay"))
        assertEquals(PhoneSession.CALL, session(AudioManager.MODE_CALL_SCREENING, 30, pkg = "com.byd.carplay.ui"))
    }

    @Test fun `call screening on api 29 does not hide a projection`() {
        assertEquals(PhoneSession.PROJECTION, session(AudioManager.MODE_CALL_SCREENING, 29, pkg = "com.shihab.diplay"))
    }

    @Test fun `unknown audio modes are not a call`() {
        for (mode in listOf(-1, 5, 99)) assertNull("$mode", session(mode))
    }

    @Test fun `voice key treats a projection without key yielding as a call`() {
        assertEquals(PhoneSession.CALL, voiceKeySession(PhoneSession.PROJECTION, yieldKey = false))
        assertEquals(PhoneSession.PROJECTION, voiceKeySession(PhoneSession.PROJECTION, yieldKey = true))
    }

    @Test fun `voice key keeps a call and no session as they are`() {
        for (yieldKey in listOf(true, false)) {
            assertEquals(PhoneSession.CALL, voiceKeySession(PhoneSession.CALL, yieldKey))
            assertNull(voiceKeySession(null, yieldKey))
        }
    }
}
