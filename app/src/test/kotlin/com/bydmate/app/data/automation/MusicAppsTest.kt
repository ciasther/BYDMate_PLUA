package com.bydmate.app.data.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicAppsTest {

    @Test fun `only the four known values are a stored choice`() {
        for (ok in listOf("spotify", "ytmusic", "yandex", "active")) assertEquals(ok, MusicApps.chosen(ok))
        for (bad in listOf(null, "", "Spotify", " spotify", "deezer", "youtube")) assertNull("$bad", MusicApps.chosen(bad))
    }

    @Test fun `only Spotify and YouTube Music map to a package`() {
        assertEquals("com.spotify.music", MusicApps.packageOf("spotify"))
        assertEquals("com.google.android.apps.youtube.music", MusicApps.packageOf("ytmusic"))
        for (other in listOf("yandex", "active", "", "SPOTIFY", "deezer")) assertNull(other, MusicApps.packageOf(other))
    }

    @Test fun `local default is Spotify, then YouTube Music, then the active session`() {
        assertEquals("spotify", MusicApps.localDefault { true })
        assertEquals("spotify", MusicApps.localDefault { it == MusicApps.SPOTIFY_PACKAGE })
        assertEquals("ytmusic", MusicApps.localDefault { it == MusicApps.YTMUSIC_PACKAGE })
        assertEquals("active", MusicApps.localDefault { false })
        assertEquals("active", MusicApps.localDefault { it == "ru.yandex.music" })
    }
}
