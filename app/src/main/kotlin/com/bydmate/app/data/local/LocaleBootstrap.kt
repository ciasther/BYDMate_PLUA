package com.bydmate.app.data.local

/**
 * App language when nothing is stored yet. An install that already finished the setup is an old
 * Russian-only version updating, so it keeps Russian. A fresh install is Ukrainian on a Ukrainian
 * system and Polish on any other: DiLink head units ship with zh/en system locales only.
 */
fun decideLanguage(setupCompleted: Boolean, systemLanguage: String): String = when {
    setupCompleted -> "ru"
    systemLanguage == "uk" -> "uk"
    else -> "pl"
}

/**
 * Assistant language to store at start, or null to leave things as they are. Polish and Ukrainian
 * apps get their own assistant when none was ever chosen; elsewhere a missing choice means Russian.
 */
fun voiceLanguageToStore(storedVoiceLanguage: String?, appLanguage: String): String? =
    appLanguage.takeIf { storedVoiceLanguage == null && (it == "pl" || it == "uk") }
