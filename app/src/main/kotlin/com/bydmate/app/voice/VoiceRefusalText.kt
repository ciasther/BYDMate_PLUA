package com.bydmate.app.voice

/** Spoken texts of the PL/UK offline refusals and hints. */
internal object VoiceRefusalText {
    private const val HINT_INTERVAL_MS = 10 * 60 * 1000L

    private fun uk(language: VoiceLanguage) = language == VoiceLanguage.UK

    fun appNotFound(language: VoiceLanguage, name: String): String =
        if (uk(language)) "Не бачу застосунку $name" else "Nie widzę aplikacji $name"

    /** Closing an app is a forced stop: the rear camera or the phone must not go that way. */
    fun carPartStays(language: VoiceLanguage): String =
        if (uk(language)) "Цю програму не закрию, це частина авто" else "Tej aplikacji nie zamknę, to część auta"

    fun navigatorNotOpen(language: VoiceLanguage): String =
        if (uk(language)) "Навігацію не ввімкнено" else "Nawigacja nie jest włączona"

    fun noStore(language: VoiceLanguage): String =
        if (uk(language)) "Немає магазину застосунків" else "Nie ma sklepu z aplikacjami"

    fun noReason(language: VoiceLanguage): String =
        if (uk(language)) "авто цього не виконало" else "auto tego nie wykonało"

    /** The example is never among the last four words: repeated at once, it would pass for an echo ([SelfEchoFilter.isTail]). */
    fun hint(language: VoiceLanguage): String =
        if (uk(language)) "Скажіть, наприклад: трохи тепліше. Можна говорити своїми словами"
        else "Powiedz na przykład: trochę cieplej. Możesz mówić po swojemu"

    fun openingHelp(language: VoiceLanguage): String =
        if (uk(language)) "Показую, що можна сказати" else "Pokazuję, co możesz powiedzieć"

    /** Lets the "say it your way" hint through once per ten minutes. */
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
