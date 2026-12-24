package com.bydmate.app.ui.voicehelp

import com.bydmate.app.voice.HelpCategory
import com.bydmate.app.voice.VoiceHelp
import com.bydmate.app.voice.VoiceLanguage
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

    // An example needs an earlier command or a name of the user's own: it cannot be run by itself.
    @Test fun `example phrases are shown by the filter but never suggested`() {
        val withExample = listOf(HelpCategory("Rozmowa", listOf("zamknij okna", "z tyłu też", "cofnij to"), examples = setOf("z tyłu też")))
        assertEquals(listOf("zamknij okna", "cofnij to"), helpSuggestions(withExample, ""))
        assertTrue(helpSuggestions(withExample, "z tyłu").isEmpty())
        val filtered = filterHelp(withExample, "z tyłu").single()
        assertEquals(listOf("z tyłu też"), filtered.phrases)
        assertTrue("still marked as an example", "z tyłu też" in filtered.examples)
    }

    // --- the word the driver types is rarely in the form the help uses ---

    private fun help(language: VoiceLanguage) = VoiceHelp.categories(language).also { assertTrue(it.isNotEmpty()) }

    @Test fun `any form of a word finds every sentence about the thing`() {
        class Case(val language: VoiceLanguage, val query: String, val root: String)
        val cases = listOf(
            Case(VoiceLanguage.PL, "okno", "okn"), Case(VoiceLanguage.PL, "okna", "okn"),
            Case(VoiceLanguage.PL, "kierownica", "kierownic"), Case(VoiceLanguage.PL, "muzyka", "muzyk"),
            Case(VoiceLanguage.UK, "вікно", "вікн"), Case(VoiceLanguage.UK, "вікна", "вікн"),
            Case(VoiceLanguage.UK, "музика", "музик"),
        )
        for (c in cases) {
            val about = help(c.language).flatMap { it.phrases }.filter { c.root in it.lowercase() }
            assertTrue("${c.query}: ${about.size}", about.size > 1)
            val missing = about - filterHelp(help(c.language), c.query).flatMap { it.phrases }.toSet()
            assertEquals(c.query, emptyList<String>(), missing)
        }
    }

    @Test fun `every word is needed, in any order`() {
        val found = listOf(HelpCategory("Okna", listOf("zamknij okna")))
        for (query in listOf("zamknij okno", "okno zamknij", "  OKNA,  zamknij ")) assertEquals(query, found, filterHelp(cats, query))
        assertTrue(filterHelp(cats, "zamknij okno xyz").isEmpty())
        assertTrue("one word in each of two phrases", filterHelp(cats, "zamknij nawiew").isEmpty())
        assertEquals(listOf("zamknij okna"), helpSuggestions(cats, "okno zamknij"))
        assertTrue(helpSuggestions(cats, "zamknij nawiew").isEmpty())
    }

    @Test fun `a word of up to three letters is taken as typed, a longer one loses one final vowel`() {
        fun found(query: String, vararg phrases: String) = helpSuggestions(listOf(HelpCategory("X", phrases.toList())), query)
        assertEquals("one letter", listOf("a"), found("a", "a", "b"))
        assertEquals("two letters", listOf("to"), found("to", "to", "tu"))
        assertEquals("three letters", listOf("mapa"), found("apa", "mapa", "mapy"))
        assertEquals("four letters", listOf("mapa", "mapy"), found("mapa", "mapa", "mapy", "mata"))
        assertEquals("a final consonant stays", listOf("dach"), found("dach", "dach", "daty"))
    }

    @Test fun `suggestions find the thing in any form as well`() {
        val pl = helpSuggestions(help(VoiceLanguage.PL), "kierownica", limit = 100)
        assertTrue("$pl", "nagrzej kierownicę" in pl)
        for ((language, forms) in mapOf(VoiceLanguage.PL to listOf("okno", "okna"), VoiceLanguage.UK to listOf("вікно", "вікна"))) {
            val (one, many) = forms.map { helpSuggestions(help(language), it, limit = 100) }
            assertEquals(one, many)
            assertTrue("$one", one.size > 1)
        }
    }
}
