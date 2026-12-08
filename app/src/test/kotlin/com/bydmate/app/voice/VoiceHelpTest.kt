package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceHelpTest {

    private val local = listOf(VoiceLanguage.PL, VoiceLanguage.UK)

    @Test fun `every shipped help phrase is understood by the parser without fuzzy`() {
        for (lang in local) {
            val categories = VoiceHelp.categories(lang)
            assertTrue("$lang has categories", categories.size >= 10)
            for (c in categories) {
                assertTrue("$lang/${c.title} is empty", c.phrases.isNotEmpty())
                for (p in c.phrases) {
                    val r = NluParser.parse(p, language = lang, fuzzy = false)
                    assertTrue("$lang/${c.title}: \"$p\" -> $r", r != ParseResult.Unrecognized)
                }
            }
        }
    }

    @Test fun `help phrases are unique inside a language`() {
        for (lang in local) {
            val all = VoiceHelp.categories(lang).flatMap { it.phrases }
            assertEquals("$lang duplicates", all.size, all.toSet().size)
        }
    }

    @Test fun `languages without local commands have no help`() {
        assertTrue(VoiceHelp.categories(VoiceLanguage.RU).isEmpty())
        assertTrue(VoiceHelp.categories(VoiceLanguage.DE).isEmpty())
    }

    @Test fun `empty and blank text has no categories`() {
        assertTrue(VoiceHelp.parse("").isEmpty())
        assertTrue(VoiceHelp.parse("\n  \n\t\n").isEmpty())
    }

    @Test fun `phrases before any category are dropped and a category without phrases is dropped`() {
        val parsed = VoiceHelp.parse("orphan\n# A\n# B\none\n  two  \n\n#C\n#   \nx")
        assertEquals(listOf(HelpCategory("B", listOf("one", "two"))), parsed.take(1))
        assertTrue("orphan" !in parsed.flatMap { it.phrases })
        assertTrue(parsed.none { it.title == "A" })
    }

    @Test fun `Windows line endings and a final line without newline are handled`() {
        val parsed = VoiceHelp.parse("# T\r\nfoo\r\nbar")
        assertEquals(listOf(HelpCategory("T", listOf("foo", "bar"))), parsed)
    }

    @Test fun `repeated calls return equal data and each language has its own`() {
        val pl = VoiceHelp.categories(VoiceLanguage.PL)
        val uk = VoiceHelp.categories(VoiceLanguage.UK)
        assertTrue(pl.isNotEmpty() && uk.isNotEmpty())
        assertEquals(pl, VoiceHelp.categories(VoiceLanguage.PL))
        assertEquals(uk, VoiceHelp.categories(VoiceLanguage.UK))
        assertTrue(pl != uk)
        assertTrue(pl.map { it.title } != uk.map { it.title })
    }
}
