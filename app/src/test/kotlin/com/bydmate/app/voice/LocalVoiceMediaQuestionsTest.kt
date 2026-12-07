package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun media(key: String) = ParseResult.Media(key)
private fun ask(q: VehicleQuestion) = ParseResult.Ask(q)

private val PL_MEDIA: List<Pair<String, ParseResult>> = listOf(
    "dalej" to media("next"), "następny utwór" to media("next"), "następna piosenka" to media("next"),
    "przełącz piosenkę" to media("next"), "poprzedni" to media("prev"), "cofnij utwór" to media("prev"),
    "pauza" to media("pause"), "zatrzymaj muzykę" to media("pause"), "wyłącz muzykę" to media("pause"),
    "wznów" to media("play"), "wznów muzykę" to media("play"),
    "puść muzykę" to ParseResult.Music, "włącz muzykę" to ParseResult.Music, "zagraj coś" to ParseResult.Music,
)

private val UK_MEDIA: List<Pair<String, ParseResult>> = listOf(
    "далі" to media("next"), "наступна пісня" to media("next"), "перемкни пісню" to media("next"),
    "попередній" to media("prev"), "пауза" to media("pause"), "зупини музику" to media("pause"),
    "вимкни музику" to media("pause"), "віднови" to media("play"), "віднови музику" to media("play"),
    "пусти музику" to ParseResult.Music, "увімкни музику" to ParseResult.Music, "заграй щось" to ParseResult.Music,
)

private val PL_QUESTIONS: List<Pair<String, VehicleQuestion>> = listOf(
    "jakie jest ciśnienie w oponach" to VehicleQuestion.TIRE_PRESSURE,
    "ciśnienie w oponach" to VehicleQuestion.TIRE_PRESSURE,
    "jaki jest przebieg" to VehicleQuestion.MILEAGE,
    "ile mam na liczniku" to VehicleQuestion.MILEAGE,
    "jaka jest temperatura baterii" to VehicleQuestion.BATTERY_TEMP,
    "czy auto się ładuje" to VehicleQuestion.CHARGING,
    "czy trwa ładowanie" to VehicleQuestion.CHARGING,
    "ile kilowatogodzin zostało" to VehicleQuestion.ENERGY_KWH,
    "ile energii zostało w baterii" to VehicleQuestion.ENERGY_KWH,
    "czy wszystko zamknięte" to VehicleQuestion.ALL_CLOSED,
    "czy coś jest otwarte" to VehicleQuestion.ALL_CLOSED,
    "jaki tryb napędu" to VehicleQuestion.WORK_MODE,
    "jaki jest tryb pracy" to VehicleQuestion.WORK_MODE,
)

private val UK_QUESTIONS: List<Pair<String, VehicleQuestion>> = listOf(
    "який тиск у шинах" to VehicleQuestion.TIRE_PRESSURE,
    "який пробіг" to VehicleQuestion.MILEAGE,
    "яка температура батареї" to VehicleQuestion.BATTERY_TEMP,
    "чи авто заряджається" to VehicleQuestion.CHARGING,
    "чи триває зарядка" to VehicleQuestion.CHARGING,
    "скільки кіловат годин залишилося" to VehicleQuestion.ENERGY_KWH,
    "чи все зачинено" to VehicleQuestion.ALL_CLOSED,
    "що відчинено" to VehicleQuestion.ALL_CLOSED,
    "який режим роботи" to VehicleQuestion.WORK_MODE,
)

class LocalVoiceMediaQuestionsTest {

    private fun nlu(text: String, pack: VoiceLangPack): ParseResult =
        NluParser.parse(text, TestDictionaries.of(pack), pack, false)

    private fun assertAll(pack: VoiceLangPack, table: List<Pair<String, ParseResult>>) {
        for ((phrase, expected) in table) assertEquals("${pack.name}: $phrase", expected, nlu(phrase, pack))
    }

    @Test fun `Polish transport and music phrases`() = assertAll(VoiceLangPack.PL, PL_MEDIA)

    @Test fun `Ukrainian transport and music phrases`() = assertAll(VoiceLangPack.UK, UK_MEDIA)

    @Test fun `Polish status questions`() =
        assertAll(VoiceLangPack.PL, PL_QUESTIONS.map { (p, q) -> p to ask(q) })

    @Test fun `Ukrainian status questions`() =
        assertAll(VoiceLangPack.UK, UK_QUESTIONS.map { (p, q) -> p to ask(q) })

    @Test fun `questions and transport words never join a compound`() {
        for (text in listOf(
            "włącz klimatyzację i ciśnienie w oponach", "otwórz szyberdach oraz przebieg", "włącz klimatyzację i pauza",
            "czy wszystko zamknięte i jaki tryb napędu",
        )) assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.PL))
        for (text in listOf("відкрий люк і який пробіг", "увімкни кондиціонер та який тиск у шинах", "пауза і пауза")) {
            assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.UK))
        }
    }

    @Test fun `a question with a verb or an extra word is not a question`() {
        assertEquals(ParseResult.Unrecognized, nlu("zmień ciśnienie w oponach", VoiceLangPack.PL))
        assertEquals(ParseResult.Unrecognized, nlu("jaki jest przebieg mojego rowera", VoiceLangPack.PL))
        assertEquals(ParseResult.Unrecognized, nlu("який пробіг у мого велосипеда", VoiceLangPack.UK))
    }

    @Test fun `transport words with an extra word are not transport`() {
        for (text in listOf("dalej proszę nie", "pauza na kawę", "dalej jedź")) {
            assertFalse(text, nlu(text, VoiceLangPack.PL) is ParseResult.Media)
        }
        assertFalse(nlu("далі їдь", VoiceLangPack.UK) is ParseResult.Media)
    }

    // --- fillers ---

    @Test fun `new filler words are dropped and what is left still runs`() {
        for (text in listOf("no to włącz klimatyzację", "teraz włącz klimatyzację", "słuchaj weź włącz klimatyzację", "dobra włącz klimatyzację", "okej włącz klimatyzację")) {
            assertEquals(text, ParseResult.Command("自动空调"), nlu(text, VoiceLangPack.PL))
        }
        for (text in listOf("ну увімкни кондиціонер", "добре увімкни кондиціонер", "слухай увімкни кондиціонер", "окей увімкни кондиціонер")) {
            assertEquals(text, ParseResult.Command("自动空调"), nlu(text, VoiceLangPack.UK))
        }
        assertEquals(ask(VehicleQuestion.SOC), nlu("ile procent baterii teraz", VoiceLangPack.PL))
    }

    @Test fun `an utterance of fillers only is nothing`() {
        for (text in listOf("no to teraz", "dobra", "okej", "weź", "słuchaj", "no to", "teraz", "ej halo już", "kochana", "czy możesz mi", "bądź tak miły", "szybko natychmiast")) {
            assertTrue(text, VoiceLangPack.PL.words(text).isEmpty())
            assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.PL))
        }
        for (text in listOf("ну", "добре", "окей", "ану ну", "слухай", "ей агов вже", "кохана", "чи не міг би ти", "будь добрий")) {
            assertTrue(text, VoiceLangPack.UK.words(text).isEmpty())
            assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.UK))
        }
    }

    @Test fun `yes and no answers survive the new fillers`() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        fun said(pack: VoiceLangPack, text: String) = pack.words(text).joinToString(" ")
        for (text in listOf("tak", "Tak!", "no tak", "no tak tak", "tak tak", "potwierdzam", "zgadza się", "dokładnie", "ej tak", "tak już")) {
            assertTrue(text, said(pl, text) in pl.yesAnswers)
        }
        for (text in listOf("nie", "no nie", "nie nie", "anuluj", "nieważne", "ej nie")) assertTrue(text, said(pl, text) in pl.noAnswers)
        for (text in listOf("так", "ну так", "так так", "підтверджую", "саме так", "авжеж", "ей так", "так вже")) assertTrue(text, said(uk, text) in uk.yesAnswers)
        for (text in listOf("ні", "ну ні", "ні ні", "скасуй", "неважливо", "ей ні")) assertTrue(text, said(uk, text) in uk.noAnswers)
    }

    @Test fun `yes and no answers survive the natural speech fillers`() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        fun said(pack: VoiceLangPack, text: String) = pack.words(text).joinToString(" ")
        for (text in listOf("ok tak", "tak siema", "kurde tak", "tak zaraz", "cześć tak", "tak dzięki", "no tak kurde", "tak, ten")) {
            assertEquals(text, "tak", said(pl, text))
            assertTrue(text, said(pl, text) in pl.yesAnswers)
        }
        for (text in listOf("ok nie", "nie siema", "kurde nie", "nie dzięki")) {
            assertEquals(text, "nie", said(pl, text))
            assertTrue(text, said(pl, text) in pl.noAnswers)
        }
        for (text in listOf("ок так", "так пліз", "привіт так", "так це")) {
            assertEquals(text, "так", said(uk, text))
            assertTrue(text, said(uk, text) in uk.yesAnswers)
        }
        for (text in listOf("ні пліз", "блін ні", "ні привіт")) assertTrue(text, said(uk, text) in uk.noAnswers)
        for (text in listOf("ok", "siema", "zaraz", "kurde ten", "dzięki")) assertTrue(text, pl.words(text).isEmpty())
        for (text in listOf("ок", "пліз", "це", "блін")) assertTrue(text, uk.words(text).isEmpty())
    }

    @Test fun `filler or near words are neither yes nor no`() {
        for ((pack, texts) in listOf(
            VoiceLangPack.PL to listOf("dobra", "dobrze", "okej", "no to", "nie wiem", "tak nie", "taki"),
            VoiceLangPack.UK to listOf("добре", "окей", "ну", "не знаю", "так ні"),
        )) for (text in texts) {
            val said = pack.words(text).joinToString(" ")
            assertFalse("${pack.name} $text", said in pack.yesAnswers || said in pack.noAnswers)
        }
    }
}
