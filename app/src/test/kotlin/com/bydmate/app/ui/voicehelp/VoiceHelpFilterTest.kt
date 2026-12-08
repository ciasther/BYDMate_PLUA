package com.bydmate.app.ui.voicehelp

import com.bydmate.app.voice.HelpCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceHelpFilterTest {

    private val cats = listOf(
        HelpCategory("Okna", listOf("otwórz okno", "zamknij okna")),
        HelpCategory("Klimat", listOf("włącz klimatyzację", "ustaw 24 stopnie", "otwórz nawiew")),
        HelpCategory("Łódź", listOf("pokaż trasę")),
    )

    @Test fun `blank query keeps everything unchanged`() {
        assertEquals(cats, filterHelp(cats, ""))
        assertEquals(cats, filterHelp(cats, "   "))
        assertEquals(cats, filterHelp(cats, ",."))
    }

    @Test fun `a phrase hit keeps only the matching phrases`() {
        assertEquals(
            listOf(HelpCategory("Okna", listOf("otwórz okno")), HelpCategory("Klimat", listOf("otwórz nawiew"))),
            filterHelp(cats, "otworz"),
        )
    }

    @Test fun `a title hit keeps the whole category`() {
        assertEquals(listOf(cats[1]), filterHelp(cats, "klimat").filter { it.title == "Klimat" })
        assertEquals(cats[1], filterHelp(cats, "KLIMAT").single { it.title == "Klimat" })
    }

    @Test fun `case, diacritics and the stroked l are ignored on both sides`() {
        assertEquals(listOf(cats[2]), filterHelp(cats, "lodz"))
        assertEquals(listOf(cats[2]), filterHelp(cats, "ŁÓDŹ"))
        assertEquals(listOf("włącz klimatyzację"), filterHelp(cats, "wlacz").single().phrases)
    }

    @Test fun `no match gives an empty list, not the full one`() {
        assertTrue(filterHelp(cats, "xyz").isEmpty())
        assertTrue(filterHelp(emptyList(), "okno").isEmpty())
    }

    @Test fun `filter never changes the input order or mutates the input`() {
        val before = cats.map { it.copy(phrases = it.phrases.toList()) }
        filterHelp(cats, "o")
        assertEquals(before, cats)
        assertEquals(listOf("Okna", "Klimat", "Łódź"), filterHelp(cats, "o").map { it.title })
    }

    @Test fun `suggestions follow help order, are distinct and respect the limit`() {
        val many = listOf(HelpCategory("A", (1..20).map { "komenda $it" } + "komenda 1"))
        assertEquals((1..8).map { "komenda $it" }, helpSuggestions(many, ""))
        assertEquals(3, helpSuggestions(many, "komenda", limit = 3).size)
        assertEquals(1, helpSuggestions(many, "komenda 1", limit = 100).count { it == "komenda 1" })
        assertTrue(helpSuggestions(many, "komenda", limit = 0).isEmpty())
    }

    @Test fun `suggestions match phrases only, not titles, and fold diacritics`() {
        assertEquals(listOf("pokaż trasę"), helpSuggestions(cats, "POKAZ"))
        assertTrue(helpSuggestions(cats, "klimat").let { it == listOf("włącz klimatyzację") })
        assertTrue(helpSuggestions(cats, "xyz").isEmpty())
        assertTrue(helpSuggestions(emptyList(), "").isEmpty())
    }
}
