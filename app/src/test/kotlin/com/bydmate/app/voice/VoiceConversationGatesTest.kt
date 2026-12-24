package com.bydmate.app.voice

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.free.KnownNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The dispatcher's own safety decisions, as the driver hears them in a PL/UK conversation. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class VoiceConversationGatesTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext<Application>()
        .also { shadowOf(it).grantPermissions(Manifest.permission.RECORD_AUDIO) }

    /** Answers as the real gate does at [speed]. */
    private fun at(speed: Int?, language: VoiceLanguage = VoiceLanguage.PL, known: Boolean = true) =
        LocalVoiceRig(language, ctx = ctx, snapshot = if (known) diParsData(speed = speed, acTemp = 22) else null).also { r ->
            r.answerTo = { action, _ ->
                ActionDispatcher.speedOnlyBlockReason(action.command, speed)?.let { DispatchResult(false, it.toText(ctx)) } ?: DispatchResult(true)
            }
            r.start()
        }

    @Test fun `the part that is not allowed is told, the rest is done`() {
        for ((language, phrase, said) in listOf(
            Triple(VoiceLanguage.PL, "otwórz bagażnik i zamknij okna", "Bagażnika nie otworzę: auto jedzie"),
            Triple(VoiceLanguage.UK, "відчини багажник і зачини вікна", "Багажник не відчиню: авто їде"),
        )) {
            val r = at(50, language)
            r.say(phrase)
            if (r.controller.question.value != null) r.say(if (language == VoiceLanguage.PL) "tak" else "так")
            assertTrue("$language ${r.dispatched}", "车窗关闭" in r.dispatched)
            assertTrue("$language ${r.spoken}", said in r.spoken.last().first)
            assertTrue(r.controller.state.value is VoiceUiState.Blocked)
            val outcomes = r.journal.entries.value.filter { it.refusal != VoiceRefusal.ASKED }.map { it.outcome }.toSet()
            assertEquals(setOf(VoiceJournalEntry.Outcome.OK, VoiceJournalEntry.Outcome.BLOCKED), outcomes)
            r.stop()
        }
    }

    @Test fun `without car data nothing that opens is even sent`() {
        for (phrase in listOf("otwórz bagażnik", "otwórz okna", "otwórz szyberdach")) {
            val r = at(null, known = false)
            r.say(phrase)
            if (r.controller.question.value != null) r.say("tak")
            assertTrue("$phrase ${r.dispatched}", r.dispatched.isEmpty())
            assertTrue("$phrase ${r.spoken}", "nie znam prędkości" in r.spoken.last().first)
            r.stop()
        }
    }

    private fun install(label: String, pkg: String) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        shadowOf(ctx.packageManager).addResolveInfoForIntent(launcher, ResolveInfo().apply {
            nonLocalizedLabel = label
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "Main"
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            }
        })
    }

    /** Installed once, however many conversations a test has. */
    private val spotify by lazy { "Spotify".also { install(it, "com.spotify.music") } }

    /** A conversation in a car with Spotify installed. */
    private fun withSpotify(language: VoiceLanguage): LocalVoiceRig =
        at(0, language).also { it.names.value = KnownNames(emptyList(), emptyList(), listOf(spotify)) }

    private fun assertCloses(language: VoiceLanguage, phrase: String) {
        val r = withSpotify(language)
        r.say(phrase)
        r.stop()
        assertEquals("$phrase ${r.spoken}", listOf("app_close"), r.actions.map { it.kind })
        assertTrue("com.spotify.music" in r.actions.single().payload.orEmpty())
    }

    @Test fun `an installed application is closed by its name alone`() {
        assertCloses(VoiceLanguage.PL, "zamknij spotify")
    }

    @Test fun `a Latin application name does not turn a Ukrainian sentence into Polish`() {
        assertCloses(VoiceLanguage.UK, "закрий spotify")
    }

    @Test fun `an installed application is closed when called an application`() {
        assertCloses(VoiceLanguage.PL, "zamknij aplikację spotify")
        assertCloses(VoiceLanguage.UK, "закрий програму spotify")
    }

    @Test fun `an application that is not installed is refused, no other one is closed`() {
        val r = withSpotify(VoiceLanguage.PL)
        r.say("zamknij aplikację kalkulator")
        r.stop()
        assertTrue(r.actions.toString(), r.actions.isEmpty())
        assertTrue("told aloud", r.spoken.isNotEmpty())
        assertTrue(r.journal.entries.value.first().outcome != VoiceJournalEntry.Outcome.OK)
    }

    @Test fun `the camera of the car opens by its name when it is there and is never closed`() {
        val talks = mapOf(
            VoiceLanguage.PL to listOf("uruchom kamera", "zamknij aplikację kamera", "Nie widzę aplikacji kamera", "Tej aplikacji nie zamknę, to część auta"),
            VoiceLanguage.UK to listOf("запусти камера", "закрий програму камера", "Не бачу застосунку камера", "Цю програму не закрию, це частина авто"),
        )
        for ((language, talk) in talks) {
            val without = at(0, language)
            without.say(talk[0])
            without.stop()
            assertEquals(talk[2], without.spoken.last().first)
            assertTrue(without.actions.isEmpty())
        }
        install("AVC", "com.byd.avc")
        for ((language, talk) in talks) {
            val r = at(0, language)
            r.say(talk[0])
            assertEquals("${r.spoken}", listOf("app_launch"), r.actions.map { it.kind })
            assertTrue("com.byd.avc" in r.actions.single().payload.orEmpty())
            r.say(talk[1])
            r.stop()
            assertEquals(talk[3], r.spoken.last().first)
            assertEquals("nothing more is sent", 1, r.actions.size)
        }
    }
}
