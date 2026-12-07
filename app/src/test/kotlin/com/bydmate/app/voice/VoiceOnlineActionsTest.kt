package com.bydmate.app.voice

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.bydmate.app.data.automation.MusicApps
import com.bydmate.app.data.automation.RouteNavigatorUris
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceOnlineActionsTest {

    private fun actions(installed: Set<String>, music: String? = null, navigator: String? = null): VoiceOnlineActions {
        val prefs = mockk<SharedPreferences>()
        every { prefs.getString(MusicApps.KEY_MUSIC_APP, any()) } returns music
        every { prefs.getString(RouteNavigatorUris.KEY_ROUTE_NAVIGATOR, any()) } returns navigator
        val pm = mockk<PackageManager>()
        every { pm.getLaunchIntentForPackage(any()) } answers {
            if (firstArg<String>() in installed) mockk<Intent>() else null
        }
        val ctx = mockk<Context>()
        every { ctx.getSharedPreferences(any(), any()) } returns prefs
        every { ctx.packageManager } returns pm
        return VoiceOnlineActions(ctx)
    }

    private val pl = VoiceLanguage.PL

    @Test fun `media next and prev map to media_key payloads`() {
        val next = actions(emptySet()).plan(ParseResult.Media("next"), pl) as VoiceOnlineActions.Plan.Run
        assertEquals("media_key", next.action.kind)
        assertEquals("next", next.action.payload)
        val prev = actions(emptySet()).plan(ParseResult.Media("prev"), pl) as VoiceOnlineActions.Plan.Run
        assertEquals("previous", prev.action.payload)
        val pause = actions(emptySet()).plan(ParseResult.Media("pause"), pl) as VoiceOnlineActions.Plan.Run
        assertEquals("pause", pause.action.payload)
    }

    private fun searchPayload(go: Boolean): org.json.JSONObject {
        val plan = actions(setOf(RouteNavigatorUris.WAZE_PACKAGE), navigator = RouteNavigatorUris.WAZE)
            .plan(ParseResult.NavigateSearch("kraków", go), pl) as VoiceOnlineActions.Plan.Run
        return org.json.JSONObject(plan.action.payload.orEmpty())
    }

    @Test fun `a route search sets go and a map search does not`() {
        val route = searchPayload(go = true)
        assertTrue(route.optBoolean("go", false))
        assertEquals("kraków", route.getString("query"))
        val map = searchPayload(go = false)
        assertTrue(!map.has("go"))
        assertEquals("kraków", map.getString("query"))
    }

    @Test fun `search without any installed navigator is missing and never a silent fallback`() {
        val plan = actions(emptySet(), navigator = RouteNavigatorUris.YANDEX).plan(ParseResult.NavigateSearch("warszawa", true), pl)
        assertTrue(plan is VoiceOnlineActions.Plan.Missing)
        assertEquals(RouteNavigatorUris.YANDEX, (plan as VoiceOnlineActions.Plan.Missing).app)
    }

    @Test fun `search with the chosen navigator not installed stays missing even if another is installed`() {
        val installedAny = setOf(RouteNavigatorUris.GMAPS_PACKAGE)
        val plan = actions(installedAny, navigator = RouteNavigatorUris.WAZE).plan(ParseResult.NavigateSearch("kraków", true), pl)
        assertTrue(plan is VoiceOnlineActions.Plan.Missing)
        assertEquals(RouteNavigatorUris.WAZE, (plan as VoiceOnlineActions.Plan.Missing).app)
    }

    @Test fun `active session with a query asks to choose a music app, without one it plays`() {
        val a = actions(emptySet(), music = MusicApps.ACTIVE)
        assertTrue(a.plan(ParseResult.PlayMusic("abba", null), pl) is VoiceOnlineActions.Plan.ChooseMusicApp)
        val run = a.plan(ParseResult.Music, pl) as VoiceOnlineActions.Plan.Run
        assertEquals("media_key", run.action.kind)
        assertEquals("play", run.action.payload)
    }

    @Test fun `a named music app that is not installed is missing`() {
        val plan = actions(emptySet()).plan(ParseResult.PlayMusic("abba", MusicApps.SPOTIFY), pl)
        assertEquals(MusicApps.SPOTIFY, (plan as VoiceOnlineActions.Plan.Missing).app)
    }

    @Test fun `an installed music app runs with the query and closes the session`() {
        val plan = actions(setOf(MusicApps.SPOTIFY_PACKAGE)).plan(ParseResult.PlayMusic("abba", null), pl)
        val run = plan as VoiceOnlineActions.Plan.Run
        assertEquals("music_app", run.action.kind)
        assertTrue(run.action.payload.orEmpty().contains("abba"))
        assertTrue(run.closeSession)
    }

    @Test fun `youtube without the app is missing`() {
        val plan = actions(emptySet()).plan(ParseResult.YouTube("koty"), pl)
        assertEquals("youtube", (plan as VoiceOnlineActions.Plan.Missing).app)
    }

    @Test fun `results that are not online give no plan`() {
        assertNull(actions(emptySet()).plan(ParseResult.Unrecognized, pl))
        assertNull(actions(emptySet()).plan(ParseResult.Command("双闪打开"), pl))
    }
}
