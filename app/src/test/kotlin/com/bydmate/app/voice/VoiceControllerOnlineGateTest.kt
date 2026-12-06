package com.bydmate.app.voice

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.bydmate.app.data.automation.MusicApps
import com.bydmate.app.data.automation.RouteNavigatorUris
import io.mockk.every
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Online actions in [VoiceController]: a missing app is said and nothing is dispatched, media keys go through. */
class VoiceControllerOnlineGateTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun rig(lang: VoiceLanguage, music: String? = null, nothingInstalled: Boolean = true): LocalVoiceRig {
        val prefs = mockk<SharedPreferences>()
        every { prefs.getString(MusicApps.KEY_MUSIC_APP, any()) } returns music
        every { prefs.getString(RouteNavigatorUris.KEY_ROUTE_NAVIGATOR, any()) } returns null
        val pm = mockk<PackageManager>()
        every { pm.getLaunchIntentForPackage(any()) } returns if (nothingInstalled) null else mockk()
        val ctx = mockk<Context>(relaxed = true)
        every { ctx.getSharedPreferences(any(), any()) } returns prefs
        every { ctx.packageManager } returns pm
        return LocalVoiceRig(lang, ctx = ctx).also { rigs += it; it.start() }
    }

    @Test fun `a map search without an installed navigator says so and dispatches nothing`() {
        val r = rig(VoiceLanguage.PL)
        r.say("nawiguj do Warszawy")

        assertTrue(r.spoken.any { it.first.contains("nie jest zainstalowana") })
        assertTrue(r.actions.isEmpty())
    }

    @Test fun `a Ukrainian map search without an installed navigator says so in Ukrainian`() {
        val r = rig(VoiceLanguage.UK)
        r.say("навігуй до Львова")

        assertTrue(r.spoken.any { it.first.contains("не встановлено") })
        assertTrue(r.actions.isEmpty())
    }

    @Test fun `music with a query in the active session asks to choose an app`() {
        val r = rig(VoiceLanguage.PL, music = MusicApps.ACTIVE)
        r.say("zagraj abba")

        assertEquals(1, r.spoken.count { it.first == VoiceLangPack.PL.chooseMusicApp })
        assertTrue(r.actions.isEmpty())
    }

    @Test fun `next track sends the next media key`() {
        val r = rig(VoiceLanguage.PL)
        r.say("dalej")

        assertEquals(listOf("media_key"), r.actions.map { it.kind })
        assertEquals("next", r.actions.single().payload)
    }

    @Test fun `YouTube without the app is missing and dispatches nothing`() {
        val r = rig(VoiceLanguage.PL)
        r.say("znajdź na youtube kotki")

        assertTrue(r.spoken.any { it.first.contains("nie jest zainstalowana") })
        assertTrue(r.actions.isEmpty())
    }
}
