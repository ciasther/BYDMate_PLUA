package com.bydmate.app.voice

import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.free.Understanding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceHelpTest {

    private val local = listOf(VoiceLanguage.PL, VoiceLanguage.UK)

    /** The own names the examples of the help screen use. */
    private val names = KnownNames(places = listOf("Działka", "Дача"), rules = listOf("Poranek", "Ранок"), apps = listOf("Spotify"))

    @Test fun `every phrase shown to be tapped is done at once`() {
        for (lang in local) {
            val categories = VoiceHelp.categories(lang)
            assertTrue("$lang has categories", categories.size >= 10)
            val dead = categories.flatMap { c ->
                assertTrue("$lang/${c.title} is empty", c.phrases.isNotEmpty())
                (c.phrases - c.examples).filter { TestUnderstanding.of(it, lang, names = names) == Understanding.None }
            }
            assertEquals("$lang: phrases on the help screen nobody understands", emptyList<String>(), dead)
        }
    }

    @Test fun `every example is understood after the phrases above it or with the names it uses`() {
        for (lang in local) {
            val dead = VoiceHelp.categories(lang).flatMap { c -> c.examples.filterNot { understood(it, lang) } }
            assertEquals("$lang: examples nobody understands", emptyList<String>(), dead)
        }
    }

    private fun understood(example: String, lang: VoiceLanguage): Boolean {
        val earlier = listOf(null) + VoiceHelp.categories(lang).flatMap { it.phrases }.takeWhile { it != example }.mapNotNull { p ->
            TestUnderstanding.ran(p, lang).takeIf { it != ParseResult.Unrecognized }?.let { TurnMemory(it, p) }
        }
        return earlier.any { TestUnderstanding.of(example, lang, it, names) != Understanding.None }
    }

    @Test fun `examples are part of the phrases and only some of them`() {
        for (lang in local) for (c in VoiceHelp.categories(lang)) {
            assertTrue("$lang/${c.title}", c.phrases.containsAll(c.examples))
            assertTrue("$lang/${c.title}", c.phrases.none { it.startsWith("~") })
        }
        assertTrue(local.all { lang -> VoiceHelp.categories(lang).any { it.examples.isNotEmpty() } })
    }

    @Test fun `a tilde marks an example and is not shown`() {
        val parsed = VoiceHelp.parse("# T\none\n~ two\n~three\n# U\nfour")
        assertEquals(
            listOf(HelpCategory("T", listOf("one", "two", "three"), setOf("two", "three")), HelpCategory("U", listOf("four"))),
            parsed,
        )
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
