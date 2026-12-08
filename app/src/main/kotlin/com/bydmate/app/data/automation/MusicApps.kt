package com.bydmate.app.data.automation

/** The music app voice "play music" opens: prefs `voice`, key [KEY_MUSIC_APP]. Unset means the language default. */
object MusicApps {
    const val KEY_MUSIC_APP = "music_app"

    const val SPOTIFY = "spotify"
    const val YTMUSIC = "ytmusic"
    const val YANDEX = "yandex"
    const val ACTIVE = "active"

    const val SPOTIFY_PACKAGE = "com.spotify.music"
    const val YTMUSIC_PACKAGE = "com.google.android.apps.youtube.music"

    private val ALL = setOf(SPOTIFY, YTMUSIC, YANDEX, ACTIVE)

    /** The stored value, or null when unset or unknown. */
    fun chosen(value: String?): String? = value?.takeIf { it in ALL }

    fun packageOf(app: String): String? = when (app) {
        SPOTIFY -> SPOTIFY_PACKAGE
        YTMUSIC -> YTMUSIC_PACKAGE
        else -> null
    }

    /** PL/UK default: Spotify, else YouTube Music, else the active media session. */
    fun localDefault(installed: (String) -> Boolean): String = when {
        installed(SPOTIFY_PACKAGE) -> SPOTIFY
        installed(YTMUSIC_PACKAGE) -> YTMUSIC
        else -> ACTIVE
    }
}
