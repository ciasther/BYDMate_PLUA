package com.bydmate.app.voice.free

import com.bydmate.app.voice.CourtesyKind
import com.bydmate.app.voice.NEVER_SUGGESTED_COMMANDS
import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.RuGoldenCorpus
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/** What the driver's own words come to: at once, after a question, after the previous turn, or not at all. */
class LocalUnderstandingTest {

    private fun ran(text: String, language: VoiceLanguage, memory: TurnMemory? = null, names: KnownNames = KnownNames.NONE): String {
        val u = TestUnderstanding.of(text, language, memory, names)
        return if (u is Understanding.Run) RuGoldenCorpus.render(u.result) else u.toString()
    }

    private fun assertRuns(language: VoiceLanguage, expected: String, vararg texts: String) {
        for (text in texts) assertEquals("$language: $text", expected, ran(text, language))
    }

    private fun assertAsks(language: VoiceLanguage, command: String, vararg texts: String) {
        for (text in texts) {
            val u = TestUnderstanding.of(text, language)
            assertTrue("$language: $text -> $u", u is Understanding.Confirm)
            assertEquals("$language: $text", command, RuGoldenCorpus.render((u as Understanding.Confirm).result))
        }
    }

    // --- risky wishes in own words ---

    private val riskyPl = mapOf(
        "车门解锁" to "otwórz mi auto", "开后备箱" to "podnieś klapę z tyłu", "关后备箱" to "opuść mi klapę bagażnika",
        "前备箱打开" to "weź mi otwórz przedni bagażnik", "前备箱关闭" to "domknij przedni bagażnik",
        "关闭日行灯" to "wyłącz mi te światła dzienne", "打开尾翼" to "wysuń mi spoiler", "关闭尾翼" to "schowaj mi spoiler",
        "尾翼自动模式" to "ustaw spoiler na automat", "ECO模式" to "przełącz mi na tryb eko", "普通模式" to "wróć do zwykłego trybu jazdy",
        "运动模式" to "chcę pojechać dynamicznie na sporcie", "雪地模式" to "przestaw na jazdę po śniegu",
        "沙地模式" to "ustaw jazdę po piachu", "泥地模式" to "przełącz auto na jazdę po błocie",
        "山地模式" to "przełącz na jazdę w górach", "智能模式" to "daj ten inteligentny tryb jazdy", "岩石模式" to "przełącz na jazdę po skałach",
    )
    private val riskyUk = mapOf(
        "车门解锁" to "відкрий мені машину", "开后备箱" to "підніми мені кришку багажника", "关后备箱" to "опусти мені кришку багажника",
        "前备箱打开" to "ану відкрий мені передній багажник", "前备箱关闭" to "зачини отой передній багажник",
        "关闭日行灯" to "вимкни мені ті денні вогні", "打开尾翼" to "висунь мені спойлер", "关闭尾翼" to "сховай мені спойлер",
        "尾翼自动模式" to "постав спойлер на автомат", "ECO模式" to "перемкни мені на режим еко", "普通模式" to "поверни звичайний режим їзди",
        "运动模式" to "хочу поїхати динамічно на спорті", "雪地模式" to "дай режим для снігу бо слизько",
        "沙地模式" to "перемкни на їзду по піску", "泥地模式" to "перемкни на їзду по багну",
        "山地模式" to "перемкни на їзду в горах", "智能模式" to "дай той розумний режим їзди", "岩石模式" to "перемкни на їзду по скелях",
    )

    @Test fun `every risky command in own words asks first`() {
        for ((language, risky) in listOf(PL to riskyPl, UK to riskyUk)) {
            assertEquals("$language: a risky command without a sentence here", NEVER_SUGGESTED_COMMANDS + "尾翼自动模式", risky.keys)
            for ((command, text) in risky) assertAsks(language, command, text)
        }
        assertEquals(
            ParseResult.AppAction(com.bydmate.app.data.automation.AppActions.sentry(false)),
            TestUnderstanding.asked("wyłącz już tego wartownika", PL),
        )
        assertEquals(
            ParseResult.AppAction(com.bydmate.app.data.automation.AppActions.sentry(false)),
            TestUnderstanding.asked("вимкни вже того вартового", UK),
        )
    }

    // --- a weak sign: which way is asked, unless both ways are the same ---

    @Test fun `a weak sign next to an unknown word offers both ways`() {
        val u = TestUnderstanding.of("dajże pokój z klimą", PL)
        assertEquals("$u", listOf(listOf("自动空调"), listOf("关闭空调")), (u as? Understanding.Which)?.options?.map { it.commands })
    }

    @Test fun `no choice offers the same command twice`() {
        for ((language, text) in listOf(PL to "wróć do normalnego", PL to "wróć do zwykłego trybu jazdy", UK to "повернися до звичайного")) {
            assertEquals(text, ParseResult.Command("普通模式"), TestUnderstanding.asked(text, language))
        }
    }

    @Test fun `ending the navigation closes the navigator`() {
        assertEquals(ParseResult.CloseNavigator, TestUnderstanding.ran("zakończ nawigację", PL))
        assertEquals(ParseResult.CloseNavigator, TestUnderstanding.ran("закрий навігацію", UK))
    }

    @Test fun `a bare name of a thing is asked about, that was wrong is a courtesy`() {
        for ((language, text) in listOf(PL to "masaż", UK to "масаж")) {
            assertEquals(text, listOf("主驾按摩1档"), TestUnderstanding.commands(TestUnderstanding.asked(text, language)))
        }
        assertEquals(ParseResult.Music, TestUnderstanding.asked("muzykę", PL))
        assertEquals(ParseResult.Music, TestUnderstanding.asked("radio", PL))
        assertEquals(ParseResult.Music, TestUnderstanding.ran("увімкни радіо", UK))
        val wrong = TestUnderstanding.of("ojej nie to", PL, TurnMemory(TestUnderstanding.ran("włącz klimę", PL), "włącz klimę"))
        assertEquals(ParseResult.Courtesy(CourtesyKind.WRONG), TestUnderstanding.ran(wrong))
    }

    @Test fun `all windows but the rear ones are the front ones`() {
        for ((language, text) in listOf(PL to "otwórz okna, a tylnych nie", UK to "відкрий вікна, а задні ні")) {
            assertEquals(text, setOf("主驾打开100", "副驾打开100"), TestUnderstanding.commands(TestUnderstanding.ran(text, language)).toSet())
        }
        for ((language, text) in listOf(PL to "otwórz okna, a tylnych nie trzeba", UK to "відкрий вікна, а задніх не треба")) {
            val u = TestUnderstanding.of(text, language)
            val touched = TestUnderstanding.commands(TestUnderstanding.asked(u) ?: TestUnderstanding.ran(u))
            assertTrue("$text: $u", touched.none { it.startsWith("后") })
        }
    }

    @Test fun `say it again is answered, not taken for a command`() {
        for ((language, text) in listOf(PL to "powtórz", UK to "повтори")) {
            assertEquals(text, "COURTESY:repeat", RuGoldenCorpus.render(TestUnderstanding.ran(text, language)))
        }
    }

    @Test fun `a risky part makes the whole sentence a question`() {
        assertAsks(PL, "车窗关闭+车门解锁", "okna zamknij a drzwi odblokuj")
        assertAsks(PL, "自动空调+运动模式", "włącz klimę i przełącz mi na sport")
        assertAsks(UK, "车窗关闭+车门解锁", "закрий вікна а двері розблокуй")
        assertAsks(UK, "自动空调+运动模式", "увімкни клімат і перемкни мене на спорт")
    }

    @Test fun `words mended after the recognizer never unlock, lock or open a trunk without asking`() {
        assertAsks(PL, "车门解锁", "od blokuj drzwi", "obblokuj drzwi")
        assertAsks(PL, "车门上锁", "z blokuj drzwi", "z blokuj i drzwi")
        assertAsks(PL, "开后备箱", "otworz bagarznik")
        assertAsks(UK, "车门解锁", "роз блокуй двері")
        assertAsks(UK, "车门上锁", "з блоку і двері")
    }

    // --- on and off as the recognizer writes them ---

    @Test fun `a split or misspelt Ukrainian on is on, off stays off`() {
        assertRuns(UK, "打开车内灯", "у вимкни світло", "увимкни світло", "увімкни світло")
        assertRuns(UK, "关闭车内灯", "вимкни світло")
        assertRuns(UK, "自动空调", "у вимкни кондиціонер")
        assertRuns(UK, "MEDIA:pause", "музику вимкни")
        assertRuns(UK, "MUSIC", "у вимкни музику")
    }

    // --- what is left out ---

    @Test fun `what is left alone or denied is not touched`() {
        assertRuns(PL, "天窗打开0", "zostaw okna, ale zamknij dach")
        assertRuns(UK, "天窗打开0", "вікна залиш, а люк закрий")
        assertRuns(PL, "副驾打开100", "otwórz okno pasażera a nie kierowcy", "otwórz okno pasażera a nie moje")
        assertRuns(UK, "副驾打开100", "відкрий вікно пасажира а не водія")
    }

    /** Whatever is made of the sentence, the thing the driver excluded must not move. */
    private fun assertNeverMoves(language: VoiceLanguage, text: String, vararg spared: String) {
        val done = TestUnderstanding.commands(TestUnderstanding.ran(text, language))
        assertTrue("$language: $text ran $done", done.none { c -> spared.any(c::startsWith) })
    }

    @Test fun `ale nie dach never moves the roof`() {
        assertNeverMoves(PL, "otwórz okno ale nie dach", "天窗")
        assertNeverMoves(UK, "відкрий вікно але не люк", "天窗")
    }

    @Test fun `ale okna zostaw never moves the windows`() {
        assertNeverMoves(PL, "zamknij dach ale okna zostaw", "车窗", "主驾")
        assertNeverMoves(UK, "закрий люк але вікна залиш", "车窗", "主驾")
    }

    @Test fun `a correction in the middle of a sentence wins`() {
        // "nie czekaj" may be meant as such: asked about, never the first window.
        val u = TestUnderstanding.of("zamknij okno kierowcy nie czekaj pasażera", PL)
        assertEquals(ParseResult.Command("副驾打开0"), TestUnderstanding.asked(u) ?: TestUnderstanding.ran(u))
        assertRuns(PL, "设置温度22", "ustaw dwadzieścia nie dwadzieścia dwa stopnie")
        assertRuns(UK, "设置温度22", "постав двадцять ні двадцять два градуси")
        assertRuns(UK, "副驾打开0", "закрий вікно водія ой ні пасажира")
    }

    // --- the highest level ---

    @Test fun `na maksa is the top level of each thing`() {
        assertRuns(PL, "主驾座椅加热3档", "fotel kierowcy grzej na maksa")
        assertRuns(PL, "后左座椅加热2档+后右座椅加热2档", "grzej tylne fotele na maksa")
        assertRuns(PL, "方向盘加热5档", "grzej kierownicę na maksa")
        assertRuns(PL, "风量7", "nawiew na maksa")
        assertRuns(UK, "主驾座椅加热3档", "грій сидіння водія на максимум")
        assertRuns(UK, "后左座椅加热2档+后右座椅加热2档", "грій задні сидіння на максимум")
        assertRuns(UK, "方向盘加热5档", "грій кермо на максимум")
        assertRuns(UK, "风量7", "обдув на максимум")
    }

    // --- the previous turn ---

    private fun after(result: ParseResult, heard: String) = TurnMemory(result, heard)

    @Test fun `a short follow-up leans on what was just done`() {
        val window = after(ParseResult.Command("主驾打开100"), "otwórz okno")
        assertEquals("副驾打开100", ran("a teraz pasażera", PL, window))
        assertEquals("TEMP:+1", ran("jeszcze trochę", PL, after(ParseResult.RelativeTemp(1), "cieplej")))
        assertEquals("TEMP:+1", ran("ще трохи", UK, after(ParseResult.RelativeTemp(1), "тепліше")))
        assertEquals("副驾打开100", ran("а тепер пасажира", UK, after(ParseResult.Command("主驾打开100"), "відкрий вікно")))
    }

    @Test fun `without a previous turn a follow-up does nothing`() {
        for (text in listOf("a teraz pasażera", "jeszcze trochę", "jeszcze raz")) {
            assertTrue(text, TestUnderstanding.doesNothing(TestUnderstanding.of(text, PL)))
        }
        for (text in listOf("а тепер пасажира", "ще трохи", "ще раз")) {
            assertTrue(text, TestUnderstanding.doesNothing(TestUnderstanding.of(text, UK)))
        }
    }

    // --- names, numbers, limits ---

    @Test fun `a known place, rule and app are found by an inflected name`() {
        val names = KnownNames(places = listOf("Działka"), rules = listOf("Wieczór"), apps = listOf("Netflix"))
        assertEquals("PLACE:Działka", ran("jedź na działkę", PL, names = names))
        assertEquals("RULE:Wieczór", ran("uruchom automatyzację wieczór", PL, names = names))
        val ukNames = KnownNames(places = listOf("Дача"), rules = listOf("Вечір"))
        assertEquals("PLACE:Дача", ran("їдь на дачу", UK, names = ukNames))
        assertEquals("RULE:Вечір", ran("запусти автоматизацію вечір", UK, names = ukNames))
    }

    @Test fun `failing names do not throw`() {
        val broken = LocalUnderstanding { error("database is closed") }
        assertEquals(Understanding.None, broken.understand("jedź na działkę", PL))
    }

    @Test fun `a wish without its number asks how much`() {
        assertEquals(Understanding.HowMuch(NumberSlot.TEMP), TestUnderstanding.of("ustaw temperaturę", PL))
        assertEquals(Understanding.HowMuch(NumberSlot.FAN), TestUnderstanding.of("ustaw siłę nawiewu", PL))
        assertEquals(Understanding.HowMuch(NumberSlot.TEMP), TestUnderstanding.of("встанови температуру", UK))
        assertEquals(Understanding.HowMuch(NumberSlot.FAN), TestUnderstanding.of("встанови вентилятор", UK))
    }

    @Test fun `only temperatures from 16 to 33 are set`() {
        assertRuns(PL, "设置温度16", "zrób mi szesnaście stopni")
        assertRuns(PL, "设置温度33", "zrób mi trzydzieści trzy stopnie")
        for (text in listOf("zrób mi piętnaście stopni", "zrób mi trzydzieści cztery stopnie", "ustaw zero stopni")) {
            assertTrue(text, TestUnderstanding.commands(TestUnderstanding.ran(text, PL)).isEmpty())
        }
    }

    @Test fun `empty, overlong and foreign text is nothing`() {
        for (language in listOf(PL, UK)) for (text in listOf("", "   ", "?!", List(41) { "okno" }.joinToString(" "))) {
            assertEquals(Understanding.None, TestUnderstanding.of(text, language))
        }
        for (language in VoiceLanguage.entries - setOf(PL, UK)) {
            assertEquals("$language", Understanding.None, TestUnderstanding.of("otwórz okno", language))
        }
    }

    @Test fun `the same sentence always gives the same result`() {
        for ((language, text) in listOf(PL to "zamknij okna i włącz klimę", UK to "закрий вікна та увімкни кондиціонер")) {
            assertEquals(1, List(5) { TestUnderstanding.of(text, language) }.toSet().size)
        }
    }
}
