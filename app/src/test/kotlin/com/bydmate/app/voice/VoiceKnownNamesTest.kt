package com.bydmate.app.voice

import android.app.Application
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import com.bydmate.app.data.local.dao.RuleDao
import com.bydmate.app.data.local.entity.PlaceEntity
import com.bydmate.app.data.local.entity.RuleEntity
import com.bydmate.app.data.repository.PlaceRepository
import com.bydmate.app.voice.free.KnownNames
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Robolectric: the launcher query builds a real Intent. The driver's own names: what the assistant knows and what the recognizer is helped to hear. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], application = Application::class)
class VoiceKnownNamesTest {

    private val places = mockk<PlaceRepository>()
    private val rules = mockk<RuleDao>()
    private val packages = mockk<PackageManager>()
    private val hotwords = AsrHotwords()
    private val known = VoiceKnownNames(places, rules, mockk<Context> { every { packageManager } returns packages }, hotwords)

    private fun places(vararg names: String) = coEvery { places.getAllSnapshot() } returns names.map { PlaceEntity(name = it, lat = 0.0, lon = 0.0) }
    private fun rules(vararg names: String) = coEvery { rules.getEnabled() } returns names.map { name -> mockk<RuleEntity> { every { this@mockk.name } returns name } }
    private fun apps(vararg names: String) = every { packages.queryIntentActivities(any(), any<Int>()) } returns names.map { label ->
        ResolveInfo().apply {
            nonLocalizedLabel = label
            activityInfo = ActivityInfo().apply { packageName = "pkg.$label"; applicationInfo = ApplicationInfo() }
        }
    }

    @Test fun `places, enabled automations and apps are known by their trimmed names, once each`() = runTest {
        places(" Działka ", "Działka", " ")
        rules("Wieczór")
        apps("Spotify")
        assertEquals(KnownNames.NONE, known.names.value)
        known.refresh()

        assertEquals(KnownNames(listOf("Działka"), listOf("Wieczór"), listOf("Spotify")), known.names.value)
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val words = hotwords.words(language).split("/")
            assertTrue("$language", words.containsAll(listOf("działka", "wieczór", "spotify")))
        }
    }

    @Test fun `a list that cannot be read keeps its last names and the others go on`() = runTest {
        places("Działka")
        rules("Wieczór")
        apps("Spotify")
        known.refresh()

        coEvery { places.getAllSnapshot() } throws IllegalStateException("db closed")
        rules("Poranek")
        every { packages.queryIntentActivities(any(), any<Int>()) } throws SecurityException("no")
        known.refresh()

        assertEquals(KnownNames(listOf("Działka"), listOf("Poranek"), listOf("Spotify")), known.names.value)
        val words = hotwords.words(VoiceLanguage.PL).split("/")
        assertTrue("działka" in words && "poranek" in words)
        assertTrue("a removed name is no longer listened for", "wieczór" !in words)
    }

    @Test fun `a removed place is forgotten`() = runTest {
        places("Działka")
        rules()
        apps()
        known.refresh()
        places()
        known.refresh()
        assertTrue(known.names.value.places.isEmpty())
    }
}
