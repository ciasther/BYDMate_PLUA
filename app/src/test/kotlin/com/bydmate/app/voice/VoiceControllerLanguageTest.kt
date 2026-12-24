package com.bydmate.app.voice

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.agent.AgentResult
import com.bydmate.app.agent.AgentTools
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.AutomationEngine
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.automation.VoiceFireResult
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.util.appStringsOver
import com.bydmate.app.voice.answers.VehicleAnswers
import com.bydmate.app.voice.guess.NoGuesses
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

/**
 * Language routing in [VoiceController]: English parses offline commands and answers read
 * questions in English; online-only languages bypass offline parsing and fall back to the agent.
 */
class VoiceControllerLanguageTest {

    private class FakeContinuousAsr : ContinuousAsr {
        val events = MutableSharedFlow<ContinuousAsrEvent>(extraBufferCapacity = 16)
        override fun isReady(): Boolean = true
        override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = events
    }

    @Suppress("LongParameterList") // test rig: one field per collaborator the cases inspect
    private class Rig(
        val controller: VoiceController,
        val asr: FakeContinuousAsr,
        val agent: AgentOrchestrator,
        val dispatcher: ActionDispatcher,
        val tts: TtsEngine,
        val journal: VoiceJournal,
        val context: Context,
        val resolver: VoiceAutomationResolver,
        val engine: AutomationEngine,
        val spoken: MutableList<Pair<String, VoiceLanguage?>>,
    ) {
        val shown = AtomicReference<String?>(null)
    }

    private val rigs = CopyOnWriteArrayList<Rig>()

    @After fun closeSessions() {
        rigs.filter { it.controller.sessionActive() }.forEach { it.controller.onPttPressed() }
        rigs.forEach { r ->
            val deadline = System.currentTimeMillis() + 2_000L
            while (r.controller.sessionActive() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        }
        rigs.clear()
    }

    private fun awaitTrue(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        fail("condition not met within ${timeoutMs}ms")
    }

    private fun rig(
        snapshot: DiParsData?,
        language: VoiceLanguage = VoiceLanguage.RU,
        rangeKm: Double? = null,
        agentResult: AgentResult = AgentResult.Disabled,
        agentName: String = "",
    ): Rig {
        val gate = mockk<VoiceGate> {
            every { isEnabled() } returns true
            every { vehicleSnapshot() } returns snapshot
            every { snapshotAgeMs() } returns 1_000L
            every { rangeKm() } returns rangeKm
            every { ttsEnabled() } returns true
        }
        val audioCapture = mockk<AudioCapture>(relaxed = true)
        every { audioCapture.captureSession(any(), any<(ShortArray) -> Any?>()) } returns flow { }
        val resolver = mockk<VoiceAutomationResolver>()
        coEvery { resolver.match(any()) } returns null
        coEvery { resolver.isNear(any()) } returns false
        coEvery { resolver.named(any()) } returns emptyList()
        val agent = mockk<AgentOrchestrator>(relaxed = true)
        coEvery { agent.ask(any(), any(), any()) } returns agentResult
        coEvery { agent.expectsFollowUp() } returns false
        val ctx = mockk<Context>(relaxed = true)
        val spoken = CopyOnWriteArrayList<Pair<String, VoiceLanguage?>>()
        val tts = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns MutableStateFlow(false)
            every { speak(any(), any()) } answers {
                spoken += firstArg<String>() to secondArg<VoiceLanguage?>()
                true
            }
        }
        val dispatcher = mockk<ActionDispatcher>(relaxed = true)
        coEvery { dispatcher.dispatch(any<ActionDef>(), any()) } returns DispatchResult(true)
        val asr = FakeContinuousAsr()
        val journal = VoiceJournal()
        val engine = mockk<AutomationEngine>(relaxed = true)
        val controller = VoiceController(
            audioCapture, dispatcher, mockk(relaxed = true), gate,
            engine, resolver, agent, ctx, tts, journal, asr,
            agentIdentity = { AgentIdentity(agentName, AgentPersona.NAVIGATOR, language = language) },
            ttsModelManager = mockk(relaxed = true),
            ruStressMarker = RuStressMarker { null },
            selectedTtsVoice = { TtsVoiceCatalog.byId("dmitri") },
            appStrings = appStringsOver(ctx),
        )
        controller.injectVehicleAnswers(VehicleAnswers(gate, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true)))
        controller.phraseGuesser = NoGuesses // what is offered has tests of its own
        return Rig(controller, asr, agent, dispatcher, tts, journal, ctx, resolver, engine, spoken).also { r ->
            rigs += r
            controller.showAnswerHook = { r.shown.set(it) }
        }
    }

    private fun Rig.say(text: String): VoiceJournalEntry {
        controller.onPttPressed()
        awaitTrue { controller.listening.value }
        awaitTrue { asr.events.subscriptionCount.value >= 1 }
        asr.events.tryEmit(ContinuousAsrEvent.Utterance(text))
        awaitTrue { journal.entries.value.isNotEmpty() }
        return journal.entries.value.first()
    }

    @Test fun `english identity dispatches offline command without agent`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.EN)
        val entry = r.say("close the sunroof")

        assertEquals(VoiceJournalEntry.Route.NLU, entry.route)
        assertEquals(VoiceJournalEntry.Outcome.OK, entry.outcome)
        coVerify(exactly = 1) { r.dispatcher.dispatch(match { it.command == "天窗打开0" }, any()) }
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    @Test fun `english identity answers read question in english without agent`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.EN)
        val entry = r.say("what is the battery charge")

        assertEquals(VoiceJournalEntry.Route.NLU, entry.route)
        assertEquals(VoiceJournalEntry.Outcome.OK, entry.outcome)
        assertEquals("ask:soc", entry.command)
        assertEquals("The battery is at 72 percent.", entry.answer)
        awaitTrue { r.shown.get() == "The battery is at 72 percent." }
        verify { r.tts.speak("The battery is at 72 percent.") }
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
        coVerify(exactly = 0) { r.dispatcher.dispatch(any<ActionDef>(), any()) }
    }

    @Test fun `online only language sends russian phrase to agent without dispatching`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.DE, agentResult = AgentResult.Answer("Verstanden."))
        val entry = r.say("закрой люк")

        assertEquals(VoiceJournalEntry.Route.AGENT, entry.route)
        assertEquals(VoiceRefusal.UNRECOGNIZED, entry.refusal)
        coVerify(exactly = 0) { r.dispatcher.dispatch(any<ActionDef>(), any()) }
        coVerify(exactly = 1) { r.agent.ask("закрой люк", any(), any()) }
    }

    private fun navRig(language: VoiceLanguage, navigatorInstalled: Boolean): Pair<Rig, AgentTools> {
        val r = rig(diParsData(soc = 72), language = language)
        val pm = mockk<PackageManager>(relaxed = true)
        every { r.context.packageManager } returns pm
        every { pm.getLaunchIntentForPackage("ru.yandex.yandexnavi") } returns
            if (navigatorInstalled) mockk<Intent>() else null
        val agentTools = mockk<AgentTools>(relaxed = true)
        every { agentTools.chosenNavigatorPackages() } returns listOf("ru.yandex.yandexnavi")
        r.controller.injectAgentTools(agentTools)
        return r to agentTools
    }

    @Test fun `english open the navigator with no navigator installed speaks EN failed`() {
        val (r, _) = navRig(VoiceLanguage.EN, navigatorInstalled = false)
        r.say("open the navigator")
        awaitTrue { r.shown.get() != null }
        verify(exactly = 1) { r.tts.speak(VoiceLanguage.EN.failed) }
    }

    @Test fun `russian open the navigator with no navigator installed speaks Russian message`() {
        val (r, _) = navRig(VoiceLanguage.RU, navigatorInstalled = false)
        r.say("открой навигатор")
        awaitTrue { r.shown.get() != null }
        verify(exactly = 1) { r.tts.speak("Навигатор не установлен") }
    }

    @Test fun `english route home with address missing speaks EN failed`() {
        val (r, agentTools) = navRig(VoiceLanguage.EN, navigatorInstalled = true)
        coEvery { agentTools.routeHomeWork("home", false) } returns AgentTools.HomeWorkRoute(
            error = "адрес не найден",
            viaPlace = false,
            placeName = "Дом",
            json = """{"error":"адрес не найден"}""",
            addressMissing = true,
        )
        r.say("route home")
        awaitTrue { r.shown.get() != null }
        verify(exactly = 1) { r.tts.speak(VoiceLanguage.EN.failed) }
    }

    @Test fun `russian route home with address missing speaks Russian message`() {
        val (r, agentTools) = navRig(VoiceLanguage.RU, navigatorInstalled = true)
        coEvery { agentTools.routeHomeWork("home", false) } returns AgentTools.HomeWorkRoute(
            error = "адрес не найден",
            viaPlace = false,
            placeName = "Дом",
            json = """{"error":"адрес не найден"}""",
            addressMissing = true,
        )
        r.say("маршрут домой")
        awaitTrue { r.shown.get() != null }
        verify(exactly = 1) {
            r.tts.speak("Адрес «Дом» не найден. Добавь Место «Дом» в BYDMate или сохрани точку «Дом» в навигаторе")
        }
    }

    @Test fun `english offline command done shows English overlay without Russian prefix`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.EN)
        r.say("close the sunroof")
        awaitTrue { r.shown.get() == VoiceOverlayText.done(VoiceLanguage.EN, "close the sunroof") }
    }

    @Test fun `spanish offline command done and question answer show Spanish overlay`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.ES)
        r.say("cierra el techo")
        awaitTrue { r.shown.get() == VoiceOverlayText.done(VoiceLanguage.ES, "cierra el techo") }

        val q = rig(diParsData(soc = 72), language = VoiceLanguage.ES)
        q.say("cuál es la carga")
        awaitTrue { q.shown.get() == "La batería está al 72 por ciento." }
    }

    @Test fun `english open navigator missing shows localized overlay without Cyrillic`() {
        val (r, _) = navRig(VoiceLanguage.EN, navigatorInstalled = false)
        r.say("open the navigator")
        awaitTrue {
            r.shown.get() == VoiceOverlayText.refused(
                VoiceLanguage.EN,
                "open the navigator",
                VoiceOverlayText.noNavigator(VoiceLanguage.EN),
            )
        }
    }

    @Test fun `german agent not configured error shows German overlay without Russian text`() {
        val r = rig(
            diParsData(soc = 72),
            language = VoiceLanguage.DE,
            agentResult = AgentResult.Error(AgentOrchestrator.NOT_CONFIGURED_TEXT),
        )
        r.say("hallo")
        awaitTrue {
            r.shown.get() == VoiceOverlayText.refused(
                VoiceLanguage.DE,
                "hallo",
                VoiceOverlayText.agentNotConfigured(VoiceLanguage.DE),
            )
        }
    }

    @Test fun `spanish route home address missing uses localized Casa name without Cyrillic`() {
        val (r, agentTools) = navRig(VoiceLanguage.ES, navigatorInstalled = true)
        coEvery { agentTools.routeHomeWork("home", false) } returns AgentTools.HomeWorkRoute(
            error = "адрес не найден",
            viaPlace = false,
            placeName = "Дом",
            json = """{"error":"адрес не найден"}""",
            addressMissing = true,
        )
        val phrase = "ruta a casa"
        r.say(phrase)
        awaitTrue {
            r.shown.get() == VoiceOverlayText.refused(
                VoiceLanguage.ES,
                phrase,
                VoiceOverlayText.addressNotFound(VoiceLanguage.ES, "Casa"),
            )
        }
        assertFalse(Regex("[\\u0400-\\u04FF]").containsMatchIn(r.shown.get().orEmpty()))
    }

    @Test fun `english relative temp with unknown acTemp journals and shows an English overlay`() {
        val r = rig(diParsData(acTemp = null), language = VoiceLanguage.EN)
        val entry = r.say("warmer")

        assertEquals(VoiceOverlayText.tempUnknown(VoiceLanguage.EN), entry.reason)
        awaitTrue {
            r.shown.get() == VoiceOverlayText.refused(
                VoiceLanguage.EN,
                "warmer",
                VoiceOverlayText.tempUnknown(VoiceLanguage.EN),
            )
        }
    }

    // --- PL/UK: the language of one utterance is its script, not the setting ---

    private fun Rig.start() {
        controller.onPttPressed()
        awaitTrue { controller.listening.value }
        awaitTrue { asr.events.subscriptionCount.value >= 1 }
    }

    /** One utterance of the running session, returned once its turn is over. */
    private fun Rig.next(text: String) {
        val before = controller.routedForTest.value
        asr.events.tryEmit(ContinuousAsrEvent.Utterance(text))
        awaitTrue { controller.routedForTest.value > before }
    }

    /** Answers by touch: a spoken reply counts only with a frame captured after the question, and this rig has none. */
    private fun Rig.answerNow(text: String) = controller.question.value!!.let { q ->
        val before = controller.routedForTest.value
        controller.answerByTouch(q.id, q.options.indexOfFirst { it.equals(text, ignoreCase = true) })
        awaitTrue { controller.routedForTest.value > before }
    }

    private fun Rig.sayDone(text: String) {
        start()
        next(text)
    }

    private fun Rig.noDispatch() = coVerify(exactly = 0) { dispatcher.dispatch(any<ActionDef>(), any()) }

    @Test fun `PL setting with a Ukrainian question answers in Ukrainian and speaks it as UK`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.PL)
        r.sayDone("який заряд батареї")

        val entry = r.journal.entries.value.first()
        assertEquals("ask:soc", entry.command)
        assertEquals("Заряд батареї 72 відсотки.", entry.answer)
        assertEquals(listOf("Заряд батареї 72 відсотки." to VoiceLanguage.UK), r.spoken.toList())
        assertEquals("Заряд батареї 72 відсотки.", r.shown.get())
        r.noDispatch()
    }

    @Test fun `UK setting with a Polish question answers in Polish and speaks it as PL`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.UK)
        r.sayDone("ile mam procent baterii")

        assertEquals("Poziom naładowania baterii to 72 procent.", r.journal.entries.value.first().answer)
        assertEquals(listOf("Poziom naładowania baterii to 72 procent." to VoiceLanguage.PL), r.spoken.toList())
    }

    @Test fun `a Ukrainian sentence written in Latin letters runs no command and gets no answer`() {
        for (setting in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val r = rig(diParsData(soc = 72), language = setting)
            r.sayDone("yakyi zaryad batareyi")
            r.next("uvimkny kondytsioner")

            assertTrue(setting.name, r.journal.entries.value.none { it.answer != null || it.route == VoiceJournalEntry.Route.NLU })
            assertTrue(setting.name, r.spoken.none { it.second == VoiceLanguage.UK })
            r.noDispatch()
        }
    }

    @Test fun `the Latin assistant name is dropped before the script is judged`() {
        val name = "Aleksandrowiczkowalski"
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.PL, agentName = name)
        r.sayDone("$name який заряд батареї")

        assertEquals("Заряд батареї 72 відсотки.", r.journal.entries.value.first().answer)
        assertEquals(listOf("Заряд батареї 72 відсотки." to VoiceLanguage.UK), r.spoken.toList())
    }

    @Test fun `the language of the previous utterance does not leak into the next one`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.PL)
        r.sayDone("який заряд батареї")
        r.controller.onPttPressed()
        awaitTrue { !r.controller.sessionActive() }
        r.sayDone("123")

        assertEquals(VoiceLanguage.UK to VoiceLanguage.PL, r.spoken.first().second to r.spoken.last().second)
        val hint = VoiceRefusalText.hint(VoiceLanguage.PL)
        assertEquals("${VoiceLanguage.PL.notUnderstood}. $hint", r.spoken.last().first)
        assertEquals(r.spoken.last().first, r.shown.get())
    }

    @Test fun `RU EN and ES with a typo get no fuzzy match, no suggestion and no language override`() {
        for ((language, typo) in listOf(
            VoiceLanguage.RU to "закрой люкк",
            VoiceLanguage.EN to "close the sunrooof",
            VoiceLanguage.ES to "cierra el techoo",
        )) {
            val r = rig(diParsData(soc = 72), language = language)
            r.sayDone(typo)

            assertTrue(language.name, r.spoken.isNotEmpty() && r.spoken.all { it.second == null })
            assertTrue(language.name, r.spoken.none { it.first.contains("chodziło") || it.first.contains("увазі") })
            r.noDispatch()
            coVerify(exactly = 1) { r.agent.ask(typo, any(), any()) }
            coVerify(exactly = 0) { r.resolver.isNear(any()) }
        }
    }

    // --- PL/UK: an ASR slip in a safe command still runs it ---

    @Test fun `a misheard climate command runs through the controller and is spoken in the utterance language`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.PL)
        r.sayDone("włącz kimatyzację")

        coVerify(exactly = 1) { r.dispatcher.dispatch(match { it.command == "自动空调" }, any()) }
        assertEquals(CommandSpeech.doing(ParseResult.Command(listOf("自动空调")), VoiceLanguage.PL) to VoiceLanguage.PL, r.spoken.last())
        coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
    }

    @Test fun `a misheard Ukrainian temperature command is asked about and sets 22 degrees after yes`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.UK)
        r.sayDone("Встановить температуру на 22 градуси")
        r.noDispatch()
        assertEquals("Встановити 22 градуси?", r.controller.question.value?.text)
        r.answerNow("так")

        coVerify(exactly = 1) { r.dispatcher.dispatch(match { it.command == "设置温度22" }, any()) }
        assertEquals(VoiceLanguage.UK, r.spoken.last().second)
    }

    @Test fun `a misheard protected verb runs nothing`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.UK)
        r.sayDone("Вимкний кондиціонер")

        r.noDispatch()
    }

    @Test fun `a phrase near a user automation is asked about first while the exact phrase still fires it`() {
        val r = rig(diParsData(soc = 72), language = VoiceLanguage.PL)
        coEvery { r.resolver.isNear("włącz kimatyzację") } returns true
        coEvery { r.resolver.match("włącz klimatyzację") } returns VoiceAutomationMatch(7L, "garaż")
        coEvery { r.engine.fireVoiceRule(7L, any()) } returns VoiceFireResult.Fired

        r.sayDone("włącz kimatyzację")
        r.noDispatch()
        assertTrue(r.controller.question.value != null && r.spoken.last().first.endsWith("?"))
        coVerify(exactly = 0) { r.engine.fireVoiceRule(any(), any()) }

        r.next("włącz klimatyzację")
        coVerify(exactly = 1) { r.engine.fireVoiceRule(7L, any()) }
        r.noDispatch()
    }
}
