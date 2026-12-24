package com.bydmate.app.ui.assist

import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.free.KnownNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnPhrasesTest {

    private fun phrases(language: VoiceLanguage, rules: List<String> = emptyList(), places: List<String> = emptyList()) =
        OwnPhrases(KnownNames(places = places, rules = rules), language)

    @Test fun `automations and places are offered by name in Polish`() {
        val own = phrases(VoiceLanguage.PL, listOf("Wieczorny relaks", "Myjnia"), listOf("Babcia"))
        assertEquals(listOf("uruchom automatyzację Wieczorny relaks", "uruchom automatyzację Myjnia"), own.rules())
        assertEquals(listOf("nawiguj: Babcia"), own.places())
    }

    @Test fun `automations and places are offered by name in Ukrainian`() {
        val own = phrases(VoiceLanguage.UK, listOf("Вечірній відпочинок", "Мийка"), listOf("Бабуся"))
        assertEquals(listOf("запусти автоматизацію Вечірній відпочинок", "запусти автоматизацію Мийка"), own.rules())
        assertEquals(listOf("навігуй: Бабуся"), own.places())
    }

    @Test fun `home and work are offered although they are understood as shortcuts`() {
        assertEquals(listOf("nawiguj: Dom", "nawiguj: Praca"), phrases(VoiceLanguage.PL, places = listOf("Dom", "Praca")).places())
        assertEquals(listOf("навігуй: Дім", "навігуй: Робота"), phrases(VoiceLanguage.UK, places = listOf("Дім", "Робота")).places())
    }

    @Test fun `six at most, fewer on request, in the driver's order`() {
        val names = listOf("Relaks", "Myjnia", "Wyjazd", "Garaż", "Biwak", "Lotnisko", "Teatr")
        val own = phrases(VoiceLanguage.PL, names, names)
        assertEquals(names.take(6).map { "uruchom automatyzację $it" }, own.rules())
        assertEquals(names.take(6).map { "nawiguj: $it" }, own.places())
        assertEquals(listOf("uruchom automatyzację Relaks"), own.rules(limit = 1))
    }

    @Test fun `a name the assistant cannot hear is left out and takes no place in the limit`() {
        val names = listOf("", "!!!", "Myjnia")
        val own = phrases(VoiceLanguage.PL, names, names)
        assertEquals(listOf("uruchom automatyzację Myjnia"), own.rules(limit = 1))
        assertEquals(listOf("nawiguj: Myjnia"), own.places(limit = 1))
    }

    @Test fun `nothing without names or in another language`() {
        assertTrue(phrases(VoiceLanguage.PL).run { rules() + places() }.isEmpty())
        for (language in VoiceLanguage.entries.filterNot { it.localOnly }) {
            val own = phrases(language, listOf("Myjnia"), listOf("Dom"))
            assertTrue(language.name, (own.rules() + own.places()).isEmpty())
        }
    }
}
