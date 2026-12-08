package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceRefusalTextTest {

    private val tenMin = 10 * 60 * 1000L

    @Test fun `hint lets the first call through and blocks until ten minutes pass`() {
        var now = 1_000L
        val gate = VoiceRefusalText.HintGate { now }
        assertTrue(gate.take())
        assertFalse(gate.take())
        now += tenMin - 1
        assertFalse("one ms before the border", gate.take())
        now += 1
        assertTrue("exactly ten minutes", gate.take())
        assertFalse("the window restarts from the last hint", gate.take())
        now += tenMin - 1
        assertFalse(gate.take())
    }

    @Test fun `a blocked take does not extend the window`() {
        var now = 0L
        val gate = VoiceRefusalText.HintGate { now }
        assertTrue(gate.take())
        now = tenMin / 2
        assertFalse(gate.take())
        now = tenMin
        assertTrue(gate.take())
    }

    @Test fun `a clock that goes back does not lock the hint for good`() {
        var now = 5 * tenMin
        val gate = VoiceRefusalText.HintGate { now }
        assertTrue(gate.take())
        now = 0
        assertTrue(gate.take())
    }

    @Test fun `texts differ per language and carry the name`() {
        assertEquals("Nie znalazłem aplikacji Waze", VoiceRefusalText.appNotFound(VoiceLanguage.PL, "Waze"))
        assertEquals("Не знайшов застосунок Waze", VoiceRefusalText.appNotFound(VoiceLanguage.UK, "Waze"))
        assertNotEquals(VoiceRefusalText.noStore(VoiceLanguage.PL), VoiceRefusalText.noStore(VoiceLanguage.UK))
        assertNotEquals(VoiceRefusalText.noReason(VoiceLanguage.PL), VoiceRefusalText.noReason(VoiceLanguage.UK))
        assertNotEquals(VoiceRefusalText.hint(VoiceLanguage.PL), VoiceRefusalText.hint(VoiceLanguage.UK))
        assertNotEquals(VoiceRefusalText.openingHelp(VoiceLanguage.PL), VoiceRefusalText.openingHelp(VoiceLanguage.UK))
    }

    @Test fun `the hint tells the phrase the help command understands`() {
        for (lang in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val phrase = VoiceRefusalText.hint(lang).substringAfter(": ")
            val parsed = NluParser.parse(phrase, fuzzy = false, language = lang)
            assertEquals("$lang: $phrase", ParseResult.Help, parsed)
        }
    }
}
