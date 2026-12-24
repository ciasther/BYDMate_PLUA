package com.bydmate.app.voice.guess

import com.bydmate.app.voice.NEVER_SUGGESTED_COMMANDS
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.TestDictionaries
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.evenly
import com.bydmate.app.voice.free.Understanding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** From guesses to what may be offered: named, different, few and never anything risky. */
class OfferMakerTest {

    private fun offers(language: VoiceLanguage, vararg phrases: String) =
        OfferMaker { FakeGuesser(phrases.map { Guess(it, 0.5f) }) }.offers("abrakadabra", language)

    @Test fun `offers are named after what they do, in the order of the guesses`() {
        assertEquals(
            listOf("Podgrzać kierownicę", "Podać poziom baterii", "Otworzyć okno kierowcy"),
            offers(VoiceLanguage.PL, "podgrzej kierownicę", "ile mam baterii", "otwórz okno kierowcy").map { it.label },
        )
        assertEquals(
            listOf("Підігріти кермо", "Сказати заряд батареї", "Відчинити вікно водія"),
            offers(VoiceLanguage.UK, "підігрій кермо", "скільки заряду", "відчини вікно водія").map { it.label },
        )
    }

    @Test fun `no more than three, and what comes to the same is offered once`() {
        assertEquals(3, offers(VoiceLanguage.PL, "podgrzej kierownicę", "zamknij okna", "głośniej", "włącz muzykę", "jaki zasięg").size)
        val same = offers(VoiceLanguage.PL, "podgrzej fotel", "podgrzej fotel kierowcy", "abrakadabra zufus", "zamknij okna")
        assertEquals(listOf("podgrzej fotel", "zamknij okna"), same.map { it.phrase })
    }

    @Test fun `nothing risky is ever offered, alone or with something else`() {
        val risky = mapOf(
            VoiceLanguage.PL to listOf(
                "odblokuj drzwi", "otwórz bagażnik", "otwórz przedni bagażnik", "włącz tryb sport", "wyłącz światła dzienne",
                "automatyczny spojler", "wyłącz tryb wartownika", "wyłącz tryb wartownika i zamknij okna",
            ),
            VoiceLanguage.UK to listOf(
                "відімкни двері", "відчини багажник", "режим спорт", "вимкни денні ходові вогні", "спойлер в авто", "вимкни режим охорони",
            ),
        )
        for ((language, phrases) in risky) for (phrase in phrases) {
            assertFalse("$phrase must be understood, or the test proves nothing", TestUnderstanding.of(phrase, language) == Understanding.None)
            assertEquals(phrase, emptyList<String>(), offers(language, phrase).map { it.label })
        }
    }

    @Test fun `no wording of a never suggested command gets past, faults neither`() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) for (command in NEVER_SUGGESTED_COMMANDS + "尾翼自动模式") {
            val phrases = TestDictionaries.of(pack).phrases().filter { command in TestUnderstanding.commands(it.second) }.evenly(PER_COMMAND)
            for ((phrase, _) in phrases) {
                assertTrue("$pack $phrase", offers(pack.language, phrase).none { command in TestUnderstanding.commands(it.result) })
            }
        }
        for ((language, phrase) in listOf(VoiceLanguage.PL to "czy są jakieś usterki", VoiceLanguage.UK to "які несправності")) {
            assertTrue(phrase, TestUnderstanding.ran(phrase, language) is ParseResult.Ask)
            assertTrue(phrase, offers(language, phrase).isEmpty())
        }
    }

    @Test fun `opening all the windows and an undo are offered but not to be remembered`() {
        val learnable = offers(VoiceLanguage.PL, "otwórz okna", "cofnij", "zamknij okna").associate { it.phrase to it.learnable }
        assertEquals(mapOf("otwórz okna" to false, "cofnij" to false, "zamknij okna" to true), learnable)
    }

    @Test fun `fillers, other languages and a broken guesser come to nothing`() {
        val guesser = FakeGuesser(listOf(Guess("podgrzej kierownicę", 1f)))
        val maker = OfferMaker { guesser }
        val phrases = listOf(
            "no dobra słuchaj" to VoiceLanguage.PL, "" to VoiceLanguage.PL, "ну добре слухай" to VoiceLanguage.UK,
            "открой что-нибудь" to VoiceLanguage.RU, "do something" to VoiceLanguage.EN,
        )
        for ((text, language) in phrases) assertTrue("$language $text", maker.offers(text, language).isEmpty())
        assertTrue("not even asked: ${guesser.asked}", guesser.asked.isEmpty())
        assertTrue(OfferMaker { FakeGuesser(failure = IllegalStateException("weights")) }.offers("abrakadabra", VoiceLanguage.PL).isEmpty())
        assertTrue(OfferMaker { error("no file") }.offers("abrakadabra", VoiceLanguage.PL).isEmpty())
    }

    private companion object {
        const val PER_COMMAND = 25
    }
}
