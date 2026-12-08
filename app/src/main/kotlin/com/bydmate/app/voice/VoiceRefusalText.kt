package com.bydmate.app.voice

/** Spoken texts of the PL/UK offline refusals and hints. */
internal object VoiceRefusalText {
    private const val HINT_INTERVAL_MS = 10 * 60 * 1000L

    private fun uk(language: VoiceLanguage) = language == VoiceLanguage.UK

    fun appNotFound(language: VoiceLanguage, name: String): String =
        if (uk(language)) "Не знайшов застосунок $name" else "Nie znalazłem aplikacji $name"

    fun noStore(language: VoiceLanguage): String =
        if (uk(language)) "Не встановлено магазин застосунків" else "Nie zainstalowano sklepu z aplikacjami"

    fun noReason(language: VoiceLanguage): String =
        if (uk(language)) "авто не виконало команду" else "auto nie wykonało polecenia"

    fun hint(language: VoiceLanguage): String =
        if (uk(language)) "Скажи: що я можу сказати" else "Powiedz: co mogę powiedzieć"

    fun openingHelp(language: VoiceLanguage): String =
        if (uk(language)) "Відкриваю список команд" else "Otwieram listę komend"

    /** Lets the "what can I say" hint through once per ten minutes. */
    class HintGate(private val clock: () -> Long) {
        private var lastMs: Long? = null

        @Synchronized
        fun take(): Boolean {
            val now = clock()
            val last = lastMs
            if (last != null && now - last in 0 until HINT_INTERVAL_MS) return false
            lastMs = now
            return true
        }
    }
}
