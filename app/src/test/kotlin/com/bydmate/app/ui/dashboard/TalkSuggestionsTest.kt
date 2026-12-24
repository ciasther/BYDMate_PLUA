package com.bydmate.app.ui.dashboard

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TalkSuggestionsTest {

    private val fixed = listOf("zimno mi", "puść muzykę", "ile przejadę")
    private fun pl(data: DiParsData?) = TalkSuggestions.of(VoiceLanguage.PL, data)

    @Test fun `without car data or anything to do the fixed phrases are offered`() {
        assertEquals(fixed, pl(null))
        assertEquals(fixed, pl(diParsData()))
        assertEquals(fixed, pl(diParsData(windowFL = 0, exteriorTemp = 20, soc = 80)))
    }

    @Test fun `what the car asks for comes first, three phrases in all`() {
        val data = diParsData(windowRR = 10, exteriorTemp = -3, soc = 10)
        assertEquals(listOf("zamknij okna", "podgrzej kierownicę", "ile przejadę"), pl(data))
        assertEquals(
            listOf("закрий вікна", "підігрій кермо", "скільки проїду"),
            TalkSuggestions.of(VoiceLanguage.UK, data),
        )
    }

    @Test fun `cold starts at 5 degrees and a low battery at 25 percent, never repeating a phrase`() {
        assertEquals("podgrzej kierownicę", pl(diParsData(exteriorTemp = 5)).first())
        assertEquals(fixed, pl(diParsData(exteriorTemp = 6)))
        assertEquals(listOf("ile przejadę", "zimno mi", "puść muzykę"), pl(diParsData(soc = 25)))
        assertEquals(fixed, pl(diParsData(soc = 26)))
    }

    @Test fun `languages without local commands get none`() {
        for (language in VoiceLanguage.entries - setOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            assertTrue(language.name, TalkSuggestions.of(language, diParsData(windowFL = 50)).isEmpty())
        }
    }

    @Test fun `the driver's own phrase stands behind the car's state and before the fixed ones`() {
        val own = "uruchom automatyzację Relaks"
        assertEquals(listOf(own, "zimno mi", "puść muzykę"), TalkSuggestions.of(VoiceLanguage.PL, null, own))
        val cold = diParsData(exteriorTemp = 0)
        assertEquals(listOf("podgrzej kierownicę", own, "zimno mi"), TalkSuggestions.of(VoiceLanguage.PL, cold, own))
        val busy = diParsData(windowFL = 10, exteriorTemp = 0, soc = 10)
        assertEquals(pl(busy), TalkSuggestions.of(VoiceLanguage.PL, busy, own))
        assertTrue(TalkSuggestions.of(VoiceLanguage.EN, null, own).isEmpty())
    }
}
