package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun cmd(vararg commands: String) = ParseResult.Command(commands.toList())

private val TEMP_UP = ParseResult.RelativeTemp(1)
private val TEMP_DOWN = ParseResult.RelativeTemp(-1)

/** phrase -> exact result, Polish. */
private val PL_VEHICLE: List<Pair<String, ParseResult>> = listOf(
    "włącz światła awaryjne" to cmd("双闪打开"),
    "wyłącz światła awaryjne" to cmd("双闪关闭"),
    "włącz awarie" to cmd("双闪打开"),
    "włącz logo" to cmd("后车标灯打开"),
    "wyłącz podświetlane logo" to cmd("后车标灯关闭"),
    "włącz lodówkę" to cmd("冰箱制冷"),
    "włącz podgrzewanie lodówki" to cmd("冰箱制热"),
    "wyłącz lodówkę" to cmd("冰箱关闭"),
    "wyłącz podgrzewanie lodówki" to cmd("冰箱关闭"),
    "włącz podgrzewanie baterii" to cmd("打开电池预热"),
    "włącz wstępne podgrzewanie akumulatora" to cmd("打开电池预热"),
    "wyłącz podgrzewanie baterii" to cmd("关闭电池预热"),
    "włącz podgrzewanie kierownicy" to cmd("方向盘加热"),
    "włącz podgrzewanie kierownicy na 5" to cmd("方向盘加热5档"),
    "ustaw ogrzewanie kierownicy na 3" to cmd("方向盘加热3档"),
    "włącz ogrzewanie kierownicy na maksimum" to cmd("方向盘加热5档"),
    "ustaw ogrzewanie kierownicy na pierwszy poziom" to cmd("方向盘加热1档"),
    "włącz podgrzewanie tylnego lewego fotela" to cmd("后左座椅加热1档"),
    "włącz podgrzewanie tylnego prawego fotela na 2" to cmd("后右座椅加热2档"),
    "włącz ogrzewanie tylnych foteli na 2" to cmd("后左座椅加热2档", "后右座椅加热2档"),
    "wyłącz ogrzewanie tylnych foteli" to cmd("后左座椅加热关闭", "后右座椅加热关闭"),
    "włącz ogrzewanie fotela kierowcy na 4" to cmd("主驾座椅加热4档"),
    "włącz ogrzewanie fotela pasażera na 5" to cmd("副驾座椅加热5档"),
    "włącz ogrzewanie fotela pasażera na piąty poziom" to cmd("副驾座椅加热5档"),
    "czwarty poziom podgrzewania fotela kierowcy" to cmd("主驾座椅加热4档"),
    "włącz wentylację fotela kierowcy na 5" to cmd("主驾座椅通风5档"),
    "włącz ogrzewanie foteli na 4" to cmd("主驾座椅加热4档", "副驾座椅加热4档"),
    "zatrzymaj szyberdach" to cmd("天窗停止"),
    "otwórz szyberdach w trybie komfortowym" to cmd("天窗舒适打开"),
    "ustaw szyberdach na komfort" to cmd("天窗舒适打开"),
    "zatrzymaj roletę" to cmd("遮阳帘停止"),
    "otwórz roletę na pół" to cmd("遮阳帘打开50"),
    "otwórz roletę" to cmd("遮阳帘打开"),
    "włącz tryb ręczny klimatyzacji" to cmd("空调手动"),
    "klimatyzacja ręczna" to cmd("空调手动"),
    "wyłącz tryb automatyczny klimatyzacji" to cmd("空调手动"),
    "włącz tryb automatyczny klimatyzacji" to cmd("自动空调", "空调自动"),
)

private val UK_VEHICLE: List<Pair<String, ParseResult>> = listOf(
    "увімкни аварійку" to cmd("双闪打开"),
    "вимкни аварійні вогні" to cmd("双闪关闭"),
    "увімкни логотип" to cmd("后车标灯打开"),
    "вимкни задній логотип" to cmd("后车标灯关闭"),
    "увімкни холодильник" to cmd("冰箱制冷"),
    "увімкни підігрів холодильника" to cmd("冰箱制热"),
    "вимкни холодильник" to cmd("冰箱关闭"),
    "увімкни підігрів батареї" to cmd("打开电池预热"),
    "вимкни підігрів акумулятора" to cmd("关闭电池预热"),
    "постав підігрів керма на 5" to cmd("方向盘加热5档"),
    "увімкни підігрів заднього лівого сидіння" to cmd("后左座椅加热1档"),
    "увімкни підігрів задніх сидінь на 2" to cmd("后左座椅加热2档", "后右座椅加热2档"),
    "увімкни підігрів сидіння водія на 4" to cmd("主驾座椅加热4档"),
    "увімкни вентиляцію сидіння пасажира на 5" to cmd("副驾座椅通风5档"),
    "зупини люк" to cmd("天窗停止"),
    "відкрий люк у комфортному режимі" to cmd("天窗舒适打开"),
    "зупини шторку" to cmd("遮阳帘停止"),
    "відкрий шторку наполовину" to cmd("遮阳帘打开50"),
    "увімкни ручний режим кондиціонера" to cmd("空调手动"),
    "клімат ручний" to cmd("空调手动"),
    "вимкни авто режим кондиціонера" to cmd("空调手动"),
)

private val PL_FEELINGS: List<Pair<String, ParseResult>> = listOf(
    "zimno mi" to TEMP_UP, "mi zimno" to TEMP_UP, "jest mi zimno" to TEMP_UP, "zmarzłem" to TEMP_UP,
    "dość zimno" to TEMP_UP, "w środku zimno" to TEMP_UP, "ogrzej auto" to TEMP_UP,
    "gorąco mi" to TEMP_DOWN, "jest mi gorąco" to TEMP_DOWN, "za ciepło" to TEMP_DOWN, "schłodź kabinę" to TEMP_DOWN,
    "zaparowało" to cmd("吹前挡"), "szyby parują" to cmd("吹前挡"), "zaparowały szyby" to cmd("吹前挡"),
    "odparuj szybę" to cmd("吹前挡"),
)

private val UK_FEELINGS: List<Pair<String, ParseResult>> = listOf(
    "мені холодно" to TEMP_UP, "змерз" to TEMP_UP, "тут холодно" to TEMP_UP, "обігрій салон" to TEMP_UP,
    "мені спекотно" to TEMP_DOWN, "жарко" to TEMP_DOWN, "занадто тепло" to TEMP_DOWN, "охолоди салон" to TEMP_DOWN,
    "запотіло" to cmd("吹前挡"), "скло запотіло" to cmd("吹前挡"), "розморозь лобове скло" to cmd("吹前挡"),
)

private val OPENING_FRAGMENTS = listOf(
    "打开100", "全开", "半开", "通风", "解锁", "开后备箱", "前备箱打开", "舒适", "打开50", "遮阳帘打开", "双闪", "打开尾翼",
)

private val NEW_NON_FUZZY = listOf(
    "双闪打开", "双闪关闭", "后车标灯打开", "后车标灯关闭", "冰箱制冷", "冰箱制热", "冰箱关闭", "打开电池预热", "关闭电池预热",
    "天窗停止", "遮阳帘停止", "天窗舒适打开", "遮阳帘打开50", "空调手动",
) + (1..5).map { "方向盘加热${it}档" } + (4..5).flatMap { listOf("主驾座椅加热${it}档", "副驾座椅加热${it}档") } +
    (4..5).flatMap { listOf("主驾座椅通风${it}档", "副驾座椅通风${it}档") } +
    listOf("后左座椅加热1档", "后左座椅加热2档", "后右座椅加热1档", "后右座椅加热2档")

private val FEELING_WORDS = mapOf(
    VoiceLangPack.PL to listOf("zimno", "gorąco", "duszno", "upalnie", "ciepło", "zmarzł", "marzn", "zaparow", "parują", "pocą"),
    VoiceLangPack.UK to listOf("холодно", "жарко", "спекотно", "душно", "тепло", "запотіл", "потіють", "змерз", "замерз", "мерзн"),
)

class LocalVoiceNewCommandsTest {

    private fun nlu(text: String, pack: VoiceLangPack, fuzzy: Boolean = false): ParseResult =
        NluParser.parse(text, TestDictionaries.of(pack), pack, fuzzy)

    private fun assertAll(pack: VoiceLangPack, table: List<Pair<String, ParseResult>>) {
        for ((phrase, expected) in table) assertEquals("${pack.name}: $phrase", expected, nlu(phrase, pack))
    }

    @Test fun `Polish vehicle commands give the exact dispatch commands`() = assertAll(VoiceLangPack.PL, PL_VEHICLE)

    @Test fun `Ukrainian vehicle commands give the exact dispatch commands`() = assertAll(VoiceLangPack.UK, UK_VEHICLE)

    @Test fun `Polish feelings give a temperature step or the windshield blow, nothing else`() =
        assertAll(VoiceLangPack.PL, PL_FEELINGS)

    @Test fun `Ukrainian feelings give a temperature step or the windshield blow, nothing else`() =
        assertAll(VoiceLangPack.UK, UK_FEELINGS)

    @Test fun `steering wheel levels 1 to 5 and no other`() {
        for (n in 1..5) {
            assertEquals(cmd("方向盘加热${n}档"), nlu("ustaw ogrzewanie kierownicy na $n", VoiceLangPack.PL))
            assertEquals(cmd("方向盘加热${n}档"), nlu("постав підігрів керма на $n", VoiceLangPack.UK))
        }
        for (n in listOf(0, 6, 7, 10)) {
            assertEquals("$n", ParseResult.Unrecognized, nlu("ustaw ogrzewanie kierownicy na $n", VoiceLangPack.PL))
            assertEquals("$n", ParseResult.Unrecognized, nlu("постав підігрів керма на $n", VoiceLangPack.UK))
        }
    }

    @Test fun `front seat levels reach 5 and the rear seat only 2`() {
        for (n in 4..5) {
            assertEquals(cmd("主驾座椅加热${n}档"), nlu("włącz ogrzewanie fotela kierowcy na $n", VoiceLangPack.PL))
            assertEquals(cmd("副驾座椅通风${n}档"), nlu("увімкни вентиляцію сидіння пасажира на $n", VoiceLangPack.UK))
        }
        for (text in listOf("włącz ogrzewanie fotela kierowcy na 6", "włącz ogrzewanie tylnego lewego fotela na 3")) {
            assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.PL))
        }
        for (text in listOf("увімкни підігрів сидіння водія на 6", "увімкни підігрів заднього лівого сидіння на 3")) {
            assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.UK))
        }
    }

    @Test fun `turning on and off, and opposite directions, are different commands`() {
        for ((on, off) in listOf(
            "włącz światła awaryjne" to "wyłącz światła awaryjne", "włącz lodówkę" to "wyłącz lodówkę",
            "włącz podgrzewanie baterii" to "wyłącz podgrzewanie baterii", "włącz logo" to "wyłącz podświetlane logo",
            "otwórz roletę na pół" to "zatrzymaj roletę",
        )) assertTrue("$on / $off", nlu(on, VoiceLangPack.PL) != nlu(off, VoiceLangPack.PL))
    }

    @Test fun `new commands join with others in a compound`() {
        assertEquals(cmd("双闪打开", "冰箱制冷"), nlu("włącz światła awaryjne i włącz lodówkę", VoiceLangPack.PL))
        assertEquals(cmd("双闪打开", "冰箱制冷"), nlu("увімкни аварійку і увімкни холодильник", VoiceLangPack.UK))
    }

    // --- nothing that opens or unlocks hides behind a feeling ---

    @Test fun `feeling phrases in the dictionaries never open or unlock anything`() {
        for ((pack, words) in FEELING_WORDS) {
            val bad = TestDictionaries.of(pack).phrases().filter { (phrase, _) -> words.any { it in phrase } }
                .filter { (_, result) -> !isBenign(result) }.map { it.first }.take(10).toList()
            assertEquals("${pack.name} $bad", emptyList<String>(), bad)
        }
    }

    private fun isBenign(result: ParseResult): Boolean = when (result) {
        is ParseResult.RelativeTemp, is ParseResult.Ask -> true
        is ParseResult.Command -> result.commands.none { c -> OPENING_FRAGMENTS.any { it in c } }
        is ParseResult.Choice -> result.options.all { isBenign(ParseResult.Command(it.commands)) }
        else -> false
    }

    // --- opening, light and other non-safe commands never come from a near miss ---

    @Test fun `none of the new commands is allowed for a fuzzy match`() {
        assertEquals(emptyList<String>(), NEW_NON_FUZZY.filter { it in FUZZY_SAFE_COMMANDS })
    }

    @Test fun `a typo in a new command is not that command, and never a non safe one`() {
        val plTable = PL_VEHICLE.filter { (_, r) -> (r as ParseResult.Command).commands.any { it in NEW_NON_FUZZY } }
        val ukTable = UK_VEHICLE.filter { (_, r) -> (r as ParseResult.Command).commands.any { it in NEW_NON_FUZZY } }
        for ((pack, table) in listOf(VoiceLangPack.PL to plTable, VoiceLangPack.UK to ukTable)) {
            for ((phrase, exact) in table) {
                val tokens = phrase.split(' ').toMutableList()
                tokens[1] = tokens[1] + tokens[1].last()
                val result = nlu(tokens.joinToString(" "), pack, fuzzy = true)
                assertFalse("${pack.name}: $phrase", result == exact)
                if (result is ParseResult.Command) {
                    assertTrue("${pack.name}: $phrase -> $result", result.commands.all { it in FUZZY_SAFE_COMMANDS })
                }
            }
        }
    }

    @Test fun `without fuzzy a typo is just unrecognized`() {
        assertEquals(ParseResult.Unrecognized, nlu("włącz światłaa awaryjne", VoiceLangPack.PL))
        assertEquals(ParseResult.Unrecognized, nlu("відкрий люк у комфортному режимм", VoiceLangPack.UK))
    }

    // --- solo phrases are not parts of "A and B" ---

    @Test fun `solo phrases and non command parts never join a compound`() {
        for (text in listOf(
            "włącz klimatyzację i dalej", "dalej i pauza", "pauza i włącz klimatyzację", "zaparowało i włącz klimatyzację",
            "włącz klimatyzację i zimno mi", "włącz klimatyzację oraz pauza", "włącz klimatyzację a także dalej",
        )) assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.PL))
        for (text in listOf(
            "увімкни кондиціонер і далі", "пауза та далі", "пауза а також увімкни кондиціонер", "запотіло і увімкни кондиціонер",
        )) assertEquals(text, ParseResult.Unrecognized, nlu(text, VoiceLangPack.UK))
    }
}
