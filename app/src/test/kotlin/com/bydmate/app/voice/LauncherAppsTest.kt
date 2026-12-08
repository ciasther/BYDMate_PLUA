package com.bydmate.app.voice

import com.bydmate.app.voice.LauncherApps.Match
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherAppsTest {

    private val apps = listOf(
        "Spotify" to "com.spotify.music",
        "Łowca Mapy" to "pkg.lowca",
        "Żółć" to "pkg.zolc",
        "Mapy Google" to "com.google.maps",
        "Mapy" to "pkg.mapy",
        "Radio" to "pkg.radio",
        "Radio Plus" to "pkg.radioplus",
        "Radio Max" to "pkg.radiomax",
    )

    @Test fun `no app means None and an empty name never matches everything`() {
        assertEquals(Match.None, LauncherApps.match(apps, "netflix"))
        assertEquals(Match.None, LauncherApps.match(apps, ""))
        assertEquals(Match.None, LauncherApps.match(apps, "   "))
        assertEquals(Match.None, LauncherApps.match(emptyList(), "spotify"))
    }

    @Test fun `case is ignored`() {
        assertEquals(Match.Found(apps[0]), LauncherApps.match(apps, "SPOTIFY"))
    }

    @Test fun `diacritics and l with stroke are folded on both sides`() {
        assertEquals(Match.Found(apps[1]), LauncherApps.match(apps, "lowca mapy"))
        assertEquals(Match.Found(apps[1]), LauncherApps.match(apps, "Łowca Mapy"))
        assertEquals(Match.Found(apps[2]), LauncherApps.match(apps, "zolc"))
        assertEquals("lowca", VoiceText.searchKey("Łowca"))
    }

    @Test fun `an exact label beats a longer label that contains it`() {
        assertEquals(Match.Found("Mapy" to "pkg.mapy"), LauncherApps.match(apps, "mapy"))
        assertEquals(Match.Found("Radio" to "pkg.radio"), LauncherApps.match(apps, "radio"))
    }

    @Test fun `a name inside several labels is ambiguous and never guessed`() {
        val m = LauncherApps.match(apps.filter { it.first != "Radio" }, "radio")
        assertTrue(m.toString(), m is Match.Ambiguous)
        assertEquals(setOf("pkg.radioplus", "pkg.radiomax"), (m as Match.Ambiguous).apps.map { it.second }.toSet())
    }

    @Test fun `two apps with the same label are ambiguous`() {
        val twins = listOf("Mapy" to "a", "mapy" to "b")
        assertTrue(LauncherApps.match(twins, "mapy") is Match.Ambiguous)
    }

    @Test fun `a substring of one label is found`() {
        assertEquals(Match.Found(apps[0]), LauncherApps.match(apps, "spot"))
    }

    @Test fun `alias candidates win over labels and the first installed one is taken`() {
        assertEquals(
            Match.Found("Mapy Google" to "com.google.maps"),
            LauncherApps.match(apps, "mapy", candidates = listOf("not.installed", "com.google.maps", "pkg.mapy")),
        )
    }

    @Test fun `alias candidates that are not installed fall back to the label`() {
        assertEquals(
            Match.Found("Mapy" to "pkg.mapy"),
            LauncherApps.match(apps, "mapy", candidates = listOf("not.installed")),
        )
        assertEquals(Match.None, LauncherApps.match(apps, "netflix", candidates = listOf("not.installed")))
    }

    @Test fun `punctuation in a label does not hide it`() {
        assertEquals(Match.Found("YouTube Music!" to "yt"), LauncherApps.match(listOf("YouTube Music!" to "yt"), "youtube music"))
    }

    @Test fun `a needle in the middle of a word does not match`() {
        assertEquals(Match.None, LauncherApps.match(apps, "potify"))
        assertEquals(Match.None, LauncherApps.match(apps, "apy"))
    }

    @Test fun `a needle at the start of a later word matches`() {
        assertEquals(Match.Found(apps[1]), LauncherApps.match(apps.filterNot { it.first.startsWith("Mapy") }, "map"))
        assertEquals(Match.Found(apps[3]), LauncherApps.match(apps, "goog"))
    }

    @Test fun `a tie on a later word start is ambiguous, not a pick`() {
        val m = LauncherApps.match(listOf("Mapy Google" to "a", "Google Maps" to "b"), "goog")
        assertTrue(m.toString(), m is Match.Ambiguous)
    }
}
