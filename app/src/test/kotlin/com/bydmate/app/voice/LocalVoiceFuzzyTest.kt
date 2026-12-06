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

    @Test fun `every unlock or trunk-opening output in the local dictionaries is excluded from suggestions`() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val risky = dictionaries.getValue(pack).phrases()
                .flatMap { (it.second as? ParseResult.Command)?.commands.orEmpty() }
                .filter { "解锁" in it || ("备箱" in it && "关" !in it) }
                .toSet()
            assertTrue(pack.name, risky.isNotEmpty())
            assertEquals(pack.name, emptySet<String>(), risky - NO_SUGGEST_COMMANDS)
        }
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

    /** [n] items spread evenly over [items], deterministic. */
    private fun <T> evenly(items: List<T>, n: Int): List<T> =
        if (items.size <= n) items else List(n) { items[it * items.size / n] }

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
        val dict = dictionaries.getValue(pack)
        val (allowed, other) = dict.phrases().toList().partition { isSafe(it.second) }
        val sample = evenly(allowed, SAMPLE_PER_GROUP) + evenly(other, SAMPLE_PER_GROUP)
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

    @Test fun `two-edit mutations of unlock and trunk phrases are never suggested`() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val dict = dictionaries.getValue(pack)
            val risky = dict.phrases().filter { (_, r) ->
                r is ParseResult.Command && r.commands.any { it in NO_SUGGEST_COMMANDS }
            }.toList()
            assertTrue(pack.name, risky.isNotEmpty())
            for ((phrase, _) in evenly(risky, SAMPLE_PER_GROUP * 2)) {
                val words = pack.words(phrase)
                val i = words.indices.maxByOrNull { words[it].length } ?: continue
                val input = replaced(words, i, words[i].dropLast(1) + "qq")
                val s = dict.suggest(input)
                val bad = (s?.result as? ParseResult.Command)?.commands.orEmpty().filter { it in NO_SUGGEST_COMMANDS }
                assertTrue("$phrase -> $input -> ${s?.phrase}", bad.isEmpty())
                assertTrue("$phrase -> $input", s?.result !is ParseResult.Navigate && s?.result != ParseResult.Music)
            }
        }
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

    @Test fun `suggest never offers an unlock or a trunk`() {
        val d = dict("odblokuj drzwi => 车门解锁", "otwórz bagażnik => 开后备箱", "otwórz przedni bagażnik => 前备箱打开")
        assertNull(suggest(d, "odblokuj drzwii"))
        assertNull(suggest(d, "otwórz bagażnikk"))
        assertNull(suggest(d, "otwórz przedni bagażnikk"))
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
        val dict = dictionaries.getValue(pack)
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
        val dictionaries: Map<VoiceLangPack, VoiceDictionary> by lazy {
            listOf(VoiceLangPack.PL, VoiceLangPack.UK).associateWith { VoiceDictionary.load(it) }
        }
    }
}
