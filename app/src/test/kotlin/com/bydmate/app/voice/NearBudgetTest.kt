package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How many wrong letters the dictionary bears, on small dictionaries; real phrases are in [LocalVoiceFuzzyTest]. */
class NearBudgetTest {

    private val pl = VoiceLangPack.PL
    private val uk = VoiceLangPack.UK

    // --- budgets on a small dictionary ---

    private fun dict(vararg lines: String) = VoiceDictionary.parse(lines.joinToString("\n"), pl)

    private fun nearOf(d: VoiceDictionary, text: String) = d.near(pl.words(text), pl)

    private val auto = ParseResult.Command("自动空调")

    @Test fun `run allows 1 edit for 5 to 9 letters and 2 for 10 or more`() {
        val five = dict("klima => 自动空调")
        assertEquals(Near.Run(auto), nearOf(five, "kloma"))
        val nine = dict("klimatyka => 自动空调")
        assertEquals(Near.Run(auto), nearOf(nine, "klimatyko"))
        assertTrue(nearOf(nine, "klimatuko") !is Near.Run)
        val ten = dict("klimatykaa => 自动空调")
        assertEquals(Near.Run(auto), nearOf(ten, "klimatuxaa"))
        val twelve = dict("klimatyzacja => 自动空调")
        assertEquals(Near.Run(auto), nearOf(twelve, "klimatyzacbb"))
        assertTrue(nearOf(twelve, "klimatyzabbb") !is Near.Run)
    }

    @Test fun `ask reaches 2 edits up to 9 letters, 30 percent beyond, and never past 4`() {
        assertEquals(Near.Ask("klima", auto), nearOf(dict("klima => 自动空调"), "klomo"))
        assertEquals(Near.None, nearOf(dict("klima => 自动空调"), "kxomo"))
        assertEquals(Near.Ask("klimatyk", auto), nearOf(dict("klimatyk => 自动空调"), "klimotuk"))
        assertEquals(Near.None, nearOf(dict("klimatyk => 自动空调"), "klimoxuk"))
        assertEquals(Near.Ask("klimatyzacja", auto), nearOf(dict("klimatyzacja => 自动空调"), "klimatyzabbb"))
        assertEquals(Near.None, nearOf(dict("klimatyzacja => 自动空调"), "klimatyzbbbb"))
    }

    @Test fun `a single word under 5 letters and a text under 5 letters never match`() {
        assertEquals(Near.None, nearOf(dict("klim => 自动空调"), "klin"))
        assertEquals(Near.None, nearOf(dict("xyz w => 自动空调"), "xyz v"))
        assertEquals(Near.None, nearOf(dict("abc d => 自动空调"), "abc e"))
    }

    @Test fun `single word keys of 4 and 5 letters are never reached by a shorter word from the real dictionaries`() {
        for (pack in listOf(pl, uk)) {
            val dict = TestDictionaries.of(pack)
            val keys = dict.byKey.keys.filter { ' ' !in it && '#' !in it }
            for (key in keys.filter { it.length == 5 }) {
                val short = key.removeRange(2, 3)
                if (dict.match(listOf(short)) == null) assertEquals("${pack.name} $key -> $short", Near.None, dict.near(listOf(short), pack))
            }
            for (key in keys.filter { it.length == 4 }) {
                val short = key.substring(0, 1) + "q" + key.substring(2)
                assertEquals("${pack.name} $key -> $short", Near.None, dict.near(listOf(short), pack))
            }
        }
    }

    @Test fun `a tie of different results is neither run nor asked, a tie of one result still runs`() {
        assertEquals(Near.None, nearOf(dict("klima => 自动空调", "klimy => 关闭空调"), "klimo"))
        assertEquals(Near.Run(auto), nearOf(dict("klima => 自动空调", "klimy => 自动空调"), "klimo"))
    }

    @Test fun `a tie across a protected verb is no question either`() {
        val d = dict("włącz klimatyzację => 自动空调", "wyłącz klimatyzację => 关闭空调")
        assertEquals(Near.None, nearOf(d, "yłącz klimatyzację"))
        assertEquals(Near.Ask("włącz klimatyzację", auto), nearOf(d, "wącz klimatyzację"))
    }

    @Test fun `the asked phrase of a tie of one result is the first one alphabetically`() {
        val open = ParseResult.Command("主驾打开100")
        assertEquals(Near.Ask("klimb", open), nearOf(dict("klimz => 主驾打开100", "klimb => 主驾打开100"), "klimx"))
    }

    @Test fun `the question spells the numbers of the utterance and a number out of range asks nothing`() {
        val d = dict("range pct: 10..99", "otwórz okno na {pct} procent => 主驾{pct}")
        assertEquals(Near.Ask("otwórz okno na 50 procent", ParseResult.Command("主驾50")), nearOf(d, "twórz okno na 50 procent"))
        assertEquals(Near.None, nearOf(d, "twórz okno na 5 procent"))
        val t = dict("range temp: 16..33", "ustaw temperaturę na {temp} stopni => 设置温度{temp}")
        assertEquals(Near.Run(ParseResult.Command("设置温度22")), nearOf(t, "ustaw temperatórę na 22 stopni"))
        assertEquals(Near.Run(ParseResult.Command("设置温度22")), nearOf(t, "ustwa temperaturę na 22 stopni"))
        assertEquals(Near.None, nearOf(t, "ustaw temperaturę na 40 stopni"))
    }

    @Test fun `a command with a never-suggested part is never asked, a mirror or a window is`() {
        val d = dict(
            "odblokuj drzwi => 车门解锁", "otwórz bagażnik => 开后备箱", "otwórz przedni bagażnik => 前备箱打开",
            "zamknij bagażnik => 关后备箱", "zamknij przedni bagażnik => 前备箱关闭",
            "włącz tryb sportowy => 运动模式", "włącz tryb ekonomiczny => ECO模式",
            "wyłącz światła dzienne => 关闭日行灯", "podnieś spoiler => 打开尾翼",
            "otwórz okna i bagażnik => 车窗全开 + 开后备箱",
            "otwórz okno kierowcy => 主驾打开100", "wyłącz ogrzewanie lusterek => 关闭后视镜加热",
        )
        for (text in listOf(
            "odblokuj drzwii", "otwórz bagażnikk", "otwórz przedni bagażnikk", "zamknij bagażnikk",
            "zamknij przedni bagażnikk", "włącz tryb sportwy", "włącz tryb ekonomiczy", "wyłącz światła dzienee",
            "podnieś spoiller", "otwórz okna i bagażnikk",
        )) assertEquals(text, Near.None, nearOf(d, text))
        assertEquals(Near.Ask("otwórz okno kierowcy", ParseResult.Command("主驾打开100")), nearOf(d, "otwórz oknoo kierowcy"))
        assertEquals(
            Near.Ask("wyłącz ogrzewanie lusterek", ParseResult.Command("关闭后视镜加热")),
            nearOf(d, "wyłącz ogrzewanie lusterekk"),
        )
    }

    // --- input limit: more than 20 words or 200 characters never matches nor asks ---

    private fun typoed(words: List<String>): List<String> {
        val w = words[0]
        return listOf(w.substring(0, w.length / 2) + "z" + w.substring(w.length / 2 + 1)) + words.drop(1)
    }

    private fun assertLimit(words: List<String>, fits: Boolean) {
        val d = dict("${words.joinToString(" ")} => 自动空调")
        val typo = typoed(words)
        val label = "${words.size} words, ${words.joinToString(" ").length} chars"
        assertEquals(label, ParseResult.Command("自动空调"), d.match(words))
        assertEquals(label, if (fits) Near.Run(ParseResult.Command("自动空调")) else Near.None, d.near(typo, pl))
        assertEquals(label, fits, VoicePhrase.isNear(typo.joinToString(" "), words.joinToString(" ")))
    }

    @Test fun `twenty words are matched, twenty-one are not`() {
        assertLimit(List(20) { "klima" }, fits = true)
        assertLimit(List(21) { "klima" }, fits = false)
    }

    @Test fun `two hundred characters are matched, two hundred and one are not`() {
        assertLimit(listOf("a".repeat(66), "b".repeat(66), "c".repeat(66)), fits = true)
        assertLimit(listOf("a".repeat(66), "b".repeat(66), "c".repeat(67)), fits = false)
    }

    // --- edit distance unit ---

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
    }

    @Test fun `the phrase budget is 0 under 5 letters, 1 up to 9 and 2 from 10`() {
        assertEquals(listOf(0, 0, 1, 1, 2, 2), listOf(0, 4, 5, 9, 10, 40).map(FuzzyWords::phraseBudget))
    }

    @Test fun `the distance ignores spaces, stops at the limit and reuses its rows`() {
        val rows = EditRows()
        assertEquals(0, rows.distance("za ciepło", "zaciepło", 2))
        assertEquals(0, rows.distance("zaciepło", "za ciepło", 2))
        assertEquals(1, rows.distance("klima", "klimo", 2))
        assertEquals(3, rows.distance("abcdef", "uvwxyz", 2))
        assertEquals(2, rows.distance("a".repeat(300), "a".repeat(298), 2))
        assertEquals(1, rows.distance("klima", "klimo", 2))
        rows.query("zimnami")
        assertEquals(1, rows.distanceTo("zimno mi", 2))
        assertEquals(3, rows.distanceTo("xyzxyzxyz", 2))
    }
}
