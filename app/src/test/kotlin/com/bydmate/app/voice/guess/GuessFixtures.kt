package com.bydmate.app.voice.guess

import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceAutomationResolver
import com.bydmate.app.voice.VoiceLanguage
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Always guesses [guesses], or fails with [failure]; remembers what it was asked about. */
internal class FakeGuesser(@Volatile var guesses: List<Guess> = emptyList(), private val failure: Throwable? = null) : PhraseGuesser {
    val asked: MutableList<String> = CopyOnWriteArrayList()

    override fun guess(text: String, language: VoiceLanguage): List<Guess> {
        asked += text
        failure?.let { throw it }
        return guesses
    }
}

/** What is said in one language in these tests. */
internal enum class Wording(
    val language: VoiceLanguage,
    /** Phrases no rule can make anything of. */
    val unknown: String,
    val otherUnknown: String,
) {
    POLISH(VoiceLanguage.PL, "abrakadabra zufus", "brzdęk fikumiku"),
    UKRAINIAN(VoiceLanguage.UK, "абракадабра зуфус", "бздинь фікуміку");

    fun of(pl: String, uk: String): String = if (this == POLISH) pl else uk

    val wheel get() = of("podgrzej kierownicę", "підігрій кермо")
    val climate get() = of("włącz klimatyzację", "увімкни клімат")

    /** Asked about with yes or no before the climate goes on. */
    val doubtful get() = of("łącz klimatyzację", "увімни кондиціонер")

    val seat get() = of("podgrzej fotel", "підігрій сидіння")
    val window get() = of("otwórz okno kierowcy", "відчини вікно водія")
    val battery get() = of("ile mam baterii", "скільки заряду")
    val closeWindows get() = of("zamknij okna", "зачини вікна")
    val undo get() = of("cofnij", "поверни назад")
    val yes get() = of("tak", "так")
    val remember get() = of("Zapamiętam to", "Запам'ятаю це")
    val declined get() = of("Dobrze. Powiedz to inaczej", "Гаразд. Скажіть інакше")
    val still get() = of("Nadal nie rozumiem", "Досі не розумію")

    /** Three different things, none sure. */
    val three get() = listOf(Guess(wheel, 0.5f), Guess(climate, 0.2f), Guess(seat, 0.1f))
}

/** Gives the conversation a store of the driver's own phrases, empty or holding [json]. */
internal fun LocalVoiceRig.withPhrases(json: String = "[]"): VoiceAliasStore {
    val data = ConcurrentHashMap(mapOf(VoiceAliasStore.KEY to json))
    val settings = mockk<SettingsRepository> {
        coEvery { getString(any(), any()) } answers { data[firstArg<String>()] ?: secondArg<String>() }
        coEvery { setString(any(), any()) } answers { data[firstArg<String>()] = secondArg<String>() }
        every { observeString(any()) } returns MutableStateFlow(null)
    }
    val automations = mockk<VoiceAutomationResolver>()
    coEvery { automations.match(any()) } returns null
    return VoiceAliasStore(settings, automations).also(controller::injectAliasStore)
}

/** A store that takes no more phrases. */
internal fun fullStore(): String = JSONArray().apply {
    repeat(VoiceAliasStore.MAX_ALIASES) { put(JSONObject().put("heard", "zwrot numer $it").put("target", "zamknij okna").put("lang", "pl")) }
}.toString()
