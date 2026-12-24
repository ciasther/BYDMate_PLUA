package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PL/UK ASR-slip tolerance: [near] (run without asking, or ask "did you mean") and its parser entry points. */
class LocalVoiceFuzzyTest {

    private val pl = VoiceLangPack.PL
    private val uk = VoiceLangPack.UK

    private fun fuzzy(text: String, language: VoiceLanguage) = TestUnderstanding.ran(text, language)

    private fun cmd(text: String, language: VoiceLanguage): String? =
        (fuzzy(text, language) as? ParseResult.Command)?.command

    private fun near(pack: VoiceLangPack, text: String): Near = TestDictionaries.of(pack).near(pack.words(text), pack)

    private fun plain(r: ParseResult): ParseResult = if (r is ParseResult.Choice) r.copy(approx = false) else r

    private fun resultOf(n: Near): ParseResult? = when (n) {
        is Near.Run -> n.result
        is Near.Ask -> n.result
        Near.None -> null
    }

    private fun assertNothing(pack: VoiceLangPack, text: String) {
        assertEquals("$text near", Near.None, near(pack, text))
        assertEquals("$text parse", ParseResult.Unrecognized, fuzzy(text, pack.language))
        assertNull("$text asked", TestUnderstanding.asked(text, pack.language))
    }

    // --- goldens ---

    @Test fun `typos in safe PL commands still run`() {
        assertEquals("自动空调", cmd("włącz kimatyzację", VoiceLanguage.PL))
        assertEquals("设置温度22", cmd("ustaw temperature na 22 stopnie", VoiceLanguage.PL))
        assertEquals("设置温度22", cmd("ustaw temperaturę ma 22 stopnie", VoiceLanguage.PL))
    }

    @Test fun `a typo in the noun after an exact verb never runs the opposite command`() {
        assertTrue(cmd("włącz klimy", VoiceLanguage.PL) != "关闭空调")
        assertTrue(cmd("wyłącz klimy", VoiceLanguage.PL) != "自动空调")
        assertTrue(cmd("увімкни кондиціонерр", VoiceLanguage.UK) != "关闭空调")
        assertTrue(cmd("вимкни кондиціонерр", VoiceLanguage.UK) != "自动空调")
    }

    private fun assertOwnOrNothing(language: VoiceLanguage, text: String, own: ParseResult) {
        val r = fuzzy(text, language)
        assertTrue("$text -> $r", r == ParseResult.Unrecognized || r == own)
    }

    @Test fun `a typo in the direction word of a natural pair never runs the opposite`() {
        val pl = VoiceLanguage.PL
        val uk = VoiceLanguage.UK
        val open = ParseResult.Command("主驾打开100")
        val close = ParseResult.Command("主驾打开0")
        for (t in listOf("okno w dul", "okno w dół", "okno w dołu", "okno w dó")) assertOwnOrNothing(pl, t, open)
        for (t in listOf("okno w gore", "okno w gure", "okno w góre", "okno w gór")) assertOwnOrNothing(pl, t, close)
        for (t in listOf("вікно внис", "вікно вни", "вікно вннз")) assertOwnOrNothing(uk, t, open)
        for (t in listOf("вікно вгіру", "вікно вгор", "вікно вгуру")) assertOwnOrNothing(uk, t, close)
        val hotter = ParseResult.RelativeTemp(1)
        val colder = ParseResult.RelativeTemp(-1)
        for (t in listOf("grzej mocnej", "grzej mocnie", "grzej mocnijej", "grzj mocniej")) assertOwnOrNothing(pl, t, hotter)
        for (t in listOf("grzej słabej", "grzej słabeij", "grzej slabiej", "grzj słabiej")) assertOwnOrNothing(pl, t, colder)
        for (t in listOf("wiecej ciepła", "więcej cieplą", "więcej ciepł", "wiencej ciepła")) assertOwnOrNothing(pl, t, hotter)
        for (t in listOf("mniej cieplą", "miej ciepła", "mnie ciepła", "mniej ciepł")) assertOwnOrNothing(pl, t, colder)
        for (t in listOf("грій сильнше", "грій сильніш", "гріј сильніше")) assertOwnOrNothing(uk, t, hotter)
        for (t in listOf("грій слабщe", "грій слабше", "грій слабш", "гріј слабше")) assertOwnOrNothing(uk, t, colder)
    }

    // --- a broken protected verb: never run, at most asked about the right phrase ---

    @Test fun `a typo in the verb of a third round window phrase never runs the opposite`() {
        val pl = VoiceLanguage.PL
        val uk = VoiceLanguage.UK
        val allClose = ParseResult.Command("车窗关闭")
        val allOpen = ParseResult.Command("车窗全开")
        for (t in listOf("pozamykaj okn", "pozamykaj okna", "pozamyka okna", "pozmykaj okna", "pozamykaj okma")) assertOwnOrNothing(pl, t, allClose)
        for (t in listOf("pootwieraj okn", "pootwieraj okna", "pootwiera okna", "pootwierj okna", "pootwieraj okma")) assertOwnOrNothing(pl, t, allOpen)
        for (t in listOf("позакривай вікн", "позакривай вікна", "позакрива вікна", "позкривай вікна")) assertOwnOrNothing(uk, t, allClose)
        for (t in listOf("повідкривай вікн", "повідкривай вікна", "повідкрива вікна", "повдкривай вікна")) assertOwnOrNothing(uk, t, allOpen)
        val winClose = ParseResult.Command("主驾打开0")
        val winOpen = ParseResult.Command("主驾打开100")
        for (t in listOf("zamkniesz okn", "zamknies okno", "zamkniesz okni", "zamkiesz okno")) assertOwnOrNothing(pl, t, winClose)
        for (t in listOf("otworzysz okn", "otworzysz okni", "otwrzysz okno", "otworzys okno")) assertOwnOrNothing(pl, t, winOpen)
        for (t in listOf("закриєш вікн", "закриеш вікно", "закрієш вікно")) assertOwnOrNothing(uk, t, winClose)
        for (t in listOf("відкриєш вікн", "відкриеш вікно", "відкрієш вікно")) assertOwnOrNothing(uk, t, winOpen)
    }

    @Test fun `a typo in the direction of a third round volume or spoiler phrase never runs the opposite`() {
        val pl = VoiceLanguage.PL
        val uk = VoiceLanguage.UK
        val up = ParseResult.Volume("+1")
        val down = ParseResult.Volume("-1")
        for (t in listOf("głośność w gore", "głośność w gór", "głośnosc w górę", "głośność w gure")) assertOwnOrNothing(pl, t, up)
        for (t in listOf("głośność w dul", "głośność w dó", "głośnosc w dół", "głośność w dołu")) assertOwnOrNothing(pl, t, down)
        for (t in listOf("гучність вгор", "гучність вгіру", "гучнсть вгору")) assertOwnOrNothing(uk, t, up)
        for (t in listOf("гучність вни", "гучність внис", "гучнсть вниз")) assertOwnOrNothing(uk, t, down)
        val wingUp = ParseResult.Command("打开尾翼")
        val wingDown = ParseResult.Command("关闭尾翼")
        for (t in listOf("spoiler w gore", "spoiler w gór", "spoiler w gure")) assertOwnOrNothing(pl, t, wingUp)
        for (t in listOf("spoiler w dul", "spoiler w dó", "spoiler w dołu")) assertOwnOrNothing(pl, t, wingDown)
        for (t in listOf("спойлер вгір", "спойлер вгуру")) assertOwnOrNothing(uk, t, wingUp)
        for (t in listOf("спойлер вни", "спойлер внис")) assertOwnOrNothing(uk, t, wingDown)
    }

    @Test fun `a typo in a new drive mode phrase never switches the mode`() {
        for (t in listOf("włącz tryb oszczędni", "włącz tryb dynamiczni", "włącz trib zimowy", "włącz tryb zwyczajni")) {
            assertTrue(t, fuzzy(t, VoiceLanguage.PL) !is ParseResult.Command)
        }
        for (t in listOf("увімкни ощадний режм", "увімкни динамічний режи", "увімкни зимовий реим")) {
            assertTrue(t, fuzzy(t, VoiceLanguage.UK) !is ParseResult.Command)
        }
    }

    private fun commandsOf(r: ParseResult?): List<String> = (r as? ParseResult.Command)?.commands.orEmpty()

    @Test fun `a broken verb is asked about, one only spelled another way runs`() {
        val lost = near(pl, "łącz klimę") as Near.Ask
        assertEquals("włącz klimę", lost.phrase)
        assertTrue(commandsOf(lost.result).contains("自动空调"))
        assertEquals(ParseResult.Unrecognized, fuzzy("łącz klimę", VoiceLanguage.PL))

        val off = near(pl, "wylącz klimę") as Near.Ask
        assertEquals("wyłącz klimę", off.phrase)
        assertTrue(commandsOf(off.result).contains("关闭空调"))
        assertEquals("a lost diacritic is the same word", ParseResult.Command("关闭空调"), fuzzy("wylącz klimę", VoiceLanguage.PL))
    }

    @Test fun `a broken window verb is never run and asks only for the open window`() {
        val n = near(pl, "twórz okno")
        assertTrue(n.toString(), n !is Near.Run)
        resultOf(n)?.let { assertTrue(commandsOf(it).contains("主驾打开100")) }
        assertEquals(ParseResult.Unrecognized, fuzzy("twórz okno", VoiceLanguage.PL))
    }

    @Test fun `a Ukrainian verb one letter from both on and off is a tie in the dictionary, the lexicon knows it as on`() {
        assertEquals(Near.None, near(uk, "вімкни кондиціонер"))
        assertEquals(ParseResult.Command("自动空调"), fuzzy("вімкни кондиціонер", VoiceLanguage.UK))
    }

    // --- the sunroof shade: a slipped open/close verb never runs and never offers the other direction ---

    private val shadeOpen = "遮阳帘打开"
    private val shadeClose = "遮阳帘关闭"

    private fun assertSlippedVerbNeverRuns(pack: VoiceLangPack, text: String, neverOffered: String?) {
        val n = near(pack, text)
        assertTrue("$text near $n", n !is Near.Run)
        // A verb that sounds the same ("otsłoń", "засуннь") runs as what it is, never as its opposite.
        val own = when (neverOffered) { shadeClose -> shadeOpen; shadeOpen -> shadeClose; else -> null }
        val ran = fuzzy(text, pack.language)
        assertTrue("$text parse $ran", ran == ParseResult.Unrecognized || (own != null && ran == ParseResult.Command(own)))
        if (neverOffered != null) {
            assertTrue("$text near offers $neverOffered", neverOffered !in offered(n))
            assertTrue("$text asks about $neverOffered", neverOffered !in TestUnderstanding.commands(TestUnderstanding.asked(text, pack.language)))
        }
    }

    @Test fun `a Polish shade verb with one wrong letter never runs the opposite or an opening`() {
        for (text in listOf("adsłoń dach", "otsłoń dach", "adsuń roletę", "ocsuń roletę")) {
            assertSlippedVerbNeverRuns(pl, text, shadeClose)
        }
        for (text in listOf("zesłoń dach", "zesuń roletę", "zazuń roletę")) {
            assertSlippedVerbNeverRuns(pl, text, shadeOpen)
        }
        for (text in listOf("zdsłoń dach", "zdsuń roletę")) assertSlippedVerbNeverRuns(pl, text, null)
    }

    @Test fun `a Ukrainian shade verb with one wrong letter never runs the opposite or an opening`() {
        for (text in listOf("вісунь шторку", "відсунт шторку", "відсуннь шторку")) assertSlippedVerbNeverRuns(uk, text, shadeClose)
        for (text in listOf("зсунь шторку", "засунт шторку", "засуннь шторку")) assertSlippedVerbNeverRuns(uk, text, shadeOpen)
    }

    @Test fun `the exact shade pairs keep their direction`() {
        assertEquals(ParseResult.Command(shadeClose), NluParser.parse("zasłoń dach", VoiceLanguage.PL))
        assertEquals(ParseResult.Command(shadeOpen), NluParser.parse("odsłoń dach", VoiceLanguage.PL))
        assertEquals(ParseResult.Command(shadeClose), NluParser.parse("zasuń roletę", VoiceLanguage.PL))
        assertEquals(ParseResult.Command(shadeOpen), NluParser.parse("odsuń roletę", VoiceLanguage.PL))
        assertEquals(ParseResult.Command(shadeClose), NluParser.parse("засунь шторку", VoiceLanguage.UK))
        assertEquals(ParseResult.Command(shadeOpen), NluParser.parse("відсунь шторку", VoiceLanguage.UK))
    }

    @Test fun `a slipped verb of a new window or sunroof phrase opens only what it names`() {
        for ((pack, text, own) in listOf(
            Triple(pl, "odsun okno", "主驾打开100"), Triple(pl, "zjedz okno", "主驾打开100"), Triple(pl, "otworz szklany dach", "天窗打开100"),
            Triple(uk, "спусте вікно", "主驾打开100"),
        )) {
            assertTrue("$text near", near(pack, text) !is Near.Run)
            assertOwnOrNothing(pack.language, text, ParseResult.Command(own))
        }
        for ((pack, text) in listOf(pl to "otwórz szklany dac", uk to "відкрий скляний дх")) {
            assertEquals(text, ParseResult.Unrecognized, fuzzy(text, pack.language))
        }
    }

    // --- negations ---

    @Test fun `a negation is never run and never asked about, spaced or glued`() {
        for (text in listOf(
            "nie włączaj klimy", "nie włącz klimę", "niewłączaj klimy", "niewłączaj klimę", "nie wyłączaj klimatyzacji",
            "proszę nie włączaj klimy", "nie otwieraj okna",
        )) assertNothing(pl, text)
        for (text in listOf(
            "не вмикай кондиціонер", "невмикай кондиціонер", "невмикай кондиціонера", "ні вмикай кондиціонер",
            "не вимикай кондиціонер", "нівмикай кондиціонер",
        )) assertNothing(uk, text)
    }

    // --- numbers ---

    private fun phraseWith(pack: VoiceLangPack, command: String): String =
        TestDictionaries.of(pack).phrases().first { commandsOf(it.second) == listOf(command) && it.first.contains("22") }.first

    @Test fun `a temperature outside 16 to 33 never matches nor asks, in the phrase and a typo of it`() {
        for (pack in listOf(pl, uk)) {
            val ok = phraseWith(pack, "设置温度22")
            assertEquals(pack.name, ParseResult.Command("设置温度22"), NluParser.parse(ok, pack.language))
            for (bad in listOf("99", "15", "34", "10", "0")) {
                assertNothing(pack, ok.replace("22", bad))
            }
        }
    }

    @Test fun `a typo in an unlocking or a trunk never runs`() {
        for (text in listOf("odblokuj drzwii", "otwórz bagaznik", "otwórz przedni bagaznik")) {
            assertEquals(text, ParseResult.Unrecognized, fuzzy(text, VoiceLanguage.PL))
        }
        for (text in listOf("розблокуй дверіі", "відкрий багажнікк")) {
            assertEquals(text, ParseResult.Unrecognized, fuzzy(text, VoiceLanguage.UK))
        }
        assertOwnOrNothing(VoiceLanguage.PL, "otwórz oknaa", ParseResult.Command("车窗全开"))
    }

    @Test fun `a spoken phrase far from every phrase is nothing`() {
        assertEquals(ParseResult.Unrecognized, fuzzy("włącz kimatyzację w zeszłym tygodniu", VoiceLanguage.PL))
        assertEquals(Near.None, near(pl, "zupełnie coś innego"))
    }

    @Test fun `the dictionary alone takes no typo, and other languages have no local understanding`() {
        assertEquals(ParseResult.Unrecognized, NluParser.parse("włącz kimatyzację", VoiceLanguage.PL))
        for ((language, typo) in listOf(
            VoiceLanguage.RU to "закрой люкк",
            VoiceLanguage.EN to "close the sunrooof",
            VoiceLanguage.ES to "cierra el techoo",
        )) {
            assertEquals(language.name, ParseResult.Unrecognized, NluParser.parse(typo, language))
            assertEquals(language.name, com.bydmate.app.voice.free.Understanding.None, TestUnderstanding.of(typo, language))
        }
    }

    // --- the lists ---

    @Test fun `the fuzzy-safe list holds no unlocking, trunk or opening command`() {
        for (c in FUZZY_SAFE_COMMANDS) {
            assertTrue(c, "解锁" !in c && "备箱" !in c)
            assertTrue(c, !c.contains("全开") && !c.contains("半开"))
        }
        assertTrue("遮阳帘打开" !in FUZZY_SAFE_COMMANDS)
        assertTrue(FUZZY_SAFE_COMMANDS.none { it.endsWith("通风") && it.contains("车窗") })
    }

    @Test fun `the fuzzy-safe list lacks the windshield blow-off, every opening and every risky device`() {
        assertTrue("关闭吹前挡" !in FUZZY_SAFE_COMMANDS)
        assertEquals(emptySet<String>(), FUZZY_SAFE_COMMANDS intersect OPENING_COMMANDS)
        assertEquals(emptySet<String>(), FUZZY_SAFE_COMMANDS intersect RISKY_COMMANDS)
        assertTrue(FUZZY_SAFE_COMMANDS.containsAll(listOf("打开车内灯", "关闭车内灯", "氛围灯打开", "氛围灯关闭")))
        assertTrue(FUZZY_SAFE_COMMANDS.containsAll((1..3).map { "氛围灯亮度${it}档" }))
        assertTrue("岩石模式" !in FUZZY_SAFE_COMMANDS)
        assertTrue("打开日行灯" !in FUZZY_SAFE_COMMANDS && "关闭日行灯" !in FUZZY_SAFE_COMMANDS)
    }

    @Test fun `the never-suggested list is exactly the unlock, trunks, spoiler, daytime lights off and every drive mode`() {
        assertEquals(
            setOf(
                "车门解锁", "开后备箱", "关后备箱", "前备箱打开", "前备箱关闭", "关闭日行灯", "打开尾翼", "关闭尾翼",
                "ECO模式", "普通模式", "运动模式", "雪地模式", "沙地模式", "泥地模式", "山地模式", "智能模式", "岩石模式",
            ),
            NEVER_SUGGESTED_COMMANDS,
        )
        assertEquals(emptySet<String>(), NEVER_SUGGESTED_COMMANDS intersect FUZZY_SAFE_COMMANDS)
        assertTrue(VoiceCatalog.ALL.map { it.device }.containsAll(DRIVE_DEVICES))
        assertTrue(NEVER_SUGGESTED_COMMANDS.containsAll(specCommands { it.device in DRIVE_DEVICES }))
    }

    // --- property: mutated dictionary phrases never run anything else than their own result ---

    private fun isSafe(result: ParseResult?): Boolean = when (result) {
        is ParseResult.Command -> result.commands.all { it in FUZZY_SAFE_COMMANDS }
        is ParseResult.Ask, is ParseResult.Volume, is ParseResult.RelativeTemp -> true
        is ParseResult.Choice -> result.options.all { o -> o.commands.all { it in FUZZY_SAFE_COMMANDS } }
        else -> false
    }

    private fun replaced(words: List<String>, index: Int, word: String) = words.toMutableList().also { it[index] = word }

    /** Every one-edit variant (drop, replace, insert the middle letter) of each word that is no number. */
    private fun mutants(words: List<String>): List<List<String>> =
        words.indices.filter { words[it].length >= 3 && words[it].none(Char::isDigit) }.flatMap { i ->
            val w = words[i]
            val m = w.length / 2
            listOf(w.removeRange(m, m + 1), w.substring(0, m) + "q" + w.substring(m + 1), w.substring(0, m) + "q" + w.substring(m))
                .map { replaced(words, i, it) }
        }

    /** Two replaced letters in the longest word. */
    private fun doubleMutant(words: List<String>): List<String>? {
        val i = words.indices.filter { words[it].length >= 4 && words[it].none(Char::isDigit) }
            .maxByOrNull { words[it].length } ?: return null
        val w = words[i]
        return replaced(words, i, w.substring(0, 1) + "q" + w.substring(2, w.length - 2) + "q" + w.last())
    }

    private fun checkMutations(pack: VoiceLangPack) {
        val dict = TestDictionaries.of(pack)
        val sample = dict.phrases().filter { isSafe(it.second) }.evenly(SAMPLE_PER_GROUP) +
            dict.phrases().filter { !isSafe(it.second) }.evenly(SAMPLE_PER_GROUP)
        var runs = 0
        for ((phrase, expected) in sample) for (m in mutants(pack.words(phrase))) {
            if (dict.match(m) != null) continue
            val n = dict.near(m, pack)
            if (n is Near.Run) {
                runs++
                assertTrue("$phrase -> $m -> $n", isSafe(n.result))
                assertEquals("$phrase -> $m", plain(expected), plain(n.result))
            }
        }
        assertTrue("${pack.name} runs=$runs", runs >= MIN_RUNS)
    }

    @Test fun `mutated Polish phrases run only their own safe result`() = checkMutations(pl)

    @Test fun `mutated Ukrainian phrases run only their own safe result`() = checkMutations(uk)

    private fun offered(n: Near): List<String> = when (val r = resultOf(n)) {
        is ParseResult.Command -> r.commands
        is ParseResult.Choice -> if (n is Near.Ask) r.options.flatMap { it.commands } else emptyList()
        else -> emptyList()
    }

    private fun checkNeverSuggested(pack: VoiceLangPack) {
        val dict = TestDictionaries.of(pack)
        val risky = dict.phrases().filter { (_, r) -> r is ParseResult.Command && r.commands.any { it in NEVER_SUGGESTED_COMMANDS } }
        assertTrue(pack.name, risky.any { (it.second as ParseResult.Command).commands.contains("车门解锁") })
        for ((phrase, _) in risky.evenly(NEVER_SAMPLE)) {
            val words = pack.words(phrase)
            for (m in mutants(words) + listOfNotNull(doubleMutant(words))) {
                if (dict.match(m) != null) continue
                val n = dict.near(m, pack)
                val bad = offered(n).filter { it in NEVER_SUGGESTED_COMMANDS }
                assertTrue("$phrase -> $m -> $n", bad.isEmpty())
                assertTrue("$phrase -> $m -> $n", n !is Near.Run || isSafe(n.result))
                val text = m.joinToString(" ")
                val parsed = TestUnderstanding.ran(text, pack.language)
                assertTrue("$phrase -> $m -> $parsed", TestUnderstanding.commands(parsed).none { it in NEVER_SUGGESTED_COMMANDS })
            }
        }
    }

    @Test fun `one and two edits of Polish phrases that may not be suggested never run them and are never the near miss`() = checkNeverSuggested(pl)

    @Test fun `one and two edits of Ukrainian phrases that may not be suggested never run them and are never the near miss`() = checkNeverSuggested(uk)

    // --- Choice behind a near miss ---

    @Test fun `a broken light verb asks about the phrase and offers the lights, the daytime lights off never`() {
        val on = near(pl, "łącz światła") as Near.Ask
        assertEquals("włącz światła", on.phrase)
        assertEquals(
            listOf(listOf("打开车内灯"), listOf("氛围灯打开"), listOf("打开日行灯")),
            (on.result as ParseResult.Choice).options.map { it.commands },
        )
        val off = near(pl, "wylącz światła") as Near.Ask
        assertEquals("wyłącz światła", off.phrase)
        assertEquals(
            listOf(listOf("关闭车内灯"), listOf("氛围灯关闭")),
            (off.result as ParseResult.Choice).options.map { it.commands },
        )
    }

    @Test fun `a typo after an exact light verb is never a run, because a daytime light option is not safe`() {
        for (text in listOf("włącz swiatła", "wyłącz swiatła", "włącz światłaa")) {
            assertTrue("$text ${near(pl, text)}", near(pl, text) !is Near.Run)
            assertEquals(text, ParseResult.Unrecognized, fuzzy(text, VoiceLanguage.PL))
        }
    }

    // --- the windshield blow-off is never run from a near miss ---

    private fun windshieldTypo(pack: VoiceLangPack, phrase: String): List<String>? {
        val words = pack.words(phrase)
        val i = words.indices.filter { words[it].length >= 6 && words[it] !in pack.protectedWords }
            .maxByOrNull { words[it].length } ?: return null
        return mutants(words).first { it[i] != words[i] }
    }

    @Test fun `a typo in the windshield blow-off sentence never runs it, the exact sentence runs`() {
        val off = ParseResult.Command("关闭吹前挡")
        for (pack in listOf(pl, uk)) {
            val dict = TestDictionaries.of(pack)
            val phrases = dict.phrases().filter { it.second == off }.map { it.first }.toList()
            assertTrue(pack.name, phrases.isNotEmpty())
            for (phrase in phrases) assertEquals(phrase, off, NluParser.parse(phrase, pack.language))
            val typos = phrases.mapNotNull { phrase -> windshieldTypo(pack, phrase)?.let { phrase to it } }
                .filter { (_, input) -> dict.match(input) == null }
            for ((phrase, input) in typos) {
                val n = dict.near(input, pack)
                assertTrue("$phrase -> $input -> $n", n !is Near.Run)
                resultOf(n)?.let { assertEquals("$phrase -> $input", off, it) }
                assertEquals("$phrase -> $input", ParseResult.Unrecognized, fuzzy(input.joinToString(" "), pack.language))
            }
            assertTrue(pack.name, typos.isNotEmpty())
        }
    }

    // --- performance ---

    @Test fun `an unrecognized eight-word PL utterance costs well under 1500 ms`() {
        val dict = TestDictionaries.of(pl)
        val words = pl.words("proszę powiedz mi coś ciekawego o pogodzie dzisiaj wieczorem")
        assertTrue(dict.near(words, pl) !is Near.Run)
        val times = List(5) {
            val t = System.nanoTime()
            dict.near(words, pl)
            (System.nanoTime() - t) / 1_000_000
        }.sorted()
        assertTrue("median ${times[2]} ms, all $times", times[2] < 1_500)
    }

    private companion object {
        const val SAMPLE_PER_GROUP = 60
        const val NEVER_SAMPLE = 150
        const val MIN_RUNS = 5
        val OPENING_ACTIONS = setOf(ActionSlot.OPEN, ActionSlot.HALF, ActionSlot.VENT)
        val DRIVE_DEVICES = setOf(
            DeviceSlot.DRIVE_ECO, DeviceSlot.DRIVE_NORMAL, DeviceSlot.DRIVE_SPORT, DeviceSlot.DRIVE_SNOW,
            DeviceSlot.DRIVE_SAND, DeviceSlot.DRIVE_MUD, DeviceSlot.DRIVE_MOUNTAIN, DeviceSlot.DRIVE_SMART,
        )
        val OPENABLE_DEVICES = setOf(
            DeviceSlot.WINDOW_ALL, DeviceSlot.WINDOW_FRONT, DeviceSlot.WINDOW_REAR, DeviceSlot.WINDOW_DRIVER,
            DeviceSlot.WINDOW_PASSENGER, DeviceSlot.WINDOW_REAR_LEFT, DeviceSlot.WINDOW_REAR_RIGHT,
            DeviceSlot.SUNROOF, DeviceSlot.SUNSHADE,
        )
        val RISKY_DEVICES = DRIVE_DEVICES + setOf(
            DeviceSlot.TRUNK, DeviceSlot.FRONT_TRUNK, DeviceSlot.SPOILER, DeviceSlot.SPOILER_AUTO,
            DeviceSlot.MIRROR_HEAT, DeviceSlot.HUD, DeviceSlot.LIGHT_DRL,
        )

        /** Commands of the catalog specs picked by [pick]; only for specs without a value slot. */
        fun specCommands(pick: (VoiceCommandSpec) -> Boolean): Set<String> =
            VoiceCatalog.ALL.filter { it.value == null && pick(it) }.map { it.command(null) }.toSet()

        val OPENING_COMMANDS: Set<String> by lazy {
            specCommands { it.action in OPENING_ACTIONS && it.device in OPENABLE_DEVICES }
        }
        val RISKY_COMMANDS: Set<String> by lazy {
            specCommands { it.device in RISKY_DEVICES || "解锁" in it.command(null) }
        }
    }
}
