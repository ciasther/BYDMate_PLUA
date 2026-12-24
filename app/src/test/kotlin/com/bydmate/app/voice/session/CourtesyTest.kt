package com.bydmate.app.voice.session

import android.content.Intent
import com.bydmate.app.agent.AgentTools
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceOverlayText
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.awaitTrue
import com.bydmate.app.voice.guess.FakeGuesser
import com.bydmate.app.voice.guess.Guess
import com.bydmate.app.voice.guess.Wording
import com.bydmate.app.voice.guess.withPhrases
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** What is said to the assistant itself, and the end of the navigation: whole conversations, Polish and Ukrainian. */
class CourtesyTest {

    private val rigs = mutableListOf<LocalVoiceRig>()
    private val shut = diParsData(speed = 0, acTemp = 22, windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0)

    private val Wording.thanks get() = of("dzięki", "дякую")
    private val Wording.hello get() = of("słyszysz mnie?", "ти мене чуєш?")
    private val Wording.fine get() = of("super", "супер")
    private val Wording.wrong get() = of("źle", "не так")
    private val Wording.no get() = of("nie", "ні")
    private val Wording.kept get() = of("Dobrze, zostawiam", "Гаразд, залишаю як є")

    private fun started(w: Wording, prepare: LocalVoiceRig.() -> Unit = {}) =
        LocalVoiceRig(w.language, snapshot = shut).also { rigs += it; it.prepare(); it.start() }

    private val LocalVoiceRig.lastSaid get() = spoken.last().first
    private val LocalVoiceRig.question get() = controller.question.value

    @After fun neverTheCloud() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.forEach { r -> coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) } }
    }

    // --- the answers ---

    @Test fun `thanks, a call and a question who it is are answered and it goes on listening`() {
        for (w in Wording.entries) {
            val answers = mapOf(
                w.thanks to w.of("Proszę", "Будь ласка"),
                w.hello to w.of("Tak, słucham", "Так, слухаю"),
                w.of("kim jesteś?", "хто ти?") to
                    w.of("Jestem asystentem tego auta. Powiedz: pomoc, a pokażę ci przykłady", "Я асистент цього авто. Скажіть: допомога, і я покажу приклади"),
            )
            for ((said, answer) in answers) {
                val r = started(w)
                r.say(said)
                assertEquals(said, listOf(answer), r.spoken.map { it.first })
                assertTrue(said, r.actions.isEmpty())
                assertTrue(said, r.controller.sessionActive())
                assertEquals(said, VoiceJournalEntry.Outcome.OK, r.journal.entries.value.single().outcome)
            }
        }
    }

    @Test fun `praise passes without a word or a sound, only the journal knows`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.fine)
            assertTrue("${r.spoken}", r.spoken.isEmpty())
            verify(exactly = 0) { r.earcon.ok(); r.earcon.fail(); r.earcon.ask(); r.earcon.missed() }
            assertTrue(r.actions.isEmpty())
            assertEquals(VoiceJournalEntry.Outcome.OK, r.journal.entries.value.single().outcome)
            assertEquals(VoiceUiState.Listening, r.controller.state.value)
            assertTrue(r.controller.sessionActive())
        }
    }

    // --- no miss, no command ---

    @Test fun `silent courtesies leave the count of misses alone, an answered one starts it over`() {
        for (w in Wording.entries) for (silent in listOf(w.fine, w.no)) {
            // "Nie" after a command is about that command, so nothing is done first.
            val adding = started(w)
            for (said in listOf(w.battery, silent, w.unknown, silent)) adding.say(said)
            assertTrue("$silent adds nothing", adding.controller.sessionActive())
            adding.say(w.unknown)
            awaitTrue { !adding.controller.sessionActive() }

            val thanked = started(w)
            for (said in listOf(w.battery, w.unknown, w.thanks, w.unknown)) thanked.say(said)
            assertTrue("$w: one miss since the thanks", thanked.controller.sessionActive())
        }
    }

    @Test fun `from the third silent courtesy in a row each is a miss, a command starts the row over`() {
        for (w in Wording.entries) for (silent in listOf(w.fine, w.no)) {
            val r = started(w)
            r.say(w.battery)
            repeat(2) { r.say(silent) }
            r.say(w.battery)
            val spoken = r.spoken.size
            repeat(3) { r.say(silent) }
            assertTrue("$silent: one miss", r.controller.sessionActive())
            r.say(silent)
            awaitTrue { !r.controller.sessionActive() }
            assertEquals("not a word to the passengers: ${r.spoken}", spoken, r.spoken.size)
        }
    }

    @Test fun `passengers who only agree with each other end the conversation`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.battery)
            val spoken = r.spoken.size
            for (said in listOf(w.of("no dobrze", "ну добре"), w.yes, w.fine)) r.say(said)
            assertTrue("$w: not on the first miss", r.controller.sessionActive())
            r.say(w.yes)
            awaitTrue { !r.controller.sessionActive() }
            assertEquals("${r.spoken}", spoken, r.spoken.size)
        }
    }

    @Test fun `with the setting to end after a command a courtesy ends nothing`() {
        for (w in Wording.entries) for (row in listOf(listOf(w.thanks, w.hello), listOf(w.fine, w.no))) {
            val r = started(w) { closeAfterCommand = true }
            row.forEach(r::say)
            assertEquals("$w: no end was even considered", 0, r.closeChecks.get())
            assertTrue("$w", r.controller.sessionActive())
            r.say(w.climate)
            assertEquals("$w: a command does arm it", 1, r.closeChecks.get())
        }
    }

    @Test fun `after thanks a bit more and an undo still mean the command before it`() {
        for (w in Wording.entries) {
            val more = started(w)
            more.say(w.of("cieplej", "тепліше"))
            more.say(w.thanks)
            more.say(w.of("jeszcze trochę", "ще трохи"))
            assertEquals("$w ${more.spoken}", 2, more.dispatched.size)

            val back = started(w)
            back.say(w.window)
            back.say(w.thanks)
            back.say(w.undo)
            assertEquals("$w", listOf("主驾打开100", "主驾打开0"), back.dispatched)
        }
    }

    // --- "that was wrong" ---

    @Test fun `wrong after a command offers to take it back, once and only after yes`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.window)
            r.say(w.wrong)
            assertEquals(w.of("Cofnąć ostatnią zmianę?", "Скасувати останню зміну?"), r.question?.text)
            assertEquals(1, r.dispatched.size)
            r.say(w.yes)
            r.say(w.yes)
            assertEquals("$w", listOf("主驾打开100", "主驾打开0"), r.dispatched)

            val kept = started(w)
            kept.say(w.window)
            kept.say(w.wrong)
            kept.say(w.no)
            assertEquals(w.kept, kept.lastSaid)
            assertNull(kept.question)
            assertEquals("$w", listOf("主驾打开100"), kept.dispatched)
        }
    }

    @Test fun `wrong with nothing to take back asks to say it otherwise, and that is answered aloud`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.wrong)
            assertEquals(w.of("Dobrze, powiedz inaczej", "Добре, скажіть інакше"), r.lastSaid)
            assertNull(r.question)
            r.say(w.unknown)
            assertEquals("${r.spoken}", 2, r.spoken.size)
            assertTrue(r.controller.sessionActive())
        }
    }

    @Test fun `a bare no with nothing to take back passes in silence`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.no)
            assertTrue("${r.spoken}", r.spoken.isEmpty())
            assertNull(r.question)
            assertTrue(r.actions.isEmpty())
            assertTrue(r.controller.sessionActive())
        }
    }

    // --- an open question ---

    private fun askedAboutTrunk(w: Wording) = started(w).also { r ->
        r.say(w.of("otworz bagaznik prosze cie", "відкрий багажникк"))
        assertNotNull("$w ${r.spoken}", r.question)
    }

    @Test fun `courtesies leave an open question waiting, yes then runs it once`() {
        for (w in Wording.entries) for (many in 1..2) {
            val r = askedAboutTrunk(w)
            val asked = r.question?.id
            val said = r.spoken.size
            repeat(many) { r.say(if (it % 2 == 0) w.thanks else w.hello) }
            assertEquals("$w $many", asked, r.question?.id)
            assertEquals("only the first one brings the question back: ${r.spoken}", said + 1, r.spoken.size)
            assertTrue("nothing moves without a yes", r.actions.isEmpty())
            r.say(w.yes)
            r.say(w.yes)
            assertEquals("$w $many", listOf("开后备箱"), r.dispatched)
        }
    }

    @Test fun `the third courtesy in a row ends the open question without a word`() {
        for (w in Wording.entries) for (row in listOf(listOf(w.thanks, w.hello, w.thanks), listOf(w.fine, w.fine, w.fine))) {
            val r = askedAboutTrunk(w)
            row.dropLast(1).forEach(r::say)
            assertNotNull("$row", r.question)
            val spoken = r.spoken.size
            r.say(row.last())
            assertNull("$row", r.question)
            assertEquals("$row ${r.spoken}", spoken, r.spoken.size)
            assertTrue("one miss ends no conversation", r.controller.sessionActive())
            r.say(w.yes)
            assertTrue("there is nothing left to confirm", r.actions.isEmpty())
        }
    }

    @Test fun `after a courtesy no and not that still refuse the open question`() {
        for (w in Wording.entries) for (refusal in listOf(w.no, w.of("nie to", "не те"))) {
            val r = askedAboutTrunk(w)
            r.say(w.thanks)
            r.say(refusal)
            assertNull("$refusal ${r.spoken}", r.question)
            assertEquals(refusal, w.kept, r.lastSaid)
            assertTrue(refusal, r.actions.isEmpty())
        }
    }

    // --- "say it again" ---

    private val Wording.again get() =
        if (this == Wording.POLISH) listOf("powtórz", "co powiedziałeś", "nie usłyszałem") else listOf("повтори", "що ти сказав", "не почув")
    private val Wording.listening get() = of("Tak, słucham", "Так, слухаю")

    /** What the card was told, in order. */
    private fun LocalVoiceRig.shown(): List<String> = CopyOnWriteArrayList<String>().also { all -> controller.showAnswerHook = { all += it } }

    @Test fun `a reply is said and shown again as it was, nothing is done twice and the undo stays`() {
        for (w in Wording.entries) for (said in listOf(w.window, w.battery)) {
            val r = started(w) { snapshot = shut.copy(soc = 72) }
            val shown = r.shown()
            r.say(said)
            val reply = r.spoken.single()
            val sent = r.dispatched
            assertEquals(said, if (said == w.window) 1 else 0, sent.size)
            for (again in w.again + w.again.first()) r.say(again)
            assertEquals("$said, in the same voice", List(5) { reply }, r.spoken.toList())
            assertEquals(said, List(5) { shown.first() }, shown)
            assertEquals(said, sent, r.dispatched)
            assertEquals("courtesy=repeat", r.journal.entries.value.first().command)
            assertTrue(said, r.controller.sessionActive())
            if (said == w.window) {
                r.say(w.undo)
                assertEquals(listOf("主驾打开100", "主驾打开0"), r.dispatched)
            }
        }
    }

    @Test fun `asked for in the other language the reply keeps its words and its voice`() {
        for ((w, other) in listOf(Wording.POLISH to Wording.UKRAINIAN, Wording.UKRAINIAN to Wording.POLISH)) {
            val r = started(w)
            r.say(w.climate)
            r.say(other.again.first())
            assertEquals(List(2) { r.spoken.first() }, r.spoken.toList())
        }
    }

    @Test fun `an open question is asked again as it was, the answer then counts`() {
        for (w in Wording.entries) {
            val questions = listOf(
                Triple(w.of("otworz bagaznik prosze cie", "відкрий багажникк"), w.yes, "开后备箱"),
                Triple(w.of("włącz światła", "увімкни світла"), null, "打开日行灯"),
                Triple(w.unknown, w.of("pierwsze", "перше"), "方向盘加热"),
            )
            for ((said, answer, command) in questions) {
                val r = started(w) { if (said == w.unknown) controller.phraseGuesser = FakeGuesser(w.three) }
                r.say(said)
                val asked = requireNotNull(r.question) { "$said ${r.spoken}" }
                w.again.forEach(r::say)
                assertEquals(said, asked, r.question)
                assertEquals(said, List(4) { r.spoken.first() }, r.spoken.toList())
                assertTrue(said, r.actions.isEmpty())
                r.say(answer ?: asked.options.last())
                assertEquals(said, listOf(command), r.dispatched)
            }
        }
    }

    @Test fun `asking for the question again is no failed answer and gives no new chance`() {
        for (w in Wording.entries) {
            val unclear = askedAboutTrunk(w)
            for (said in listOf(w.again.first(), w.unknown)) unclear.say(said)
            assertNotNull("$w: the first unclear answer", unclear.question)
            unclear.say(w.again.first())
            assertEquals("the hint is what was said last", List(2) { w.of("Powiedz: tak albo nie", "Скажіть: так або ні") }, unclear.spoken.takeLast(2).map { it.first })
            unclear.say(w.unknown)
            assertNull("$w: the second one", unclear.question)

            val numbers = started(w)
            for (said in listOf(w.of("ustaw temperaturę", "встанови температуру"), "15", "34", w.again.first())) numbers.say(said)
            assertNotNull("$w: two wrong numbers", numbers.question)
            numbers.say("50")
            assertNull("$w: the third one", numbers.question)
            assertEquals(w.kept, numbers.lastSaid)
            assertTrue(unclear.actions.isEmpty() && numbers.actions.isEmpty())
        }
    }

    @Test fun `after a wrong number the range is said again, also when the time ran out, and the count goes on`() {
        for (w in Wording.entries) for (last in listOf("22", "50")) {
            val r = started(w)
            for (said in listOf(w.of("ustaw temperaturę", "встанови температуру"), "15", "34")) r.say(said)
            r.say(w.again.first())
            r.now.addAndGet(TOO_LONG_MS)
            r.say(w.again.first())
            assertEquals("$w", List(4) { w.of("Od 16 do 33 stopni", "Від 16 до 33 градусів") }, r.spoken.drop(1).map { it.first })
            assertNotNull("$w", r.question)
            r.say(last)
            assertNull("$w $last", r.question)
            assertEquals("$w $last", if (last == "22") listOf("设置温度22") else emptyList(), r.dispatched)
        }
    }

    @Test fun `a question that ran out is open again once it is said again, the answer then runs once`() {
        for (w in Wording.entries) {
            val offers = started(w) { controller.phraseGuesser = FakeGuesser(w.three) }.also { it.say(w.unknown) }
            for ((r, answer, command) in listOf(
                Triple(askedAboutTrunk(w), w.yes, "开后备箱"),
                Triple(offers, w.of("drugie", "друге"), "自动空调"),
            )) {
                val asked = requireNotNull(r.question)
                r.now.addAndGet(TOO_LONG_MS)
                r.say(w.again.first())
                assertEquals("$w $command", asked, r.question)
                assertEquals("$w $command", List(2) { r.spoken.first() }, r.spoken.toList())
                assertTrue("$w $command", r.actions.isEmpty())
                for (said in listOf(answer, w.yes)) r.say(said)
                assertEquals("$w", listOf(command), r.dispatched)
            }
        }
    }

    @Test fun `an answered question is not opened again, only the reply is said`() {
        for (w in Wording.entries) for ((answer, sent) in listOf(w.no to emptyList(), w.yes to listOf("开后备箱"))) {
            val r = askedAboutTrunk(w)
            r.say(answer)
            val reply = r.spoken.last()
            if (answer == w.no) assertEquals(w.kept, reply.first)
            for (wait in listOf(0L, TOO_LONG_MS)) {
                r.now.addAndGet(wait)
                r.say(w.again.first())
                assertEquals("$w $answer", reply, r.spoken.last())
                assertNull("$w $answer", r.question)
                r.say(w.yes)
                assertEquals("$w $answer", sent, r.dispatched)
            }
            assertEquals("question, reply and the reply twice more", 4, r.spoken.size)
        }
    }

    @Test fun `a question of an ended conversation is not said again in the next one`() {
        for (w in Wording.entries) {
            val r = askedAboutTrunk(w)
            r.stop()
            r.start()
            r.say(w.again.first())
            assertEquals("$w", w.listening, r.lastSaid)
            assertNull("$w", r.question)
            r.say(w.yes)
            assertTrue("$w ${r.dispatched}", r.actions.isEmpty())
        }
    }

    @Test fun `a question that ran out before the language was changed is only read`() {
        for ((w, other) in listOf(Wording.POLISH to Wording.UKRAINIAN, Wording.UKRAINIAN to Wording.POLISH)) {
            val r = askedAboutTrunk(w)
            r.now.addAndGet(TOO_LONG_MS)
            r.language = other.language
            r.say(w.again.first())
            assertEquals("$w", List(2) { r.spoken.first() }, r.spoken.toList())
            assertNull("$w", r.question)
            r.say(w.yes)
            assertTrue("$w ${r.dispatched}", r.actions.isEmpty())
        }
    }

    @Test fun `with nothing said yet, also in a new conversation, it only tells that it listens`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.again.first())
            assertEquals(listOf(w.listening), r.spoken.map { it.first })
            r.say(w.window)
            r.stop()
            r.start()
            r.say(w.again.first())
            assertEquals("$w: not the old reply", w.listening, r.lastSaid)
            assertEquals(1, r.dispatched.size)
        }
    }

    @Test fun `not understood is said again and other words are still awaited`() {
        for (w in Wording.entries) {
            val r = started(w)
            r.say(w.unknown)
            val told = r.spoken.single()
            repeat(2) { r.say(w.again.first()) }
            assertEquals(List(3) { told }, r.spoken.toList())
            r.say(w.otherUnknown)
            assertTrue("$w ${r.spoken}", r.lastSaid.startsWith(w.still))
        }
    }

    @Test fun `with the voice off the reply is only shown again`() {
        for (w in Wording.entries) {
            val r = started(w) { voiceOn = false }
            val shown = r.shown()
            r.say(w.window)
            r.say(w.again.first())
            assertEquals("$w", List(2) { shown.first() }, shown)
            assertTrue("${r.spoken}", r.spoken.isEmpty())
            assertEquals(1, r.dispatched.size)
        }
    }

    // --- guesses ---

    @Test fun `a courtesy is never offered, never doubted and never learned`() {
        for (w in Wording.entries) {
            lateinit var store: VoiceAliasStore
            val sure = FakeGuesser(listOf(Guess(w.seat, 0.99f)))
            for (said in listOf(w.thanks, w.fine, w.hello)) {
                val doubted = started(w) { controller.phraseGuesser = sure }
                doubted.say(said)
                assertNull(said, doubted.question)
                assertTrue(said, doubted.actions.isEmpty())
            }

            val taught = started(w) {
                store = withPhrases()
                controller.phraseGuesser = sure
            }
            for (said in listOf(w.unknown, w.thanks, w.yes)) taught.say(said)
            assertEquals("the phrase before the question", listOf(w.unknown), runBlocking { store.list() }.map { it.heard })

            val offered = started(w) { controller.phraseGuesser = FakeGuesser(listOf(Guess(w.thanks, 0.99f))) }
            offered.say(w.unknown)
            assertNull("$w", offered.question)
        }
    }

    // --- the end of the navigation ---

    private val Wording.endRoute get() = of("zakończ nawigację", "закрий навігацію")

    private val Wording.openRoute get() = of("otwórz nawigację", "відкрий навігацію")

    private val known = listOf(WAZE, GMAPS, YANDEX, DGIS)

    /** The map apps [installed] in the car, those [open] on its screens and the one [chosen] for routes. */
    private fun withNavigators(w: Wording, installed: List<String>, open: List<String>, chosen: String? = null) = started(w) {
        val launcher = mockk<Intent>()
        every { ctx.packageManager.getLaunchIntentForPackage(any()) } answers { launcher.takeIf { firstArg<String>() in installed } }
        every { ctx.getSharedPreferences("voice", any()).getString("route_navigator", any()) } returns chosen
        isOpen = { it in open }
    }

    private fun assertCloses(expected: String, r: LocalVoiceRig, w: Wording) = assertSends("app_close", expected, r, w.endRoute)

    private fun assertSends(kind: String, app: String, r: LocalVoiceRig, said: String) {
        r.say(said)
        val sent = r.actions.single()
        assertEquals(said, kind to app, sent.kind to JSONObject(sent.payload.orEmpty()).getString("packageName"))
        assertTrue(r.controller.state.value is VoiceUiState.Done)
    }

    @Test fun `the end of the navigation closes the one that is open, the one for routes first`() {
        for (w in Wording.entries) {
            assertCloses(WAZE, withNavigators(w, known, open = known), w)
            assertCloses(GMAPS, withNavigators(w, known, open = listOf(YANDEX, GMAPS)), w)
            assertCloses(YANDEX, withNavigators(w, known, open = listOf(YANDEX)), w)
            assertCloses(DGIS, withNavigators(w, known, open = listOf(DGIS)), w)
            assertCloses(GMAPS, withNavigators(w, known - WAZE, open = known), w)
            assertCloses(YANDEX, withNavigators(w, known, open = known, chosen = "yandex"), w)
            assertCloses(WAZE, withNavigators(w, known, open = listOf(WAZE), chosen = "gmaps"), w)
        }
    }

    @Test fun `a chosen navigator that is gone from the car gives way to the one that is there`() {
        for (w in Wording.entries) for (gone in listOf("waze", "gmaps")) {
            fun rig(installed: List<String> = listOf(YANDEX)) = withNavigators(w, installed, open = installed, chosen = gone)
            assertSends("app_launch", YANDEX, rig(), w.openRoute)
            assertCloses(YANDEX, rig(), w)

            val noNavigator = VoiceOverlayText.noNavigator(w.language)
            for ((installed, why) in listOf(listOf(YANDEX) to VoiceOverlayText.routeFailed(w.language), emptyList<String>() to noNavigator)) {
                val r = rig(installed)
                coEvery { r.tools.routeHomeWork("home", any(), any()) } returns
                    AgentTools.HomeWorkRoute(error = "no route", viaPlace = true, placeName = "Dom", json = "{}")
                r.say(w.of("nawiguj do domu", "їдь додому"))
                val entry = r.journal.entries.value.single()
                assertEquals("$w $gone", VoiceJournalEntry.Outcome.BLOCKED, entry.outcome)
                assertTrue("$w $gone $installed: ${r.statuses.last()}", r.statuses.any { (it.first as? VoiceUiState.Blocked)?.reason?.contains(why) == true })
            }
        }
    }

    @Test fun `when the car cannot tell what is open the one for routes is closed`() {
        for (w in Wording.entries) {
            for ((chosen, closed) in listOf(null to WAZE, "gmaps" to GMAPS)) {
                val r = withNavigators(w, known, open = emptyList(), chosen = chosen)
                r.isOpen = { null }
                assertCloses(closed, r, w)
            }
        }
    }

    @Test fun `with no navigation open the driver hears so and nothing is closed`() {
        for (w in Wording.entries) {
            val r = withNavigators(w, known, open = emptyList())
            r.say(w.endRoute)
            assertEquals(listOf(w.of("Nawigacja nie jest włączona", "Навігацію не ввімкнено")), r.spoken.map { it.first })
            assertTrue(r.actions.isEmpty())
            assertEquals(VoiceJournalEntry.Outcome.OK, r.journal.entries.value.single().outcome)
            assertTrue(r.controller.sessionActive())
        }
    }

    @Test fun `without a navigator or when it does not close the driver is told`() {
        for (w in Wording.entries) {
            val none = withNavigators(w, installed = emptyList(), open = emptyList())
            none.say(w.openRoute)
            val refusal = none.lastSaid
            none.say(w.endRoute)
            assertEquals("the same as for opening", listOf(refusal, refusal), none.spoken.map { it.first })
            assertTrue(none.actions.isEmpty())

            val failed = withNavigators(w, known, open = listOf(WAZE))
            failed.dispatchResult = DispatchResult(false, "powód nie działa")
            failed.say(w.endRoute)
            assertEquals(1, failed.actions.size)
            assertTrue(failed.controller.state.value is VoiceUiState.Blocked)
            assertEquals("powód nie działa", failed.journal.entries.value.first().reason)
            assertFalse(failed.spoken.isEmpty())
        }
    }

    private companion object {
        /** An open question waits 30 s. */
        const val TOO_LONG_MS = 31_000L

        const val WAZE = "com.waze"
        const val GMAPS = "com.google.android.apps.maps"
        const val YANDEX = "ru.yandex.yandexnavi"
        const val DGIS = "ru.dublgis.dgismobile"
    }
}
