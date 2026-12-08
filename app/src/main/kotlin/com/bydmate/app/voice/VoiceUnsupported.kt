package com.bydmate.app.voice

/** The features the dictionary recognizes only to say the app does not drive them; the one list of their ids.
 *  Removing an id here makes every dictionary line that uses it fail to load, so both go together. */
internal object VoiceUnsupported {
    private val NAMES: Map<String, Pair<String, String>> = mapOf(
        "high_beam" to ("światła drogowe" to "дальнє світло"),
        "low_beam" to ("światła mijania" to "ближнє світло"),
        "fog_light" to ("światła przeciwmgielne" to "протитуманні фари"),
        "ambient_color" to ("kolor ambientu" to "колір підсвітки"),
        "dual_zone" to ("klimatyzację dwustrefową" to "двозонний клімат"),
        "drl_auto" to ("automatyczne światła dzienne" to "автоматичні денні вогні"),
    )

    fun isKnown(id: String): Boolean = id in NAMES

    fun name(id: String, language: VoiceLanguage): String =
        NAMES.getValue(id).let { if (language == VoiceLanguage.UK) it.second else it.first }

    fun refusalCode(id: String): String = "unsupported:$id"

    fun message(id: String, language: VoiceLanguage): String =
        (if (language == VoiceLanguage.UK) "Цим застосунок не керує: " else "Tym aplikacja nie steruje: ") + name(id, language)
}
