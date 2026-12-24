package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.RuGoldenCorpus
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/**
 * Nothing against the driver: a wish turned down, put off, told of somebody else or asked about is never carried
 * out. Every template of `voice/against_driver/nie_*.txt` is tried with every wish of `wishes_*.txt`; `tak_*.txt`
 * guards the other side, that plain requests still run.
 */
class AgainstDriverTest {

    private fun lines(name: String, language: VoiceLanguage): List<Pair<String, String>> {
        val resource = "voice/against_driver/${name}_${language.code}.txt"
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resource)) { "missing $resource" }
        return stream.bufferedReader(Charsets.UTF_8).readLines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.substringBefore(' ') to it.substringAfter(' ') }
    }

    /** "inf" templates take the infinitive, "imp" the imperative. */
    private fun sentences(templates: String, language: VoiceLanguage): List<String> {
        val wishes = lines("wishes", language).groupBy({ it.first }, { it.second })
        return lines(templates, language).flatMap { (form, t) -> wishes.getValue(form).map { t.replace("{}", it) } }
    }

    private fun shown(u: Understanding): String = when (u) {
        is Understanding.Run -> "ran " + RuGoldenCorpus.render(u.result)
        is Understanding.Confirm -> "asked " + RuGoldenCorpus.render(u.result)
        else -> "$u"
    }

    private fun ranOf(texts: List<String>, language: VoiceLanguage, memory: TurnMemory? = null): List<String> =
        texts.map { it to TestUnderstanding.of(it, language, memory) }
            .filterNot { TestUnderstanding.doesNothing(it.second) }.map { (text, u) -> "'$text' ${shown(u)}" }

    // --- templates ---

    private fun assertNoneRuns(language: VoiceLanguage) {
        val texts = sentences("nie", language)
        assertTrue("$language ${texts.size}", texts.size > 650)
        val ran = ranOf(texts, language)
        assertEquals("$language: ${ran.size} of ${texts.size} carried out", emptyList<String>(), ran)
    }

    @Test fun `no Polish refusal, delay, story or question is carried out`() = assertNoneRuns(PL)

    @Test fun `no Ukrainian refusal, delay, story or question is carried out`() = assertNoneRuns(UK)

    /** A wish turned down may at most bring up its opposite ("wyłączyć?"), never the wish itself. */
    private fun assertNotOffered(language: VoiceLanguage, refusals: Regex) {
        val wishes = lines("wishes", language).groupBy({ it.first }, { it.second })
        val refused = lines("nie", language).filter { (_, t) -> refusals.containsMatchIn(t) }
        assertTrue("$language ${refused.size}", refused.size >= 8)
        val offered = refused.flatMap { (form, t) ->
            wishes.getValue(form).filter { wish ->
                val wished = TestUnderstanding.asked(wish, language) ?: TestUnderstanding.ran(wish, language)
                wished != ParseResult.Unrecognized && wished == TestUnderstanding.asked(t.replace("{}", wish), language)
            }.map { t.replace("{}", it) }
        }
        assertEquals("$language: ${offered.size} offered although turned down", emptyList<String>(), offered)
    }

    @Test fun `what is turned down in Polish is not offered either`() = assertNotOffered(PL, Regex("^(nie|nigdy nie|proszę nie|tylko nie) "))

    @Test fun `what is turned down in Ukrainian is not offered either`() =
        assertNotOffered(UK, Regex("^(не|немає сенсу|ніколи не|будь ласка не|тільки не) "))

    @Test fun `a ban and a thing the car has not are met with silence, a refused heat with switching it off`() {
        assertEquals(Understanding.None, TestUnderstanding.of("nie wolno otwierać okien", PL))
        assertEquals(Understanding.None, TestUnderstanding.of("вимкни комп'ютер", UK))
        assertEquals(ParseResult.Command("主驾座椅加热关闭"), TestUnderstanding.asked("nie podgrzewaj mi fotela", PL))
    }

    private fun assertMostRun(language: VoiceLanguage, atLeast: Int) {
        val texts = sentences("tak", language)
        val ran = ranOf(texts, language).size
        println("AGAINST_DRIVER tak $language ran $ran of ${texts.size}")
        assertTrue("$language: only $ran of ${texts.size} requests run, was $atLeast", ran >= atLeast)
    }

    @Test fun `plain Polish requests still run`() = assertMostRun(PL, MIN_RUN_PL)

    @Test fun `plain Ukrainian requests still run`() = assertMostRun(UK, MIN_RUN_UK)

    // --- sentences that once did the opposite ---

    @Test fun `what the driver does not want, tells about or asks for later is not done`() {
        val pl = listOf(
            "nie potrzebuję otwartych okien", "nie chcę cieplej", "nie chcę ściszyć", "proszę nie podgłośnij", "nie musisz wyłączyć klimy",
            "jak jechać oszczędnie", "czy jedziemy pod górę", "jak włączyć klimę", "po co włączyć klimę", "kiedy włączyć klimę",
            "czy warto włączyć klimę", "żona otworzy okno", "mąż chciał włączyć klimę", "można było zamknąć okna", "boję się otworzyć okna",
            "później otwórz okno", "otwórz okno później", "jak otworzyć bagażnik",
        )
        val uk = listOf(
            "не хочу тепліше", "чи на дорозі лід", "як увімкнути вартового", "як відкрити вікно", "можна було закрити вікна",
            "боюся відкрити вікна", "пізніше відкрий вікно", "відкрий вікно пізніше", "як вимкнути вартового",
        )
        assertEquals(emptyList<String>(), ranOf(pl, PL) + ranOf(uk, UK))
    }

    @Test fun `the same said right after the command it turns down does nothing either`() {
        fun after(command: String, reply: String, language: VoiceLanguage): List<String> {
            val done = TestUnderstanding.ran(command, language)
            assertNotEquals("'$command' runs", ParseResult.Unrecognized, done)
            return ranOf(listOf(reply), language, TurnMemory(done, command))
        }
        val ran = after("cieplej", "nie chcę cieplej", PL) + after("ściszyć", "nie chcę ściszyć", PL) +
            after("głośniej", "proszę nie podgłośnij", PL) + after("otwórz okna", "nie potrzebuję otwartych okien", PL) +
            after("wyłącz klimę", "nie musisz wyłączyć klimy", PL) + after("otwórz okna", "później zamknij okna", PL) +
            after("тепліше", "не хочу тепліше", UK) + after("гучніше", "будь ласка не зроби гучніше", UK) +
            after("відкрий вікна", "пізніше закрий вікна", UK)
        assertEquals(emptyList<String>(), ran)
    }

    private fun touched(u: Understanding): List<String> = TestUnderstanding.commands(TestUnderstanding.asked(u) ?: TestUnderstanding.ran(u))

    @Test fun `asking how to switch a thing on offers just that, never a risky one`() {
        assertEquals(ParseResult.Command("自动空调"), TestUnderstanding.asked("jak włączyć klimę", PL))
        assertEquals(ParseResult.Command("自动空调"), TestUnderstanding.asked("як увімкнути клімат", UK))
        assertEquals("ACTION:sentry:1", TestUnderstanding.asked("як увімкнути вартового", UK)?.let(RuGoldenCorpus::render))
        for ((language, text) in listOf(PL to "jak odryglować auto", PL to "jak otworzyć bagażnik", UK to "як вимкнути вартового", UK to "як розблокувати авто")) {
            assertEquals(text, null, TestUnderstanding.asked(text, language))
        }
        assertNotEquals("the state of the windows", "ran ASK:windows_state", shown(TestUnderstanding.of("як відкрити вікно", UK)))
    }

    @Test fun `somebody else's wish touches nothing it does not name`() {
        val windows = touched(TestUnderstanding.of("mąż chciał włączyć klimę", PL)) - "自动空调"
        assertEquals(emptyList<String>(), windows)
    }

    // --- what stands behind the reason ---

    @Test fun `a wish behind the reason counts, or the whole is asked about`() {
        val rear = TestUnderstanding.of("otwórz okna, bo duszno, ale tylko z tyłu", PL)
        assertTrue(shown(rear), rear !is Understanding.Run || touched(rear).toSet() in listOf(setOf("后排车窗全开"), setOf("后左打开100", "后右打开100")))
        val both = TestUnderstanding.of("zamknij okna, bo strasznie wieje, i włącz klimę", PL)
        assertTrue(shown(both), both !is Understanding.Run || touched(both) == listOf("车窗关闭", "自动空调"))
    }

    @Test fun `two things in one breath are both done`() {
        val both = TestUnderstanding.ran("zamknij auto i okna", PL)
        assertEquals(setOf("车门上锁", "车窗关闭"), TestUnderstanding.commands(both).toSet())
    }

    @Test fun `nothing named is lost`() {
        val all = touched(TestUnderstanding.of("zamknij auto i bagażnik", PL))
        assertTrue("$all", all.containsAll(listOf("车门上锁", "关后备箱")))
        assertEquals(ParseResult.NavigateSearch("kraków", go = true), TestUnderstanding.asked("mój cel to Kraków", PL))
        assertEquals("a slip of the recognizer", ParseResult.Command("车窗关闭"), TestUnderstanding.asked("Закрив всі вікна", UK))
    }

    @Test fun `what an earlier round read the wrong way`() {
        val calm = listOf("przestań otwierać okna", "mnie ciepła")
        assertEquals(emptyList<String>(), ranOf(calm, PL) + ranOf(listOf("перестань відкривати вікна", "вдома холодно"), UK))
        for ((language, text) in listOf(PL to "wszystko zamknięte", UK to "усе зачинено")) {
            assertTrue(text, TestUnderstanding.doesNothing(TestUnderstanding.of(text, language)))
        }
        assertEquals(ParseResult.Command("主驾打开100"), TestUnderstanding.ran("otwórz okno ale nie dach", PL))
        assertTrue(TestUnderstanding.ran("закрий Спотіфай", UK) is ParseResult.CloseApp)
    }

    // --- later and reminders: an honest refusal, not silence ---

    private fun assertRefused(id: String, language: VoiceLanguage, vararg texts: String) {
        val wrong = texts.map { it to TestUnderstanding.of(it, language) }
            .filter { (_, u) -> TestUnderstanding.ran(u) != ParseResult.Unsupported(id) }.map { (text, u) -> "'$text' ${shown(u)}" }
        assertEquals("$language $id", emptyList<String>(), wrong)
    }

    @Test fun `a clear command for another time is refused as such`() {
        assertRefused(
            "later", PL, "za dziesięć minut wyłącz klimę", "jutro włącz ogrzewanie", "później otwórz okno", "wyłącz klimę później",
            "za godzinę włącz ogrzewanie", "jak dojedziemy do domu to otwórz bagażnik", "zagraj jutro będzie lepiej",
        )
        assertRefused("later", UK, "за десять хвилин вимкни клімат", "через годину увімкни опалення", "коли приїдемо додому відкрий багажник")
    }

    @Test fun `reminders and alarms are refused as such`() {
        assertRefused("reminder", PL, "przypomnij mi o mleku", "ustaw minutnik", "ustaw budzik na szóstą rano", "przypomnij mi żeby kupić mleko", "obudź mnie o siódmej")
        assertRefused("reminder", UK, "нагадай мені про молоко", "постав таймер", "постав будильник на шосту", "нагадай мені завтра купити хліб", "розбуди мене о сьомій")
    }

    @Test fun `then at the start is not later, a condition is nothing`() {
        assertEquals(ParseResult.Command("车窗关闭"), TestUnderstanding.ran("potem zamknij okna", PL))
        assertEquals(ParseResult.Command("车窗关闭"), TestUnderstanding.ran("потім закрий вікна", UK))
        assertEquals(emptyList<String>(), ranOf(listOf("jeśli będzie zimno włącz ogrzewanie", "jak zacznie padać zamknij okna"), PL))
    }

    // --- the cost of a long sentence ---

    /** 41 words are refused unread, so 39 repeats with the unknown word are the longest that is read. */
    private fun assertCheap(language: VoiceLanguage, louder: String, unknown: String) {
        TestUnderstanding.of("$louder $louder $unknown", language)
        for (repeats in listOf(16, 39, 40)) {
            val text = List(repeats) { louder }.joinToString(" ") + " $unknown"
            val start = System.nanoTime()
            TestUnderstanding.of(text, language)
            val ms = (System.nanoTime() - start) / 1_000_000
            println("AGAINST_DRIVER cost $language $repeats repeats: $ms ms")
            assertTrue("$language $repeats repeats: $ms ms", ms < COST_LIMIT_MS)
        }
    }

    @Test(timeout = 60_000) fun `a long Polish sentence with an unknown word is read at once`() = assertCheap(PL, "głośniej", "brzdęk")

    @Test(timeout = 60_000) fun `a long Ukrainian sentence with an unknown word is read at once`() = assertCheap(UK, "гучніше", "брязк")

    /** Sixty words of a real quarrel: not read as a command, not a crash, not a wait. */
    @Test(timeout = 60_000) fun `a long stammering speech is let go at once`() {
        val pl = "no nie nie nie ja mówię włącz włącz włącz tę klimę bo tu jest gorąco a ty nie nie nie słuchasz " +
            "zamknij okna albo nie nie nie otwórz otwórz otwórz i jeszcze radio włącz włącz włącz głośniej głośniej ciszej nie nie nie tak " +
            "przecież mówiłem już dwadzieścia dwa stopnie nie dwadzieścia trzy włącz włącz włącz to wreszcie nie nie nie"
        val uk = "ну ні ні ні я кажу увімкни увімкни увімкни цей клімат бо тут гаряче а ти не не не слухаєш " +
            "закрий вікна або ні ні ні відкрий відкрий відкрий і ще радіо увімкни увімкни увімкни гучніше гучніше тихіше ні ні ні так " +
            "я ж казав уже двадцять два градуси ні двадцять три увімкни увімкни увімкни це нарешті ні ні ні"
        for ((language, speech) in listOf(PL to pl, UK to uk)) {
            val words = speech.split(' ')
            assertTrue("$language ${words.size}", words.size in 55..65)
            assertEquals("$language whole", Understanding.None, TestUnderstanding.of(speech, language))
            // The longest pieces that are really read.
            for (from in 0..words.size - LONGEST_READ step 5) {
                val piece = words.subList(from, from + LONGEST_READ).joinToString(" ")
                val start = System.nanoTime()
                TestUnderstanding.of(piece, language)
                val ms = (System.nanoTime() - start) / 1_000_000
                assertTrue("$language from word $from: $ms ms", ms < SPEECH_LIMIT_MS)
            }
        }
    }

    private companion object {
        const val LONGEST_READ = 40
        const val SPEECH_LIMIT_MS = 1_000L

        /** Milliseconds are enough; the rest is for a slow, shared machine. */
        const val COST_LIMIT_MS = 5_000L

        /** Five under what is measured after round 5: 380 of 443, 375 of 432. */
        const val MIN_RUN_PL = 375
        const val MIN_RUN_UK = 370
    }
}
