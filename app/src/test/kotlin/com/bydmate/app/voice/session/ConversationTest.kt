package com.bydmate.app.voice.session

import com.bydmate.app.agent.AgentTools
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.automation.VoiceFireResult
import com.bydmate.app.data.local.entity.PlaceEntity
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.VoiceAutomationMatch
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.awaitTrue
import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.guess.Wording
import io.mockk.coEvery
import io.mockk.coVerify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Whole conversations, Polish and Ukrainian: from what the driver says to what the car is sent, what he hears and what the card shows. */
class ConversationTest {

    private val rigs = mutableListOf<LocalVoiceRig>()

    private fun started(language: VoiceLanguage = VoiceLanguage.PL, snapshot: DiParsData? = diParsData(speed = 0, acTemp = 22), prepare: LocalVoiceRig.() -> Unit = {}) =
        LocalVoiceRig(language, snapshot = snapshot).also { rigs += it; it.prepare(); it.start() }

    /** No conversation of these may reach the cloud, whatever it was about. */
    @After fun neverTheCloud() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.forEach { r ->
            coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
            coVerify(exactly = 0) { r.agent.expectsFollowUp() }
        }
    }

    private fun pl(vararg words: String) = VoiceLanguage.PL to words.toList()
    private fun uk(vararg words: String) = VoiceLanguage.UK to words.toList()
    private val LocalVoiceRig.lastSaid get() = spoken.last().first
    private val LocalVoiceRig.state get() = controller.state.value

    // --- several things at once ---

    @Test fun `two different things in one sentence are both done, told once and journaled apart`() {
        for ((lang, w) in listOf(pl("zamknij okna i zrób głośniej"), uk("зачини вікна і зроби гучніше"))) {
            val r = started(lang)
            r.say(w[0])

            assertEquals("$lang", listOf("车窗关闭", "media_volume"), r.actions.map { it.command })
            assertEquals("$lang ${r.spoken}", 1, r.spoken.size)
            assertEquals(2, r.journal.entries.value.size)
            assertTrue(r.journal.entries.value.all { it.outcome == VoiceJournalEntry.Outcome.OK })
            assertEquals(r.lastSaid, (r.state as VoiceUiState.Done).result)
        }
    }

    // --- taking back ---

    private val windows = diParsData(speed = 0, acTemp = 22, windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0)

    @Test fun `undo brings back the state from before, once`() {
        for ((lang, w) in listOf(pl("otwórz okno kierowcy", "cofnij"), uk("відчини вікно водія", "поверни назад"))) {
            val r = started(lang, windows)
            r.say(w[0])
            assertTrue("$lang", (r.state as VoiceUiState.Done).canUndo)
            r.say(w[1])
            assertEquals("$lang", "主驾打开0", r.dispatched.last())
            assertEquals(2, r.dispatched.size)
            assertFalse((r.state as VoiceUiState.Done).canUndo)
            r.say(w[1])
            assertEquals("$lang", if (lang == VoiceLanguage.PL) "Tego nie umiem cofnąć" else "Цього я не вмію скасувати", r.lastSaid)
            assertEquals(2, r.dispatched.size)
        }
    }

    @Test fun `undo works in the next conversation, but not after five minutes`() {
        for ((wait, back) in listOf(299_000L to true, 301_000L to false)) {
            val r = started(snapshot = windows)
            r.say("otwórz okno kierowcy")
            r.stop()
            r.now.addAndGet(wait)
            r.start()
            r.say("cofnij")
            assertEquals("after $wait ms", if (back) 2 else 1, r.dispatched.size)
        }
    }

    @Test fun `a touch undoes too, in a conversation and after it without the microphone`() {
        val during = started(snapshot = windows)
        during.say("otwórz okno kierowcy")
        during.turn { during.controller.undoByTouch() }
        assertEquals("主驾打开0", during.dispatched.last())

        val after = started(snapshot = windows)
        after.say("otwórz okno kierowcy")
        after.stop()
        after.controller.undoByTouch()
        awaitTrue { after.announced.isNotEmpty() }
        assertEquals("主驾打开0", after.dispatched.last())
        assertTrue(after.announced.single().startsWith("Cofam: "))
        assertFalse(after.controller.listening.value)
        after.controller.undoByTouch()
        Thread.sleep(200)
        assertEquals("a second touch does nothing", 2, after.dispatched.size)
    }

    /** The car has a navigation, it is [open], and the route home can be started. */
    private fun onTheWay(language: VoiceLanguage = VoiceLanguage.PL, open: Boolean = true) =
        started(language, windows.copy(windowFL = 40)) {
            isOpen = { open }
            coEvery { tools.routeHomeWork("home", any(), any()) } returns
                AgentTools.HomeWorkRoute(error = null, viaPlace = false, placeName = "Dom", json = "{}")
        }

    @Test fun `a route is taken back by closing the navigation, once`() {
        for ((lang, w) in listOf(
            pl("jedź do domu", "cofnij", "Cofam: zamykam nawigację", "Tego nie umiem cofnąć"),
            uk("їдь додому", "поверни як було", "Скасовую: закриваю навігацію", "Цього я не вмію скасувати"),
        )) {
            val r = onTheWay(lang)
            r.say(w[0])
            assertTrue("$lang ${r.spoken}", (r.state as VoiceUiState.Done).canUndo)
            r.say(w[1])
            assertEquals("$lang", listOf("app_close"), r.actions.map { it.kind })
            assertEquals(w[2], r.lastSaid)
            r.say(w[1])
            assertEquals(w[3], r.lastSaid)
            assertEquals("$lang", 1, r.actions.size)
        }
    }

    @Test fun `a navigation that cannot be closed is told with the reason, not as taken back`() {
        for ((lang, w) in listOf(
            pl("jedź do domu", "cofnij", "Nawigacja nie jest włączona"), uk("їдь додому", "поверни як було", "Навігацію не ввімкнено"),
        )) {
            val refused = onTheWay(lang)
            refused.say(w[0])
            refused.dispatchResult = DispatchResult(false, "powód nie działa")
            refused.say(w[1])
            assertEquals(listOf("app_close"), refused.actions.map { it.kind })
            assertEquals("$lang", "${lang.failed}: powód nie działa", refused.lastSaid)
            assertTrue(refused.state is VoiceUiState.Blocked)

            val closed = onTheWay(lang, open = false)
            closed.say(w[0])
            closed.say(w[1])
            assertEquals("$lang", w[2], closed.lastSaid)
            assertTrue(closed.actions.isEmpty())
        }
    }

    @Test fun `a route and windows said together go back together, the windows first`() {
        for ((lang, w) in listOf(pl("jedź do domu i zamknij okna", "cofnij"), uk("їдь додому і зачини вікна", "поверни як було"))) {
            val r = onTheWay(lang)
            r.say(w[0])
            assertEquals("$lang", listOf("车窗关闭"), r.dispatched)
            r.say(w[1])
            val back = r.actions.drop(1)
            assertEquals("$lang", listOf("主驾打开40", "副驾打开0", "后左打开0", "后右打开0"), back.dropLast(1).map { it.command })
            assertEquals("$lang", "app_close", back.last().kind)
        }
    }

    @Test fun `the undo on the card takes a route back after the conversation too`() {
        for ((lang, w) in listOf(
            pl("jedź do domu", "Cofam: zamykam nawigację"), uk("їдь додому", "Скасовую: закриваю навігацію"),
        )) {
            val r = onTheWay(lang)
            r.say(w[0])
            r.stop()
            r.controller.undoByTouch()
            awaitTrue { r.announced.isNotEmpty() }
            assertEquals("$lang", listOf("app_close"), r.actions.map { it.kind })
            assertEquals(w[1], r.announced.single())
            assertFalse(r.controller.listening.value)
        }
    }

    @Test fun `locks and trunks are never undone`() {
        for (phrase in listOf("zamknij drzwi na zamek", "zablokuj auto", "otwórz bagażnik")) {
            val r = started(snapshot = windows)
            r.say(phrase)
            if (r.controller.question.value != null) r.say("tak")
            assertEquals("$phrase ${r.spoken}", 1, r.dispatched.size)
            assertFalse(phrase, (r.state as VoiceUiState.Done).canUndo)
            r.say("cofnij")
            assertEquals(phrase, 1, r.dispatched.size)
        }
    }

    @Test fun `without fresh car data there is nothing honest to go back to`() {
        val r = started(snapshot = null)
        r.say("zamknij okno kierowcy")
        assertEquals(1, r.dispatched.size)
        r.say("cofnij")
        assertEquals(1, r.dispatched.size)
        assertEquals("Tego nie umiem cofnąć", r.lastSaid)
    }

    // --- a step more, a step less ---

    @Test fun `a step starts from what the car reports`() {
        val now = diParsData(speed = 0, acTemp = 22, fanLevel = 3)
        for ((lang, w) in listOf(pl("cieplej", "mocniejszy nawiew"), uk("тепліше", "сильніший обдув"))) {
            val r = started(lang, now)
            w.forEach { r.say(it) }
            assertEquals("$lang ${r.spoken}", listOf("设置温度23", "风量4"), r.dispatched)
        }
        val quieter = started(snapshot = now)
        quieter.say("ciszej o dwa")
        assertEquals("-2", quieter.actions.single().payload)
    }

    @Test fun `at the limit the driver is told so and nothing is sent`() {
        for ((lang, w) in listOf(
            pl("cieplej", "Już jest maksimum, 33 stopnie"), uk("тепліше", "Уже максимум, 33 градуси"),
            pl("mocniejszy nawiew", "Już jest maksimum"), uk("сильніший обдув", "Уже максимум"),
        )) {
            val r = started(lang, diParsData(speed = 0, acTemp = 33, fanLevel = 7))
            r.say(w[0])
            assertEquals(w[1], r.lastSaid)
            assertTrue(r.actions.isEmpty())
        }
    }

    @Test fun `without a reading no level is guessed`() {
        for ((lang, w) in listOf(pl("cieplej", "mocniejszy nawiew"), uk("тепліше", "сильніший обдув"))) {
            val r = started(lang, diParsData(speed = 0))
            w.forEach {
                r.say(it)
                assertTrue("$it ${r.state}", r.state is VoiceUiState.Blocked)
            }
            assertTrue(r.actions.isEmpty())
            assertEquals("refused aloud each time", 2, r.spoken.size)
        }
    }

    // --- places and automations ---

    @Test fun `a new place is saved where the car stands and found again`() {
        for ((lang, w) in listOf(pl("zapisz to miejsce jako działka", "działka"), uk("збережи це місце як дача", "дача"))) {
            val r = started(lang)
            r.say(w[0])
            val place = r.places.single()
            assertEquals("$lang", listOf(w[1], 52.1, 21.0), listOf(place.name.lowercase(), place.lat, place.lon))
            assertTrue(r.state is VoiceUiState.Done)
        }
    }

    @Test fun `a known place is moved only after yes`() {
        for (answer in listOf("nie", "tak")) {
            val r = started { places += PlaceEntity(id = 7, name = "działka", lat = 1.0, lon = 2.0) }
            r.say("zapisz to miejsce jako działka")
            assertEquals("Zastąpić miejsce działka?", r.controller.question.value?.text)
            assertEquals(1.0, r.places.single().lat, 0.0)
            r.say(answer)
            assertEquals(answer, if (answer == "tak") 52.1 else 1.0, r.places.single().lat, 0.0)
            assertEquals("its automations keep it", 7L, r.places.single().id)
        }
    }

    @Test fun `a place is not saved from an old or missing position`() {
        for (fix in listOf(null, AgentTools.GpsFix(1.0, 1.0, ageMs = 120_001L, live = false))) {
            val r = started { gpsFix = fix }
            r.say("zapisz to miejsce jako działka")
            assertTrue(r.places.isEmpty())
            assertEquals("Nie znam teraz położenia auta, miejsce nie zostało zapisane", r.lastSaid)
        }
    }

    @Test fun `a route goes to the saved place, a failed one is told`() {
        val home = PlaceEntity(id = 1, name = "działka", lat = 1.0, lon = 2.0)
        val r = started { places += home; names.value = KnownNames(listOf("działka"), emptyList(), emptyList()) }
        r.say("jedź na działkę")
        coVerify(exactly = 1) { r.tools.routeToPlace(home, true) }
        assertTrue(r.state is VoiceUiState.Done)

        coEvery { r.tools.routeToPlace(any(), any()) } returns "navigator failed"
        r.say("jedź na działkę")
        assertTrue("${r.state}", r.state is VoiceUiState.Blocked)
        assertEquals(2, r.spoken.size)
    }

    @Test fun `an automation runs by its name, two of one name are asked about`() {
        val evening = VoiceAutomationMatch(4, "Wieczór")
        val r = started {
            names.value = KnownNames(emptyList(), listOf("Wieczór"), emptyList())
            coEvery { rules.named(any()) } returns listOf(evening)
            coEvery { engine.fireVoiceRule(any(), any()) } returns VoiceFireResult.Fired
        }
        r.say("uruchom automatyzację wieczór")
        coVerify(exactly = 1) { r.engine.fireVoiceRule(4, any()) }

        coEvery { r.rules.named(any()) } returns listOf(evening, evening.copy(ruleId = 5))
        r.say("uruchom automatyzację wieczór")
        coVerify(exactly = 1) { r.engine.fireVoiceRule(any(), any()) }
        val asked = r.controller.question.value!!
        assertEquals(listOf("Wieczór 1", "Wieczór 2"), asked.options)
        r.turn { r.controller.answerByTouch(asked.id, 1) }
        coVerify(exactly = 1) { r.engine.fireVoiceRule(5, any()) }
    }

    @Test fun `an automation that may not run now is told and not repeated`() {
        for ((result, said) in listOf(
            VoiceFireResult.ParkRequired to "Ta automatyzacja działa tylko na postoju, na biegu P",
            VoiceFireResult.SpeedUnknown to "Nie otworzę, bo nie znam prędkości",
            VoiceFireResult.NotFound to "Nie widzę automatyzacji Wieczór",
        )) {
            val r = started {
                names.value = KnownNames(emptyList(), listOf("Wieczór"), emptyList())
                coEvery { rules.named(any()) } returns listOf(VoiceAutomationMatch(4, "Wieczór"))
                coEvery { engine.fireVoiceRule(any(), any()) } returns result
            }
            r.say("uruchom automatyzację wieczór")
            assertEquals(said, r.lastSaid)
            assertTrue(r.state is VoiceUiState.Blocked)
            coVerify(exactly = 1) { r.engine.fireVoiceRule(any(), any()) }
        }
    }

    // --- questions ---

    @Test fun `a doubtful command does nothing until yes and runs once`() {
        for ((lang, w) in listOf(pl(Wording.POLISH.doubtful, "tak"), uk(Wording.UKRAINIAN.doubtful, "так"))) {
            val r = started(lang)
            r.say(w[0])
            val asked = r.controller.question.value
            assertTrue("$lang ${r.state}", r.state is VoiceUiState.Asking && asked != null)
            assertTrue(r.actions.isEmpty())
            r.say(w[1])
            assertEquals("$lang", listOf("自动空调"), r.dispatched)
            r.controller.answerByTouch(asked!!.id, 0)
            r.say(w[1])
            assertEquals("no second time", 1, r.dispatched.size)
        }
    }

    @Test fun `no, a touch on no and silence all leave the car alone`() {
        for (way in listOf("nie", "touch", "silence")) {
            val r = started()
            r.say("łącz klimatyzację")
            val id = r.controller.question.value!!.id
            when (way) {
                "nie" -> r.say("nie")
                "touch" -> r.turn { r.controller.answerByTouch(id, 1) }
                else -> r.endSessionBySilence()
            }
            assertNull(way, r.controller.question.value)
            assertTrue(way, r.actions.isEmpty())
            if (way == "silence") assertTrue(r.statuses.any { it.first is VoiceUiState.Closing })
            else assertEquals(way, "Dobrze, zostawiam", r.lastSaid)
        }
    }

    @Test fun `a no with a correction runs the corrected thing only`() {
        val r = started { coEvery { rules.isNear(any()) } returns true }
        r.say("zamnij okno kierowcy")
        assertEquals("Zamknąć okno kierowcy?", r.controller.question.value?.text)
        coEvery { r.rules.isNear(any()) } returns false
        r.say("nie, pasażera")
        if (r.controller.question.value != null) r.say("tak")
        assertEquals("${r.spoken}", listOf("副驾打开0"), r.dispatched)
    }

    @Test fun `another clear command replaces the question`() {
        val r = started()
        r.say("łącz klimatyzację")
        r.say("zamknij wszystkie okna")
        r.say("tak")
        assertEquals(listOf("车窗关闭"), r.dispatched)
        assertNull(r.controller.question.value)
    }

    // --- its own voice ---

    @Test fun `its own voice is no command, the driver's answer right after it is`() {
        val r = started()
        r.say("ustaw temperaturę")
        r.echoOf("na ile stopni")
        assertEquals("the question is still open", "Na ile stopni?", r.controller.question.value?.text)
        assertTrue(r.actions.isEmpty())
        r.say("dwadzieścia trzy")
        assertEquals(listOf("设置温度23"), r.dispatched)
    }

    // --- off is never turned into on ---

    @Test fun `a misheard off right after on is never offered as on`() {
        val r = started(VoiceLanguage.UK)
        r.say("увімкни кондиціонер")
        r.say("вимкний кондиціонер")
        val offered = r.controller.question.value?.text
        assertFalse("$offered", offered.orEmpty().startsWith("Увімкнути"))
        assertEquals(1, r.dispatched.size)
    }

    @Test fun `cancel right after a command takes it back and never offers it again`() {
        for ((lang, w) in listOf(pl("otwórz okno kierowcy", "anuluj"), uk("відчини вікно водія", "скасуй"))) {
            val r = started(lang, windows)
            r.say(w[0])
            r.say(w[1])
            assertNull("$lang ${r.spoken}", r.controller.question.value)
            assertEquals("$lang: opened once, then closed", listOf("主驾打开100", "主驾打开0"), r.dispatched)
        }
    }
}
