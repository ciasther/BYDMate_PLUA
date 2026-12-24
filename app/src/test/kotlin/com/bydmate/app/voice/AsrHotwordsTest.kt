package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list sherpa-onnx gets: a wrong character in it breaks the words around it or fills the system log. */
class AsrHotwordsTest {

    private val hotwords = AsrHotwords()
    private val local = listOf(VoiceLanguage.PL, VoiceLanguage.UK)

    private fun words(language: VoiceLanguage) = hotwords.words(language).split("/")

    /** What [names] add to the car vocabulary, in lowercase. */
    private fun added(vararg names: String): Set<String> {
        val before = AsrHotwords().words(VoiceLanguage.PL).split("/").toSet()
        hotwords.setNames(names.toList())
        return (words(VoiceLanguage.PL) - before).map { it.lowercase() }.toSet()
    }

    @Test fun `each language has its car words in both cases and not those of the other`() {
        assertTrue(words(VoiceLanguage.PL).containsAll(listOf("otwórz", "Otwórz", "szyberdach", "Szyberdach", "włącz", "Włącz")))
        assertTrue(words(VoiceLanguage.UK).containsAll(listOf("відкрий", "Відкрий", "увімкни", "Увімкни", "п'ять", "П'ять")))
        assertFalse("відкрий" in words(VoiceLanguage.PL))
        assertFalse("otwórz" in words(VoiceLanguage.UK))
    }

    @Test fun `languages with another recognizer get nothing, driver names included`() {
        hotwords.setNames(listOf("Praca"))
        for (language in VoiceLanguage.entries - local.toSet()) assertEquals("$language", "", hotwords.words(language))
    }

    @Test fun `only plain words reach the recognizer, no comment line, empty entry or repeat`() {
        hotwords.setNames(listOf("Żabka 24", "Дім", "okno"))
        for (language in local) {
            val words = words(language)
            for (word in words) assertTrue("$language [$word]", Regex("[\\p{L}0-9]+(['’ ]?[\\p{L}0-9]+)*").matches(word))
            assertEquals("$language", words.toSet().size, words.size)
        }
        // Follows a comment in the middle of the Ukrainian list.
        assertTrue("вімкни" in words(VoiceLanguage.UK))
    }

    @Test fun `the model has a token for every character of the lists`() {
        val vocab = javaClass.classLoader!!.getResourceAsStream("voice/parakeet_bpe.vocab")!!.bufferedReader()
            .readLines().map { it.substringBeforeLast('\t') }.filter { it.length == 1 }.toSet()
        for (language in local) {
            val unknown = hotwords.words(language).filter { it != '/' && it != ' ' && it.toString() !in vocab }.toSet()
            assertEquals("$language", emptySet<Char>(), unknown)
        }
    }

    @Test fun `driver names are used in both languages as written and in both cases`() {
        hotwords.setNames(listOf("Dom Babci", "робота"))
        for (language in local) {
            assertTrue("$language", words(language).containsAll(listOf("Dom Babci", "dom babci", "робота", "Робота")))
        }
    }

    @Test fun `new names replace the earlier ones`() {
        assertEquals(setOf("praca"), added("Praca"))
        assertEquals(setOf("siłownia"), added("Siłownia"))
        assertEquals(emptySet<String>(), added())
    }

    @Test fun `characters that mean something to the library become spaces`() {
        assertEquals(setOf("dom praca 1 x y z"), added("Dom/Praca:1|x#y@z"))
        assertEquals(setOf("dom praca"), added("  Dom \n\t Praca  "))
        assertEquals("nothing but such characters is no name", emptySet<String>(), added("/:|", "🏠", "", "   "))
    }

    @Test fun `every kind of apostrophe is the plain one and the word also goes without it`() {
        for (apostrophe in listOf("'", "’", "ʼ")) {
            assertEquals("[$apostrophe]", setOf("м'ята", "мята"), added("М${apostrophe}ята"))
        }
    }

    @Test fun `an apostrophe at the edge of a word is dropped`() {
        for (apostrophe in listOf("'", "’", "ʼ")) {
            assertEquals("[$apostrophe]", setOf("дім мами"), added("${apostrophe}Дім$apostrophe мами$apostrophe"))
        }
    }

    @Test fun `a name of 2 to 40 characters is taken, others and unknown letters are not`() {
        val longest = "a".repeat(40)
        assertEquals(setOf("bp", longest), added("X", "BP", longest, "b".repeat(41)))
        assertEquals(emptySet<String>(), added("北京", "Café"))
    }

    @Test fun `no more than sixty names, the same name in another case counts once`() {
        val names = (1..70).map { "Miejsce $it" }
        val expected = names.take(60).map { it.lowercase() }.toSet()

        assertEquals(expected, added("MIEJSCE 1", *names.toTypedArray()))
    }
}
