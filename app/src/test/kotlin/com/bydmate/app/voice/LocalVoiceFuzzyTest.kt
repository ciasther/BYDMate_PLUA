package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PL/UK ASR-slip tolerance: [VoiceDictionary.matchNear] and the "did you mean" [VoiceDictionary.suggest]. */
class LocalVoiceFuzzyTest {

    private fun fuzzy(text: String, language: VoiceLanguage) = NluParser.parse(text, language, fuzzy = true)

    private fun cmd(text: String, language: VoiceLanguage): String? =
        (fuzzy(text, language) as? ParseResult.Command)?.command

    // --- goldens ---

    @Test fun `typos in safe PL and UK commands still resolve`() {
        assertEquals("自动空调", cmd("włącz kimatyzację", VoiceLanguage.PL))
        assertEquals("设置温度22", cmd("ustaw temperature na 22 stopnie", VoiceLanguage.PL))
        assertEquals("设置温度22", cmd("Встановить температуру на 22 градуси", VoiceLanguage.UK))
        assertEquals(
            ParseResult.Ask(VehicleQuestion.SOC),
            fuzzy("jaki jest poziom baterri", VoiceLanguage.PL),
        )
    }

    // --- negatives ---

    @Test fun `typos in commands outside the safe list stay unrecognized`() {
        for (text in listOf("odblokuj drzwii", "otwórz bagaznik", "otwórz przedni bagaznik", "otwórz oknaa")) {
            assertEquals(text, ParseResult.Unrecognized, fuzzy(text, VoiceLanguage.PL))
        }
        for (text in listOf("розблокуй дверіі", "відкрий багажнікк")) {
            assertEquals(text, ParseResult.Unrecognized, fuzzy(text, VoiceLanguage.UK))
        }
    }

    @Test fun `protected words, short words and number slots never change`() {
        assertEquals(ParseResult.Unrecognized, fuzzy("wlacz kimatyzację", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, fuzzy("Увімкний кондиціонер", VoiceLanguage.UK))
        assertEquals(ParseResult.Unrecognized, fuzzy("ustaw temperaturę ma 22 stopnie", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, fuzzy("ustaw temperature na 35 stopni", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, fuzzy("ustaw temperature na 10 stopni", VoiceLanguage.PL))
    }

    @Test fun `a different word count is never a near match`() {
        assertEquals(ParseResult.Unrecognized, fuzzy("włącz kimatyzację teraz proszę natychmiast", VoiceLanguage.PL))
        assertEquals(ParseResult.Unrecognized, fuzzy("kimatyzację", VoiceLanguage.PL))
    }

    @Test fun `fuzzy is off without the flag and for RU EN ES`() {
        assertEquals(ParseResult.Unrecognized, NluParser.parse("włącz kimatyzację", VoiceLanguage.PL, fuzzy = false))
        for ((language, typo) in listOf(
            VoiceLanguage.RU to "закрой люкк",
            VoiceLanguage.EN to "close the sunrooof",
            VoiceLanguage.ES to "cierra el techoo",
        )) {
            assertEquals(language.name, NluParser.parse(typo, language, false), NluParser.parse(typo, language, true))
            assertEquals(language.name, ParseResult.Unrecognized, NluParser.parse(typo, language, true))
            assertNull(language.name, NluParser.suggest(typo, language))
        }
    }

    // --- safety structure ---

    @Test fun `the fuzzy-safe list holds no unlocking, trunk or opening command`() {
        for (c in FUZZY_SAFE_COMMANDS) {
            assertTrue(c, "解锁" !in c && "备箱" !in c)
            assertTrue(c, !c.contains("全开") && !c.contains("半开"))
        }
        assertTrue("遮阳帘打开" !in FUZZY_SAFE_COMMANDS)
        assertTrue(FUZZY_SAFE_COMMANDS.none { it.endsWith("通风") && it.contains("车窗") })
    }

    @Test fun `the fuzzy-safe list lacks the windshield blow-off, every opening and every never-command`() {
        assertTrue("关闭吹前挡" !in FUZZY_SAFE_COMMANDS)
        assertEquals(emptySet<String>(), FUZZY_SAFE_COMMANDS intersect OPENING_COMMANDS)
        assertEquals(emptySet<String>(), FUZZY_SAFE_COMMANDS intersect NEVER_COMMANDS)
    }

    @Test fun `the suggestable list is the fuzzy-safe list plus window, sunroof and sunshade opening only`() {
        assertTrue(SUGGESTABLE_COMMANDS.containsAll(FUZZY_SAFE_COMMANDS))
        assertTrue(VoiceCatalog.ALL.map { it.device }.containsAll(NEVER_DEVICES))
        assertTrue(NEVER_COMMANDS.isNotEmpty())
        assertEquals(emptySet<String>(), SUGGESTABLE_COMMANDS intersect NEVER_COMMANDS)
        assertTrue(SUGGESTABLE_COMMANDS.none { "解锁" in it || "备箱" in it })
        assertTrue("关闭吹前挡" !in SUGGESTABLE_COMMANDS)
        val opening = specCommands {
            it.action in OPENING_ACTIONS &&
                (it.device.name.startsWith("WINDOW") || it.device == DeviceSlot.SUNROOF || it.device == DeviceSlot.SUNSHADE)
        }
        assertEquals(opening, SUGGESTABLE_COMMANDS - FUZZY_SAFE_COMMANDS)
    }

    // --- property: mutated dictionary phrases never run anything unsafe ---

    private fun mutations(word: String): List<String> = listOf(
        word.removeRange(word.length / 2, word.length / 2 + 1),
        word.substring(0, word.length / 2) + "q" + word.substring(word.length / 2 + 1),
        word.substring(0, word.length / 2) + "q" + word.substring(word.length / 2),
    )

    private fun isSafe(result: ParseResult?): Boolean = when (result) {
        is ParseResult.Command -> result.commands.all { it in FUZZY_SAFE_COMMANDS }
        is ParseResult.Ask, is ParseResult.Volume, is ParseResult.RelativeTemp -> true
        else -> false
    }

    private fun replaced(words: List<String>, index: Int, word: String) =
        words.toMutableList().also { it[index] = word }

    /** One edited phrase: [guarded] when the edit hit a protected or short word. */
    private class Probe(val phrase: String, val expected: ParseResult, val input: List<String>, val guarded: Boolean)

    private fun probes(pack: VoiceLangPack, phrase: String, expected: ParseResult): List<Probe> {
        val words = pack.words(phrase)
        val longest = words.indices.filter { words[it].length >= 6 && words[it] !in pack.protectedWords }
            .maxByOrNull { words[it].length }
        val guarded = words.indices.filter { words[it].length >= 2 && (words[it].length < 6 || words[it] in pack.protectedWords) }
            .minByOrNull { words[it].length }
        val open = longest?.let { i -> mutations(words[i]).map { Probe(phrase, expected, replaced(words, i, it), false) } }
        val shut = guarded?.let { i ->
            val w = words[i]
            Probe(phrase, expected, replaced(words, i, w.substring(0, w.length / 2) + "q" + w.substring(w.length / 2 + 1)), true)
        }
        return open.orEmpty() + listOfNotNull(shut)
    }

    private fun checkPack(pack: VoiceLangPack) {
        val dict = TestDictionaries.of(pack)
        val sample = dict.phrases().filter { isSafe(it.second) }.evenly(SAMPLE_PER_GROUP) +
            dict.phrases().filter { !isSafe(it.second) }.evenly(SAMPLE_PER_GROUP)
        val probes = sample.flatMap { (phrase, expected) -> probes(pack, phrase, expected) }
            .filter { dict.match(it.input) == null }
        assertTrue("${pack.name} probes=${probes.size}", probes.size <= MAX_CALLS)
        var hits = 0
        for (p in probes) {
            val got = dict.matchNear(p.input, pack.protectedWords)
            if (got != null) hits++
            if (got != null && !p.guarded) assertEquals("${p.phrase} -> ${p.input}", p.expected, got)
            assertTrue("${p.phrase} -> ${p.input} -> $got", got == null || isSafe(got))
        }
        assertTrue("${pack.name} hits=$hits", hits >= MIN_HITS)
    }

    @Test fun `mutated Polish phrases match only their own safe output`() = checkPack(VoiceLangPack.PL)

    @Test fun `mutated Ukrainian phrases match only their own safe output`() = checkPack(VoiceLangPack.UK)

    private fun offerable(result: ParseResult?): Boolean = when (result) {
        is ParseResult.Ask, is ParseResult.Volume, is ParseResult.RelativeTemp -> true
        is ParseResult.Command -> result.commands.all { it in SUGGESTABLE_COMMANDS }
        else -> false
    }

    private fun assertNoForbiddenOffer(pack: VoiceLangPack, dict: VoiceDictionary, phrase: String) {
        val words = pack.words(phrase)
        val i = words.indices.maxByOrNull { words[it].length } ?: return
        for (word in listOf(mutations(words[i])[1], words[i].dropLast(1) + "qq")) {
            val input = replaced(words, i, word)
            val s = dict.suggest(input)
            assertTrue("$phrase -> $input -> ${s?.phrase}", s == null || offerable(s.result))
            val near = dict.matchNear(input, pack.protectedWords)
            assertTrue("$phrase -> $input -> $near", near == null || isSafe(near))
        }
    }

    @Test fun `one and two edits of phrases that may not be suggested never offer a forbidden command`() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val dict = TestDictionaries.of(pack)
            val risky = dict.phrases().filter { !offerable(it.second) }
            assertTrue(pack.name, risky.any())
            assertTrue(pack.name, risky.any { (it.second as? ParseResult.Command)?.commands.orEmpty().any { c -> "解锁" in c } })
            for ((phrase, _) in risky.evenly(SAMPLE_PER_GROUP * 2)) assertNoForbiddenOffer(pack, dict, phrase)
        }
    }

    // --- the windshield blow-off is exact-only ---

    private fun windshieldTypo(pack: VoiceLangPack, phrase: String): List<String>? {
        val words = pack.words(phrase)
        val i = words.indices.filter { words[it].length >= 6 && words[it] !in pack.protectedWords }
            .maxByOrNull { words[it].length } ?: return null
        return replaced(words, i, mutations(words[i])[1])
    }

    @Test fun `a typo in the windshield blow-off sentence matches and suggests nothing, the exact sentence runs`() {
        val off = ParseResult.Command("关闭吹前挡")
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val dict = TestDictionaries.of(pack)
            val phrases = dict.phrases().filter { it.second == off }.map { it.first }.toList()
            assertTrue(pack.name, phrases.isNotEmpty())
            var typos = 0
            for (phrase in phrases) {
                assertEquals(phrase, off, NluParser.parse(phrase, pack.language))
                val input = windshieldTypo(pack, phrase) ?: continue
                typos++
                assertTrue("$phrase -> $input is within budget", VoicePhrase.isNear(input.joinToString(" "), phrase))
                assertNull("$phrase -> $input", dict.matchNear(input, pack.protectedWords))
                assertNull("$phrase -> $input", dict.suggest(input))
                val parsed = NluParser.parse(input.joinToString(" "), pack.language, fuzzy = true)
                assertTrue("$phrase -> $input -> $parsed", "关闭吹前挡" !in (parsed as? ParseResult.Command)?.commands.orEmpty())
            }
            assertTrue(pack.name, typos > 0)
        }
    }

    // --- input limit: more than 20 words or 200 characters never matches nor suggests ---

    private fun typoed(words: List<String>): List<String> {
        val w = words[0]
        return listOf(w.substring(0, w.length / 2) + "z" + w.substring(w.length / 2 + 1)) + words.drop(1)
    }

    private fun assertLimit(words: List<String>, fits: Boolean) {
        val d = dict("${words.joinToString(" ")} => 自动空调")
        val typo = typoed(words)
        val label = "${words.size} words, ${words.joinToString(" ").length} chars"
        assertEquals(label, ParseResult.Command("自动空调"), d.match(words))
        assertEquals(label, fits, d.matchNear(typo, VoiceLangPack.PL.protectedWords) == ParseResult.Command("自动空调"))
        assertEquals(label, fits, d.suggest(typo)?.result == ParseResult.Command("自动空调"))
        assertEquals(label, fits, VoicePhrase.isNear(typo.joinToString(" "), words.joinToString(" ")))
    }

    @Test fun `twenty words are fuzzy-matched and suggested, twenty-one are not`() {
        assertLimit(List(20) { "klima" }, fits = true)
        assertLimit(List(21) { "klima" }, fits = false)
    }

    @Test fun `two hundred characters are fuzzy-matched and suggested, two hundred and one are not`() {
        assertLimit(listOf("a".repeat(66), "b".repeat(66), "c".repeat(66)), fits = true)
        assertLimit(listOf("a".repeat(66), "b".repeat(66), "c".repeat(67)), fits = false)
    }

    // --- suggest on a small dictionary ---

    private fun dict(vararg lines: String) = VoiceDictionary.parse(lines.joinToString("\n"), VoiceLangPack.PL)

    private fun suggest(d: VoiceDictionary, text: String) = d.suggest(VoiceLangPack.PL.words(text))

    @Test fun `suggest returns the nearest phrase and spells the numbers`() {
        val d = dict("range temp: 16..33", "ustaw temperaturę na {temp} stopni => 设置温度{temp}")
        val s = suggest(d, "ustwa temperaturę na 22 stopni")
        assertNotNull(s)
        assertEquals("ustaw temperaturę na 22 stopni", s!!.phrase)
        assertEquals(ParseResult.Command("设置温度22"), s.result)
    }

    @Test fun `suggest refuses a single word, a too short text and a far text`() {
        val d = dict("kimatyzacja => 自动空调", "włącz klimatyzację => 自动空调")
        assertNull(suggest(d, "klimatyzacj"))
        assertNull(suggest(d, "ab c"))
        assertNull(suggest(d, "włącz zupełnie coś innego"))
    }

    @Test fun `suggest is null when a rival phrase with another output is close`() {
        val d = dict("włącz klimatyzację => 自动空调", "wyłącz klimatyzację => 关闭空调")
        assertNull(suggest(d, "wącz klimatyzację"))
    }

    @Test fun `suggest never offers an unlock, a trunk, a drive mode, a light, a spoiler, a mirror, the HUD or the blow-off`() {
        val d = dict(
            "odblokuj drzwi => 车门解锁", "otwórz bagażnik => 开后备箱", "otwórz przedni bagażnik => 前备箱打开",
            "zamknij bagażnik => 关后备箱", "zamknij przedni bagażnik => 前备箱关闭",
            "włącz tryb sportowy => 运动模式", "włącz tryb ekonomiczny => ECO模式",
            "wyłącz światła dzienne => 关闭日行灯", "włącz światła dzienne => 打开日行灯",
            "podnieś spoiler => 打开尾翼", "wyłącz ogrzewanie lusterek => 关闭后视镜加热",
            "włącz wyświetlacz przezierny => 打开抬头显示", "wyłącz nawiew szyby => 关闭吹前挡",
        )
        for (text in listOf(
            "odblokuj drzwii", "otwórz bagażnikk", "otwórz przedni bagażnikk", "zamknij bagażnikk",
            "zamknij przedni bagażnikk", "włącz tryb sportwy", "włącz tryb ekonomiczy", "wyłącz światła dzienee",
            "włącz światła dzienee", "podnieś spoiller", "wyłącz ogrzewanie lusterekk",
            "włącz wyświetlacz przeziernyy", "wyłącz nawiew szybyy",
        )) assertNull(text, suggest(d, text))
    }

    @Test fun `suggest offers a window opening and refuses a command mixed with a forbidden one`() {
        val d = dict("otwórz okno kierowcy => 主驾打开100", "otwórz okna i bagażnik => 车窗全开 + 开后备箱")
        assertEquals(ParseResult.Command("主驾打开100"), suggest(d, "otwórz oknoo kierowcy")?.result)
        assertNull(suggest(d, "otwórz okna i bagażnikk"))
    }

    // --- edit budget unit ---

    @Test fun `FuzzyWords budgets 0, 1 and 2 edits by the shorter word`() {
        val rows = EditRows()
        fun e(a: String, b: String) = FuzzyWords.edits(a, b, 0, b.length, rows)
        assertEquals(0, e("klimat", "klimat"))
        assertEquals(1, e("klimat", "kllimat"))
        assertEquals(FuzzyWords.NONE, e("klim", "klin"))
        assertEquals(FuzzyWords.NONE, e("klimat", "kllimaat"))
        assertEquals(2, e("klimatyzacja", "klimatyzacjbb"))
        assertEquals(FuzzyWords.NONE, e("klimatyzacja", "klimatyzabbb"))
        assertEquals(FuzzyWords.NONE, e("klimat", "plimat" + "x"))
        assertEquals(FuzzyWords.NONE, FuzzyWords.edits("klimat", "kllimat", 0, 7, EditRows(setOf("klimat"))))
    }

    // --- performance ---

    @Test fun `an unrecognized eight-word PL utterance costs well under 1500 ms`() {
        val pack = VoiceLangPack.PL
        val dict = TestDictionaries.of(pack)
        val words = pack.words("proszę powiedz mi coś ciekawego o pogodzie dzisiaj wieczorem")
        dict.matchNear(words, pack.protectedWords)
        dict.suggest(words)
        val times = List(5) {
            val t = System.nanoTime()
            dict.matchNear(words, pack.protectedWords)
            dict.suggest(words)
            (System.nanoTime() - t) / 1_000_000
        }.sorted()
        assertTrue("median ${times[2]} ms, all $times", times[2] < 1_500)
    }

    private companion object {
        const val SAMPLE_PER_GROUP = 75
        const val MAX_CALLS = 600
        const val MIN_HITS = 5
        val OPENING_ACTIONS = setOf(ActionSlot.OPEN, ActionSlot.HALF, ActionSlot.VENT)
        val NEVER_DEVICES = setOf(
            DeviceSlot.TRUNK, DeviceSlot.FRONT_TRUNK, DeviceSlot.SPOILER, DeviceSlot.SPOILER_AUTO,
            DeviceSlot.MIRROR_HEAT, DeviceSlot.HUD, DeviceSlot.LIGHT_AMBIENT, DeviceSlot.LIGHT_DRL,
            DeviceSlot.LIGHT_INTERIOR, DeviceSlot.DRIVE_ECO, DeviceSlot.DRIVE_NORMAL, DeviceSlot.DRIVE_SPORT,
            DeviceSlot.DRIVE_SNOW, DeviceSlot.DRIVE_SAND, DeviceSlot.DRIVE_MUD, DeviceSlot.DRIVE_MOUNTAIN,
            DeviceSlot.DRIVE_SMART,
        )

        /** Commands of the catalog specs picked by [pick]; only for specs without a value slot. */
        fun specCommands(pick: (VoiceCommandSpec) -> Boolean): Set<String> =
            VoiceCatalog.ALL.filter(pick).map { it.command(null) }.toSet()

        val OPENING_COMMANDS: Set<String> by lazy { specCommands { it.action in OPENING_ACTIONS } }
        val NEVER_COMMANDS: Set<String> by lazy {
            specCommands { it.device in NEVER_DEVICES || "解锁" in it.command(null) }
        }
    }
}
