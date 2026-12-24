package com.bydmate.app.voice

import com.bydmate.app.data.automation.AppActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/** What the assistant says about what it does; the table format itself is in `speech/SpeechTableTest`. */
class CommandSpeechTest {

    private fun cmd(vararg commands: String) = ParseResult.Command(commands.toList())

    private fun assertDoing(pl: String, uk: String, result: ParseResult) {
        assertEquals(pl, CommandSpeech.doing(result, PL))
        assertEquals(uk, CommandSpeech.doing(result, UK))
    }

    private fun assertQuestion(pl: String, uk: String, result: ParseResult) {
        assertEquals(pl, CommandSpeech.question(result, PL))
        assertEquals(uk, CommandSpeech.question(result, UK))
    }

    // --- nothing the assistant can do is left without words ---

    private fun silent(results: Collection<ParseResult>, language: VoiceLanguage) = results.filter { r ->
        listOf(CommandSpeech.doing(r, language), CommandSpeech.question(r, language)).any { it.isNullOrBlank() || '{' in it || '|' in it }
    }

    @Test fun `every command of the catalog is worded in both languages, its button too`() {
        val commands = VoiceCatalog.ALL.flatMap { spec ->
            spec.value?.let { (it.min..it.max).map { n -> spec.command(n) } } ?: listOf(spec.command(null))
        }
        assertTrue(commands.size > 100)
        for (language in listOf(PL, UK)) {
            assertEquals("$language", emptyList<ParseResult>(), silent(commands.map { ParseResult.Command(it) }, language))
            assertEquals("$language", emptyList<String>(), commands.filter { CommandSpeech.option(listOf(it), language).isNullOrBlank() })
        }
    }

    @Test fun `everything the dictionaries can do is worded in both languages`() {
        for ((pack, language) in listOf(VoiceLangPack.PL to PL, VoiceLangPack.UK to UK)) {
            val results = TestDictionaries.of(pack).phrases().map { it.second }.toSet()
            val done = results.filterNot { it is ParseResult.Ask || it is ParseResult.Choice || it is ParseResult.Unsupported }
            assertEquals("$language", emptyList<ParseResult>(), silent(done, language))
            for (choice in results.filterIsInstance<ParseResult.Choice>()) for (o in choice.options) {
                assertNotNull("$language ${o.commands}", CommandSpeech.option(o.commands, language))
            }
        }
    }

    @Test fun `every app action and every step is worded in both languages`() {
        val actions = listOf(
            "sentry_on", "sentry_off", "screen_on", "screen_off", "split_toggle", "split_close", "hotspot_on", "hotspot_off",
            "cluster_on", "cluster_off", "go_home", "go_back",
        ).map { ParseResult.AppAction(requireNotNull(AppActions.voice(it))) }
        val steps = StepTarget.entries.flatMap { t -> listOf(1, -1, 2, -2).map { ParseResult.Step(t, it) } }
        for (language in listOf(PL, UK)) assertEquals("$language", emptyList<ParseResult>(), silent(actions + steps, language))
    }

    @Test fun `both languages word the same results`() {
        val all = (TestDictionaries.pl.phrases() + TestDictionaries.uk.phrases()).map { it.second }.toSet()
        val differ = all.filter { (CommandSpeech.doing(it, PL) == null) != (CommandSpeech.doing(it, UK) == null) }
        assertEquals(emptyList<ParseResult>(), differ)
    }

    // --- one thing ---

    @Test fun `a window is announced and asked about`() {
        assertDoing("Otwieram okno pasażera", "Відчиняю вікно пасажира", cmd("副驾打开100"))
        assertQuestion("Zamknąć okno kierowcy?", "Зачинити вікно водія?", cmd("主驾打开0"))
        assertDoing("Ustawiam okno kierowcy na 30 procent", "Встановлюю вікно водія на 30 відсотків", cmd("主驾打开30"))
    }

    @Test fun `degrees, percents and levels are inflected`() {
        assertDoing("Ustawiam 21 stopni", "Встановлюю 21 градус", cmd("设置温度21"))
        assertDoing("Ustawiam 22 stopnie", "Встановлюю 22 градуси", cmd("设置温度22"))
        assertDoing("Ustawiam 25 stopni", "Встановлюю 25 градусів", cmd("设置温度25"))
        assertEquals("Встановлюю гучність на 1 відсоток", CommandSpeech.doing(ParseResult.Volume("1%"), UK))
        assertEquals("Встановлюю гучність на 22 відсотки", CommandSpeech.doing(ParseResult.Volume("22%"), UK))
        assertEquals("Встановлюю гучність на 25 відсотків", CommandSpeech.doing(ParseResult.Volume("25%"), UK))
        assertEquals("Прохолодніше на 1 градус", CommandSpeech.doing(ParseResult.RelativeTemp(-1), UK))
        assertEquals("Тепліше на 5 градусів", CommandSpeech.doing(ParseResult.RelativeTemp(5), UK))
        assertEquals("Грію сильніше сидіння водія на 2 рівні", CommandSpeech.doing(ParseResult.Step(StepTarget.SEAT_HEAT_DRIVER, 2), UK))
        assertEquals("Грію сильніше сидіння водія на 5 рівнів", CommandSpeech.doing(ParseResult.Step(StepTarget.SEAT_HEAT_DRIVER, 5), UK))
    }

    @Test fun `a name is said with a capital`() {
        assertTrue(CommandSpeech.doing(ParseResult.PlayMusic("abba", null), PL).orEmpty().endsWith("Abba"))
        assertEquals("Вмикаю музику: Океан ельзи", CommandSpeech.doing(ParseResult.PlayMusic("океан ельзи", null), UK))
        assertEquals("Увімкнути музику: Abba?", CommandSpeech.question(ParseResult.PlayMusic("abba", "spotify"), UK))
    }

    // --- several things ---

    @Test fun `known sets are said as one thing in any order`() {
        assertDoing("Zamykam okna i szyberdach", "Зачиняю вікна та люк", cmd("天窗打开0", "车窗关闭"))
        assertDoing("Grzeję oba fotele, poziom 2", "Підігріваю обидва сидіння, рівень 2", cmd("主驾座椅加热2档", "副驾座椅加热2档"))
        assertDoing("Zamykam wszystkie okna", "Зачиняю всі вікна", cmd("主驾打开0", "副驾打开0", "后左打开0", "后右打开0"))
    }

    @Test fun `the same verb is said once, a different one starts lower case`() {
        assertDoing("Otwieram okno kierowcy i szyberdach", "Відчиняю вікно водія та люк", cmd("主驾打开100", "天窗打开100"))
        assertDoing("Zamykam wszystkie okna i włączam klimatyzację", "Зачиняю всі вікна та вмикаю клімат-контроль", cmd("车窗关闭", "自动空调"))
    }

    @Test fun `past three things only the rest is counted`() {
        val five = cmd("主驾打开0", "自动空调", "方向盘加热", "吹脚", "车门上锁")
        assertTrue(CommandSpeech.doing(five, PL).orEmpty(), CommandSpeech.doing(five, PL).orEmpty().endsWith(" i jeszcze 2"))
        assertTrue(CommandSpeech.doing(five, UK).orEmpty(), CommandSpeech.doing(five, UK).orEmpty().endsWith(" та ще 2"))
        val three = cmd("主驾打开0", "自动空调", "方向盘加热")
        assertEquals("Zamykam okno kierowcy, włączam klimatyzację i grzeję kierownicę", CommandSpeech.doing(three, PL))
    }

    @Test fun `a sequence tells every action and leaves the question to its answer`() {
        val r = ParseResult.Sequence(listOf(cmd("天窗打开0"), ParseResult.Ask(VehicleQuestion.SOC), ParseResult.RelativeTemp(1)))
        assertDoing(
            "Zamykam szyberdach i " + CommandSpeech.doing(ParseResult.RelativeTemp(1), PL)!!.replaceFirstChar { it.lowercase() },
            "Зачиняю люк та тепліше на 1 градус",
            r,
        )
    }

    // --- nothing to say ---

    @Test fun `an unknown part silences the whole sentence rather than leaving it out`() {
        for (language in listOf(PL, UK)) {
            assertNull(CommandSpeech.doing(cmd("车窗关闭", "胡说"), language))
            assertNull(CommandSpeech.doing(ParseResult.Sequence(listOf(cmd("车窗关闭"), ParseResult.Cancel)), language))
            assertNull(CommandSpeech.option(listOf("胡说"), language))
            assertNull(CommandSpeech.option(emptyList(), language))
        }
    }

    @Test fun `questions, choices, endings and other languages have no wording`() {
        val silent = listOf(
            ParseResult.Ask(VehicleQuestion.SOC), ParseResult.Choice(emptyList()), ParseResult.Cancel, ParseResult.End,
            ParseResult.Unrecognized, ParseResult.Sequence(listOf(ParseResult.Ask(VehicleQuestion.SOC))),
        )
        for (r in silent) for (language in listOf(PL, UK)) assertNull("$r", CommandSpeech.doing(r, language))
        for (language in VoiceLanguage.entries - setOf(PL, UK)) {
            assertNull("$language", CommandSpeech.doing(cmd("车窗关闭"), language))
            assertNull("$language", CommandSpeech.question(cmd("车窗关闭"), language))
            assertNull("$language", CommandSpeech.option(listOf("车窗关闭"), language))
        }
    }
}
