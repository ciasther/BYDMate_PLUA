package com.bydmate.app.data.automation

import android.app.Application
import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.util.AppStrings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** `music_app`: Spotify / YouTube Music by payload `app`; a missing app is a failed step, never a silent fallback. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ActionDispatcherMusicAppTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dispatcher = testDispatcher(context = app, appStrings = AppStrings(app))
    private val sentKeys = mutableListOf<Int>()

    init {
        LocalePreferences(app).setLanguage("ru")
        dispatcher.activeMediaControllers = { emptyList() }
    }

    private fun action(payload: String?) = ActionDef(command = "", displayName = "music", kind = "music_app", payload = payload)

    private fun install(pkg: String) {
        val pm = shadowOf(app.packageManager)
        val component = ComponentName(pkg, "$pkg.Main")
        pm.addActivityIfNotPresent(component)
        pm.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
    }

    private fun started(): Intent? = shadowOf(app).nextStartedActivity

    @Test fun `a query plays from search in the chosen app, pinned to its package`() = runTest {
        install(MusicApps.SPOTIFY_PACKAGE)
        val result = dispatcher.dispatch(action("""{"app":"spotify","query":"Dżem Wehikuł czasu"}"""), null)
        assertTrue(result.success)
        val intent = started()!!
        assertEquals(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH, intent.action)
        assertEquals(MusicApps.SPOTIFY_PACKAGE, intent.`package`)
        assertEquals("Dżem Wehikuł czasu", intent.getStringExtra(SearchManager.QUERY))
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test fun `YouTube Music gets its own package`() = runTest {
        install(MusicApps.YTMUSIC_PACKAGE)
        assertTrue(dispatcher.dispatch(action("""{"app":"ytmusic","query":"Океан Ельзи"}"""), null).success)
        val intent = started()!!
        assertEquals(MusicApps.YTMUSIC_PACKAGE, intent.`package`)
        assertEquals("Океан Ельзи", intent.getStringExtra(SearchManager.QUERY))
    }

    @Test fun `an app that is not installed fails and starts nothing, even when the other one is installed`() = runTest {
        install(MusicApps.YTMUSIC_PACKAGE)
        val result = dispatcher.dispatch(action("""{"app":"spotify","query":"x"}"""), null)
        assertFalse(result.success)
        assertEquals("Приложение spotify не установлено", result.reason)
        assertNull("no silent fallback to another player", started())
    }

    @Test fun `no query and no installed app fails the same way`() = runTest {
        val result = dispatcher.dispatch(action("""{"app":"ytmusic"}"""), null)
        assertFalse(result.success)
        assertNull(started())
    }

    @Test fun `an app without a package, an unknown or a missing app and a missing payload are refused`() = runTest {
        install(MusicApps.SPOTIFY_PACKAGE)
        for (payload in listOf("""{"app":"yandex","query":"x"}""", """{"app":"deezer"}""", """{"app":"Spotify"}""", """{"query":"x"}""", """{}""", null)) {
            val result = dispatcher.dispatch(action(payload), null)
            assertFalse("$payload", result.success)
            assertNull("$payload: nothing may start", started())
        }
    }

    @Test fun `a blank query opens the app instead of searching`() = runTest {
        install(MusicApps.SPOTIFY_PACKAGE)
        val result = dispatcher.dispatch(action("""{"app":"spotify","query":"   "}"""), null)
        assertTrue(result.success)
        val intent = started()!!
        assertFalse(intent.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
        assertEquals(MusicApps.SPOTIFY_PACKAGE, intent.component?.packageName)
    }

    @Test fun `opening without a query still succeeds when no session answers the play key`() = runTest {
        install(MusicApps.SPOTIFY_PACKAGE)
        dispatcher.sendMediaKey = { _, key -> sentKeys += key; true }
        val result = dispatcher.dispatch(action("""{"app":"spotify"}"""), null)
        assertTrue(result.success)
        assertEquals(MusicApps.SPOTIFY_PACKAGE, started()!!.component?.packageName)
        assertTrue("no session, so no key", sentKeys.isEmpty())
    }
}
