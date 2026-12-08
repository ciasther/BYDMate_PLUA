package com.bydmate.app.data.settings

import com.bydmate.app.voice.VoiceLanguage

/** What «regional settings» sets for an app language: currency and assistant language; units are km and bar. */
enum class RegionalPreset(val appLanguage: String, val currency: String, val voiceLanguage: VoiceLanguage) {
    POLAND("pl", "PLN", VoiceLanguage.PL),
    UKRAINE("uk", "UAH", VoiceLanguage.UK);

    companion object {
        fun forLanguage(lang: String): RegionalPreset? = entries.firstOrNull { it.appLanguage == lang }
    }
}
