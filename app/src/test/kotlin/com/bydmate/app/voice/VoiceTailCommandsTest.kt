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

    private fun nlu(text: String, pack: VoiceLangPack): ParseResult =
        NluParser.parse(text, TestDictionaries.of(pack), pack)

    /** The whole understanding: music, YouTube and apps are read by `free/Named`, not by the tail prefixes. */
    private fun read(text: String, pack: VoiceLangPack): ParseResult = TestUnderstanding.ran(text, pack.language)

    private fun isTail(r: ParseResult?) =
        r is ParseResult.PlayMusic || r is ParseResult.NavigateSearch || r is ParseResult.YouTube

    /** Neither the parser nor the whole understanding takes [text] for free text. */
    private fun assertNoTail(text: String, pack: VoiceLangPack) {
        assertFalse(text, isTail(nlu(text, pack)))
        assertFalse(text, isTail(TestUnderstanding.ran(text, pack.language)))
    }

    private fun words(n: Int) = (1..n).joinToString(" ") { "x$it" }

    // --- every kind, both languages ---

    @Test fun `Polish navigation prefixes make a map search of the rest`() {
        assertEquals(ParseResult.NavigateSearch("warszawy", go = true), tail("nawiguj do Warszawy", pl))
        assertEquals(ParseResult.NavigateSearch("gdańska", go = true), tail("prowadź mnie do Gdańska", pl))
        assertEquals(ParseResult.NavigateSearch("ul długa 5", go = true), tail("zabierz mnie do ul. Długa 5", pl))
        assertEquals(ParseResult.NavigateSearch("lidla", go = false), tail("pokaż na mapie Lidla", pl))
    }

    @Test fun `Ukrainian navigation prefixes make a map search of the rest`() {
        assertEquals(ParseResult.NavigateSearch("львова", go = true), tail("навігуй до Львова", uk))
        assertEquals(ParseResult.NavigateSearch("києва", go = true), tail("відвези мене до Києва", uk))
        assertEquals(ParseResult.NavigateSearch("ашану", go = false), tail("покажи на карті Ашану", uk))
    }

    @Test fun `Polish music prefixes make a play request`() {
        assertEquals(ParseResult.PlayMusic("bohemian rhapsody", null), read("zagraj piosenkę Bohemian Rhapsody", pl))
        assertEquals(ParseResult.PlayMusic("abba", null), read("zagraj abba", pl))
        assertEquals(ParseResult.PlayMusic("queen", null), read("puść muzykę Queen", pl))
        assertEquals(ParseResult.PlayMusic("lady gaga", null), read("odtwórz album Lady Gaga", pl))
    }

    @Test fun `Ukrainian music prefixes make a play request`() {
        assertEquals(ParseResult.PlayMusic("океан ельзи", null), read("заграй пісню Океан Ельзи", uk))
        assertEquals(ParseResult.PlayMusic("скрябін", null), read("пусти Скрябін", uk))
    }

    @Test fun `YouTube prefixes make a YouTube search`() {
        assertEquals(ParseResult.YouTube("kotki"), read("znajdź na youtube kotki", pl))
        assertEquals(ParseResult.YouTube("przepis na pierogi"), read("włącz na jutubie przepis na pierogi", pl))
        assertEquals(ParseResult.YouTube("kotki"), read("puść na youtube kotki", pl))
        assertEquals(ParseResult.YouTube("коти"), read("знайди на ютубі коти", uk))
    }

    @Test fun `a music app named at the end is the app and leaves the query`() {
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), read("zagraj abba na spotify", pl))
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), read("zagraj abba w spotify", pl))
        assertEquals(ParseResult.PlayMusic("abba", "ytmusic"), read("zagraj abba na youtube music", pl))
        assertEquals(ParseResult.PlayMusic("океан ельзи", "spotify"), read("заграй Океан Ельзи на спотіфай", uk))
        assertEquals(ParseResult.PlayMusic("океан ельзи", "ytmusic"), read("заграй Океан Ельзи на ютуб музик", uk))
    }

    @Test fun `an app name that is not last, or leaves no query, or sits in another kind stays in the text`() {
        assertEquals(ParseResult.NavigateSearch("kina na spotify", go = true), tail("nawiguj do kina na spotify", pl))
        val bare = read("zagraj na spotify", pl)
        assertTrue("$bare", bare == ParseResult.Music || (bare is ParseResult.PlayMusic && bare.query.isNotBlank()))
    }

    // --- the tail ---

    @Test fun `a title or a YouTube text is taken whole, as the driver said it`() {
        val wrong = listOf(
            Triple(pl, "zagraj na spotify abba", ParseResult.PlayMusic("abba", "spotify")),
            Triple(pl, "zagraj abba no to teraz hit", ParseResult.PlayMusic("abba no to teraz hit", null)),
            Triple(pl, "zagraj abba już hit", ParseResult.PlayMusic("abba już hit", null)),
            Triple(uk, "заграй абба вже хіт", ParseResult.PlayMusic("абба вже хіт", null)),
            Triple(pl, "zagraj abba z powrotem hit", ParseResult.PlayMusic("abba z powrotem hit", null)),
            Triple(uk, "заграй абба це хіт", ParseResult.PlayMusic("абба це хіт", null)),
            Triple(pl, "zagraj piosenkę Kochanie", ParseResult.PlayMusic("kochanie", null)),
            Triple(pl, "puść coś na dobry humor", ParseResult.PlayMusic("na dobry humor", null)),
        ).mapNotNull { (pack, text, meant) ->
            val got = TestUnderstanding.of(text, pack.language)
            "'$text' gave $got, meant $meant".takeIf { TestUnderstanding.ran(got) != meant }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun `what may be meant in two ways is asked about, not run`() {
        val open = TestUnderstanding.of("пусти на добрий настрій", uk.language)
        assertTrue("$open", TestUnderstanding.asked(open) != null)
        for (text in listOf("zagraj piosenkę proszę", "zagraj piosenkę teraz")) {
            assertEquals(text, ParseResult.Music, TestUnderstanding.asked(text, pl.language))
        }
        val twoApps = TestUnderstanding.of("znajdź na youtube abba na spotify", pl.language)
        assertTrue("$twoApps", TestUnderstanding.doesNothing(twoApps))
    }

    @Test fun `the tail is literal text with diacritics and numbers`() {
        assertEquals(ParseResult.PlayMusic("zażółć gęślą jaźń 2 razy", null), read("zagraj zażółć gęślą jaźń 2 razy", pl))
        assertEquals(ParseResult.PlayMusic("100 lat", null), read("zagraj sto lat", pl))
        assertEquals(ParseResult.PlayMusic("21 pilotów", null), read("zagraj kawałek dwadzieścia jeden pilotów", pl))
        assertEquals(ParseResult.PlayMusic("100 років", null), read("заграй сто років", uk))
        assertEquals(ParseResult.PlayMusic("їжак ґанок", null), read("заграй їжак ґанок", uk))
    }

    @Test fun `fillers around the prefix and at the end are dropped, inside the text they stay`() {
        assertEquals(ParseResult.PlayMusic("abba", null), read("no zagraj abba", pl))
        assertEquals(ParseResult.PlayMusic("abba", null), read("zagraj proszę abba", pl))
        assertEquals(ParseResult.PlayMusic("abba", null), read("zagraj abba proszę", pl))
    }

    @Test fun `the diminutive music word takes a title, and alone it is the default mix`() {
        assertEquals(ParseResult.PlayMusic("zenka", null), read("puść muzyczkę Zenka", pl))
        assertEquals(ParseResult.PlayMusic("скрябін", null), read("пусти музичку Скрябін", uk))
        assertEquals(ParseResult.PlayMusic("kult", null), read("puść muzykę Kult", pl))
        assertEquals(ParseResult.Music, read("puść muzyczkę", pl))
        assertEquals(ParseResult.Music, read("пусти музичку", uk))
        assertNull(tail("puść muzyczkę", pl))
        assertNull(tail("пусти музичку", uk))
    }

    @Test fun `the new fillers keep navigation and the answers the same, and stay inside a title`() {
        assertEquals(ParseResult.NavigateSearch("krakowa", go = true), nlu("chcę jechać do Krakowa", pl))
        assertEquals(ParseResult.NavigateSearch("krakowa", go = true), nlu("nawiguj do Krakowa", pl))
        assertEquals(ParseResult.NavigateSearch("krakowa", go = true), nlu("ej nawiguj do Krakowa", pl))
        assertEquals(ParseResult.Unrecognized, nlu("ej halo już", pl))
        assertEquals(ParseResult.Unrecognized, nlu("ей агов вже", uk))
    }

    @Test fun `a joiner word inside a free text target stays and never splits it`() {
        assertEquals(ParseResult.NavigateSearch("potem bistro", go = true), nlu("nawiguj do Potem Bistro", pl))
        assertEquals(ParseResult.NavigateSearch("następnie bar", go = true), nlu("nawiguj do Następnie Bar", pl))
        assertEquals(ParseResult.PlayMusic("cisza", null), read("puść piosenkę Cisza", pl))
        assertEquals(ParseResult.PlayMusic("a potem", null), read("zagraj piosenkę A Potem", pl))
        assertEquals(ParseResult.NavigateSearch("потім кафе", go = true), nlu("навігуй до Потім Кафе", uk))
        assertEquals(ParseResult.PlayMusic("тиша", null), read("заграй пісню Тиша", uk))
    }

    @Test fun `a filler inside a free text target stays`() {
        assertEquals(ParseResult.NavigateSearch("bar ten hit", go = true), tail("nawiguj do bar ten hit", pl))
    }

    // Words that open place and song names are not fillers: the prefix would swallow them.
    @Test fun `a target that starts with a name word keeps it`() {
        assertEquals(ParseResult.NavigateSearch("stary sącz", go = true), nlu("nawiguj do Stary Sącz", pl))
        assertEquals(ParseResult.NavigateSearch("boże pole", go = true), nlu("nawiguj do Boże Pole", pl))
        assertEquals(ParseResult.PlayMusic("сонце", null), read("заграй пісню Сонце", uk))
        assertEquals(ParseResult.PlayMusic("люба", null), read("заграй пісню Люба", uk))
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
        assertEquals(ParseResult.PlayMusic("x1", null), read("zagraj x1", pl))
        assertEquals(ParseResult.PlayMusic(words(12), null), read("zagraj ${words(12)}", pl))
        assertNull(tail("zagraj ${words(13)}", pl))
        assertEquals(ParseResult.YouTube(words(12)), read("znajdź na youtube ${words(12)}", pl))
        assertNull(tail("znajdź na youtube ${words(13)}", pl))
        assertEquals(ParseResult.NavigateSearch(words(12), go = true), tail("nawiguj do ${words(12)}", pl))
        assertNull(tail("nawiguj do ${words(13)}", pl))
        assertNull(tail("заграй ${words(13)}", uk))
    }

    @Test fun `the 12 word limit counts the text without the app name`() {
        assertEquals(ParseResult.PlayMusic(words(12), "spotify"), read("zagraj ${words(12)} na spotify", pl))
        assertNull(tail("zagraj ${words(13)} na spotify", pl))
    }

    @Test fun `music and YouTube texts past 12 words are never searched for`() {
        for ((text, pack) in listOf(
            "zagraj ${words(13)}" to pl, "zagraj ${words(13)} na spotify" to pl, "znajdź na youtube ${words(13)}" to pl, "заграй ${words(13)}" to uk,
        )) assertFalse(text, isTail(read(text, pack)))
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

    @Test fun `a destination of Home or Work is a shortcut and never a map search, typos of it too`() {
        for (text in listOf("nawiguj do domu", "nawiguj do dom")) assertEquals(text, ParseResult.Navigate("home", true), tail(text, pl))
        for (text in listOf("jedź do pracy", "jedź do praca", "jedź do roboty")) assertEquals(text, ParseResult.Navigate("work", true), tail(text, pl))
        for (text in listOf("навігуй до дому", "їдь до дім", "навігуй до додому")) assertEquals(text, ParseResult.Navigate("home", true), tail(text, uk))
        assertEquals(ParseResult.Navigate("work", true), tail("їдь до роботи", uk))
        assertEquals(ParseResult.NavigateSearch("domu rodziców", true), tail("nawiguj do domu rodziców", pl))
        assertEquals(ParseResult.NavigateSearch("домівка", true), tail("навігуй до домівка", uk))
    }

    @Test fun `home and work with a find-on-the-map prefix only show the place`() {
        assertEquals(ParseResult.Navigate("home", go = false), tail("pokaż na mapie dom", pl))
        assertEquals(ParseResult.Navigate("work", go = false), tail("znajdź na mapie pracę", pl))
        assertEquals(ParseResult.Navigate("home", go = false), tail("покажи на карті дім", uk))
    }

    // --- every verb with every preposition, the go flag ---

    @Test fun `every navigation verb with every preposition drives, every map prefix only shows`() {
        val rules = checkNotNull(pl.tail)
        val nav = rules.prefixes.filter { it.kind == TailKind.NAVIGATE }
        assertTrue(nav.size > 40)
        for (prefix in nav) {
            val text = prefix.words.joinToString(" ") + " Gdańska"
            val meant = ParseResult.NavigateSearch("gdańska", prefix.go)
            // Nobody said to go: the route is only offered.
            if (text == "mój cel to Gdańska") assertEquals(text, meant, TestUnderstanding.asked(text, pl.language)) else assertEquals(text, meant, tail(text, pl))
        }
        assertTrue(nav.any { !it.go } && nav.any { it.go })
        assertTrue(nav.filter { !it.go }.all { "mapie" in it.words })
        assertTrue(checkNotNull(uk.tail).prefixes.filter { !it.go }.all { "карті" in it.words })
    }

    // --- an ASR slip in the prefix: only with approx, only navigation ---

    private fun approx(text: String, pack: VoiceLangPack): ParseResult? =
        VoiceTailCommands.parse(pack.tokens(text), pack, vocabularyOf(pack), approx = true)

    @Test fun `a typo in a navigation prefix is a search only when approx is on`() {
        assertNull(tail("nawigój do Gdańska", pl))
        assertEquals(ParseResult.NavigateSearch("gdańska", true), approx("nawigój do Gdańska", pl))
        assertEquals(ParseResult.NavigateSearch("gdańska", false), approx("pokarz na mapie Gdańska", pl))
        assertEquals(ParseResult.NavigateSearch("львова", true), approx("навігуй до Львова", uk))
        assertEquals(ParseResult.NavigateSearch("львова", true), approx("навігой до Львова", uk))
    }

    @Test fun `a typo in a music or YouTube prefix is never approximated`() {
        for (text in listOf("zagraj piosenkę abba", "zagroj piosenkę abba", "puść muzykę abba", "pusc muzykę abba", "znajdź na youtubie koty", "znajdz na youtubie koty")) {
            assertTrue(text, approx(text, pl)?.let { it !is ParseResult.NavigateSearch } ?: true)
        }
        assertNull(approx("zagroj piosenkę abba", pl))
        assertNull(approx("znajdz na youtubie koty", pl))
        assertNull(approx("заграй пісню abba", uk)?.takeIf { it !is ParseResult.PlayMusic })
    }

    @Test fun `a prefix nearer to a music prefix than a navigation one is refused when approx is on`() {
        assertNull(approx("puść szybę kierowcy", pl))
        assertNull(approx("пусти вікно водія", uk))
    }

    @Test fun `a bare navigation verb before a vehicle word is no search, in every language and approx mode`() {
        for (text in listOf("nawiguj klimatyzację", "prowadź szybę kierowcy", "kieruj klimatyzację", "nawiguj klimatyzacja")) {
            assertNull(text, tail(text, pl))
            assertNull(text, approx(text, pl))
        }
        for (text in listOf("навігуй кондиціонер", "веди вікно водія")) assertNull(text, tail(text, uk))
        assertEquals(ParseResult.NavigateSearch("klimat", true), tail("nawiguj do klimat", pl))
    }

    // --- through the parser: the dictionary goes first ---

    @Test fun `navigate home is still the dictionary route`() {
        assertEquals(ParseResult.Navigate("home", go = true), nlu("nawiguj do domu", pl))
        assertEquals(ParseResult.Navigate("work", go = true), nlu("jedź do pracy", pl))
        assertEquals(ParseResult.Navigate("work", go = false), nlu("wyznacz trasę do pracy", pl))
    }

    @Test fun `dictionary music phrases beat the play prefix`() {
        for (text in listOf("puść muzykę", "zagraj coś", "odtwórz muzykę")) assertEquals(text, ParseResult.Music, nlu(text, pl))
        for (text in listOf("пусти музику", "заграй щось")) assertEquals(text, ParseResult.Music, nlu(text, uk))
    }

    @Test fun `the tail runs through the parser when the dictionary has nothing`() {
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), read("Zagraj ABBA na Spotify", pl))
        assertEquals(ParseResult.NavigateSearch("warszawy", go = true), nlu("nawiguj do Warszawy", pl))
        assertEquals(ParseResult.YouTube("коти"), read("знайди на ютубі коти", uk))
        assertEquals(ParseResult.Unrecognized, nlu("zagraj ${words(13)}", pl))
        assertEquals(ParseResult.Unrecognized, nlu("zagraj piosenkę", pl))
    }

    @Test fun `exact vehicle commands with a play verb neighbour stay commands`() {
        assertEquals(ParseResult.Command("主驾打开100"), nlu("opuść szybę kierowcy", pl))
        assertEquals(ParseResult.Command("主驾打开100"), nlu("опусти вікно водія", uk))
    }

    @Test fun `vehicle commands with a typo never become a play, search or YouTube request`() {
        val typos = listOf("włącz klimatyzacje", "uruchom nawigacje", "zamknij oknoo kierowcy", "otwórz szyberdachh", "odpal klimatyzacje")
        for (text in typos) assertNoTail(text, pl)
        for (text in listOf("увімкни кондиціонерр", "закрий вікноо водія", "відкрий люкк")) assertNoTail(text, uk)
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
        assertEquals(ParseResult.PlayMusic("dawida podsiadło", null), read("puść Dawida Podsiadło", pl))
        assertEquals(ParseResult.PlayMusic("szyba", null), read("puść piosenkę szyba", pl))
        assertEquals(ParseResult.PlayMusic("скрябін", null), read("пусти Скрябін", uk))
        assertEquals(ParseResult.PlayMusic("вікно", null), read("пусти пісню вікно", uk))
        assertEquals(ParseResult.PlayMusic("вікно", null), read("заграй пісню вікно", uk))
    }

    @Test fun `only a command word of 4 or more characters blocks a bare music verb`() {
        assertNull(tail("puść okno", pl))
        assertNull(tail("puść szybę kierowcy", pl))
        assertNull(tail("пусти вікно", uk))
    }

    @Test fun `the command word guard ignores the app name at the end`() {
        assertEquals(ParseResult.PlayMusic("abba", "spotify"), read("puść abba na spotify", pl))
        assertNull(tail("puść szybę na spotify", pl))
        assertEquals("the app is named", ParseResult.PlayMusic("szybę", "spotify"), read("puść szybę na spotify", pl))
    }

    @Test fun `through the parser a dropped letter window phrase is no play request`() {
        assertNoTail("puść szybę", pl)
        assertNoTail("пусти вікно", uk)
    }
}
