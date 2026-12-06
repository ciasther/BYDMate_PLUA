package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTailCommandsTest {

    private val pl = VoiceLangPack.PL
    private val uk = VoiceLangPack.UK

    private fun tail(text: String, pack: VoiceLangPack): ParseResult? = VoiceTailCommands.parse(pack.tokens(text), pack, vocabularyOf(pack))

    private fun vocabularyOf(pack: VoiceLangPack): Set<String> =
        if (pack == VoiceLangPack.PL || pack == VoiceLangPack.UK) TestDictionaries.of(pack).vocabulary else emptySet()

    private fun nlu(text: String, pack: VoiceLangPack, fuzzy: Boolean = false): ParseResult =
        NluParser.parse(text, TestDictionaries.of(pack), pack, fuzzy)

    private fun isTail(r: ParseResult?) =
        r is ParseResult.PlayMusic || r is ParseResult.NavigateSearch || r is ParseResult.YouTube

    private fun words(n: Int) = (1..n).joinToString(" ") { "x$it" }

    // --- every kind, both languages ---

    @Test fun `Polish navigation prefixes make a map search of the rest`() {
        assertEquals(ParseResult.NavigateSearch("warszawy"), tail("nawiguj do Warszawy", pl))
        assertEquals(ParseResult.NavigateSearch("gdańska"), tail("prowadź mnie do Gdańska", pl))
        assertEquals(ParseResult.NavigateSearch("ul długa 5"), tail("zabierz mnie do ul. Długa 5", pl))
        assertEquals(ParseResult.NavigateSearch("lidla"), tail("pokaż na mapie Lidla", pl))
    }

    @Test fun `Ukrainian navigation prefixes make a map search of the rest`() {
        assertEquals(ParseResult.NavigateSearch("львова"), tail("навігуй до Львова", uk))
        assertEquals(ParseResult.NavigateSearch("києва"), tail("відвези мене до Києва", uk))
        assertEquals(ParseResult.NavigateSearch("ашану"), tail("покажи на карті Ашану", uk))
    }

    @Test fun `Polish music prefixes make a play request`() {
        assertEquals(ParseResult.PlayMusic("bohemian rhapsody", null), tail("zagraj piosenkę Bohemian Rhapsody", pl))
        assertEquals(ParseResult.PlayMusic("abba", null), tail("zagraj abba", pl))
        assertEquals(ParseResult.PlayMusic("queen", null), tail("puść muzykę Queen", pl))
        assertEquals(ParseResult.PlayMusic("lady gaga", null), tail("odtwórz album Lady Gaga", pl))
    }

    @Test fun `Ukrainian music prefixes make a play request`() {
        assertEquals(ParseResult.PlayMusic("океан ельзи", null), tail("заграй пісню Океан Ельзи", uk))
        assertEquals(ParseResult.PlayMusic("скрябін", null), tail("пусти Скрябін", uk))
    }

    @Test fun `YouTube prefixes make a YouTube search`() {
        assertEquals(ParseResult.YouTube("kotki"), tail("znajdź na youtube kotki", pl))
        assertEquals(ParseResult.YouTube("przepis na pierogi"), tail("włącz na jutubie przepis na pierogi", pl))
        assertEquals(ParseResult.YouTube("kotki"), tail("puść na youtube kotki", pl))
        assertEquals(ParseResult.YouTube("коти"), tail("знайди на ютубі коти", uk))
    }

    @Test fun `a music app named at the end is the app and leaves the query`() {
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), tail("zagraj abba na spotify", pl))
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), tail("zagraj abba w spotify", pl))
        assertEquals(ParseResult.PlayMusic("abba", "ytmusic"), tail("zagraj abba na youtube music", pl))
        assertEquals(ParseResult.PlayMusic("океан ельзи", "spotify"), tail("заграй Океан Ельзи на спотіфай", uk))
        assertEquals(ParseResult.PlayMusic("океан ельзи", "ytmusic"), tail("заграй Океан Ельзи на ютуб музик", uk))
    }

    @Test fun `an app name that is not last, or leaves no query, or sits in another kind stays in the text`() {
        assertEquals(ParseResult.PlayMusic("na spotify abba", null), tail("zagraj na spotify abba", pl))
        assertEquals(ParseResult.YouTube("abba na spotify"), tail("znajdź na youtube abba na spotify", pl))
        assertEquals(ParseResult.NavigateSearch("kina na spotify"), tail("nawiguj do kina na spotify", pl))
        val bare = tail("zagraj na spotify", pl) as ParseResult.PlayMusic
        assertTrue(bare.query.isNotBlank())
    }

    // --- the tail ---

    @Test fun `the tail is literal text with diacritics and numbers`() {
        assertEquals(ParseResult.PlayMusic("zażółć gęślą jaźń 2 razy", null), tail("zagraj zażółć gęślą jaźń 2 razy", pl))
        assertEquals(ParseResult.PlayMusic("100 lat", null), tail("zagraj sto lat", pl))
        assertEquals(ParseResult.PlayMusic("21 pilotów", null), tail("zagraj kawałek dwadzieścia jeden pilotów", pl))
        assertEquals(ParseResult.PlayMusic("100 років", null), tail("заграй сто років", uk))
        assertEquals(ParseResult.PlayMusic("їжак ґанок", null), tail("заграй їжак ґанок", uk))
    }

    @Test fun `fillers around the prefix and at the end are dropped, inside the text they stay`() {
        assertEquals(ParseResult.PlayMusic("abba", null), tail("no zagraj abba", pl))
        assertEquals(ParseResult.PlayMusic("abba", null), tail("zagraj proszę abba", pl))
        assertEquals(ParseResult.PlayMusic("abba", null), tail("zagraj abba proszę", pl))
        assertEquals(ParseResult.PlayMusic("abba no to teraz hit", null), tail("zagraj abba no to teraz hit", pl))
    }

    @Test fun `a prefix with an empty or filler only tail is nothing`() {
        assertNull(tail("zagraj", pl))
        assertNull(tail("zagraj piosenkę", pl))
        assertNull(tail("zagraj piosenkę no to teraz", pl))
        assertNull(tail("nawiguj do", pl))
        assertNull(tail("знайди на ютубі", uk))
        assertNull(tail("", pl))
        assertNull(tail("   ", uk))
    }

    @Test fun `the tail is 1 to 12 words`() {
        assertEquals(ParseResult.PlayMusic("x1", null), tail("zagraj x1", pl))
        assertEquals(ParseResult.PlayMusic(words(12), null), tail("zagraj ${words(12)}", pl))
        assertNull(tail("zagraj ${words(13)}", pl))
        assertEquals(ParseResult.YouTube(words(12)), tail("znajdź na youtube ${words(12)}", pl))
        assertNull(tail("znajdź na youtube ${words(13)}", pl))
        assertEquals(ParseResult.NavigateSearch(words(12)), tail("nawiguj do ${words(12)}", pl))
        assertNull(tail("nawiguj do ${words(13)}", pl))
        assertNull(tail("заграй ${words(13)}", uk))
    }

    @Test fun `the 12 word limit counts the text without the app name`() {
        assertEquals(ParseResult.PlayMusic(words(12), "spotify"), tail("zagraj ${words(12)} na spotify", pl))
        assertNull(tail("zagraj ${words(13)} na spotify", pl))
    }

    @Test fun `a huge utterance is refused fast`() {
        val start = System.nanoTime()
        assertNull(tail("zagraj " + words(20_000), pl))
        assertTrue(System.nanoTime() - start < 5_000_000_000L)
    }

    // --- what is not a tail command ---

    @Test fun `no prefix, a prefix not at the start or a negation is nothing`() {
        assertNull(tail("abba zagraj", pl))
        assertNull(tail("hej ty zagraj abba", pl))
        assertNull(tail("nie puść abba", pl))
        assertNull(tail("жодного заграй abba", uk))
    }

    @Test fun `the prefixes of the other language do not work`() {
        assertNull(tail("zagraj abba", uk))
        assertNull(tail("заграй abba", pl))
        assertNull(tail("nawiguj do Warszawy", uk))
    }

    @Test fun `Russian English and Spanish have no tail commands`() {
        for (pack in listOf(VoiceLangPack.RU, VoiceLangPack.EN, VoiceLangPack.ES)) {
            for (text in listOf("zagraj abba", "заграй abba", "включи песню abba", "play some abba", "reproduce abba", "nawiguj do Warszawy")) {
                assertNull("${pack.name} $text", tail(text, pack))
            }
        }
    }

    @Test fun `a destination of Home or Work is never a map search`() {
        for (text in listOf("nawiguj do domu", "jedź do pracy", "nawiguj do dom", "nawiguj do praca")) assertNull(text, tail(text, pl))
        for (text in listOf("навігуй до дому", "їдь до роботи", "їдь до дім")) assertNull(text, tail(text, uk))
        assertEquals(ParseResult.NavigateSearch("domu rodziców"), tail("nawiguj do domu rodziców", pl))
    }

    // --- through the parser: the dictionary goes first ---

    @Test fun `navigate home is still the dictionary route`() {
        assertEquals(ParseResult.Navigate("home"), nlu("nawiguj do domu", pl))
        assertEquals(ParseResult.Navigate("work"), nlu("jedź do pracy", pl))
        assertEquals(ParseResult.Navigate("work", go = false), nlu("wyznacz trasę do pracy", pl))
    }

    @Test fun `dictionary music phrases beat the play prefix`() {
        for (text in listOf("puść muzykę", "zagraj coś", "odtwórz muzykę")) assertEquals(text, ParseResult.Music, nlu(text, pl))
        for (text in listOf("пусти музику", "заграй щось")) assertEquals(text, ParseResult.Music, nlu(text, uk))
    }

    @Test fun `the tail runs through the parser when the dictionary has nothing`() {
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), nlu("Zagraj ABBA na Spotify", pl))
        assertEquals(ParseResult.NavigateSearch("warszawy"), nlu("nawiguj do Warszawy", pl))
        assertEquals(ParseResult.YouTube("коти"), nlu("знайди на ютубі коти", uk))
        assertEquals(ParseResult.Unrecognized, nlu("zagraj ${words(13)}", pl))
        assertEquals(ParseResult.Unrecognized, nlu("zagraj piosenkę", pl))
    }

    @Test fun `exact vehicle commands with a play verb neighbour stay commands`() {
        assertEquals(ParseResult.Command("主驾打开100"), nlu("opuść szybę kierowcy", pl))
        assertEquals(ParseResult.Command("主驾打开100"), nlu("опусти вікно водія", uk))
    }

    @Test fun `vehicle commands with a typo never become a play, search or YouTube request`() {
        val typos = listOf("włącz klimatyzacje", "uruchom nawigacje", "zamknij oknoo kierowcy", "otwórz szyberdachh", "odpal klimatyzacje")
        for (fuzzy in listOf(false, true)) for (text in typos) assertFalse("$text $fuzzy", isTail(nlu(text, pl, fuzzy)))
        for (fuzzy in listOf(false, true)) {
            for (text in listOf("увімкни кондиціонерр", "закрий вікноо водія", "відкрий люкк")) {
                assertFalse("$text $fuzzy", isTail(nlu(text, uk, fuzzy)))
            }
        }
    }

    @Test fun `a dropped letter of the window verb is not a music request`() {
        assertFalse("puść -> opuść", isTail(nlu("puść szybę kierowcy", pl)))
        assertFalse("пусти -> опусти", isTail(nlu("пусти вікно водія", uk)))
        assertNull(tail("puść szybę kierowcy", pl))
        assertNull(tail("пусти вікно водія", uk))
    }

    @Test fun `a bare music verb before a command word is no music request in any music verb`() {
        for (text in listOf("zagraj szybę", "odtwórz szybę kierowcy")) assertNull(text, tail(text, pl))
        for (text in listOf("заграй вікно", "відтвори вікно водія", "зіграй вікно")) assertNull(text, tail(text, uk))
    }

    @Test fun `a bare music verb before an artist or a noun plus a command word stays music`() {
        assertEquals(ParseResult.PlayMusic("dawida podsiadło", null), tail("puść Dawida Podsiadło", pl))
        assertEquals(ParseResult.PlayMusic("szyba", null), tail("puść piosenkę szyba", pl))
        assertEquals(ParseResult.PlayMusic("скрябін", null), tail("пусти Скрябін", uk))
        assertEquals(ParseResult.PlayMusic("вікно", null), tail("пусти пісню вікно", uk))
        assertEquals(ParseResult.PlayMusic("вікно", null), tail("заграй пісню вікно", uk))
    }

    @Test fun `only a command word of 4 or more characters blocks a bare music verb`() {
        assertEquals(ParseResult.PlayMusic("coś na dobry humor", null), tail("puść coś na dobry humor", pl))
        assertNull(tail("puść okno", pl))
        assertNull(tail("puść szybę kierowcy", pl))
        assertEquals(ParseResult.PlayMusic("на добрий настрій", null), tail("пусти на добрий настрій", uk))
        assertNull(tail("пусти вікно", uk))
    }

    @Test fun `the command word guard ignores the app name at the end`() {
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), tail("puść abba na spotify", pl))
        assertNull(tail("puść szybę na spotify", pl))
    }

    @Test fun `through the parser a dropped letter window phrase is no play request even with fuzzy`() {
        for (fuzzy in listOf(false, true)) {
            assertFalse("pl $fuzzy", isTail(nlu("puść szybę", pl, fuzzy)))
            assertFalse("uk $fuzzy", isTail(nlu("пусти вікно", uk, fuzzy)))
        }
    }
}
