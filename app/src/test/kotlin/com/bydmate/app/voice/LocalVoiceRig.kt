package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.agent.AgentResult
import com.bydmate.app.agent.AgentTools
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.AutomationEngine
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.PlaceEntity
import com.bydmate.app.data.local.entity.TripEntity
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.data.repository.PlaceRepository
import com.bydmate.app.util.appStringsOver
import com.bydmate.app.voice.answers.CarReads
import com.bydmate.app.voice.answers.SeatLevels
import com.bydmate.app.voice.answers.VehicleAnswers
import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.guess.NoGuesses
import com.bydmate.app.voice.run.VoicePlaces
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import org.junit.Assert.fail
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

internal fun awaitTrue(timeoutMs: Long = 10_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        if (condition()) return
        Thread.sleep(20)
    }
    fail("condition not met within ${timeoutMs}ms")
}

/**
 * One [VoiceController] over fakes for the local PL/UK tests: records what it said, dispatched and
 * how often it played an earcon. [say] pushes one utterance and returns once its routing is over.
 */
internal class LocalVoiceRig(
    @Volatile var language: VoiceLanguage,
    @Volatile var gateEnabled: Boolean = true,
    @Volatile var phoneSession: PhoneSession? = null,
    @Volatile var snapshot: DiParsData? = diParsData(speed = 0, acTemp = 22),
    val ctx: Context = mockk<Context>(relaxed = true),
    echoFilter: SelfEchoFilter? = null,
) {
    private class FakeAsr : ContinuousAsr {
        val events = MutableSharedFlow<ContinuousAsrEvent>(extraBufferCapacity = 16)
        val framesRead = AtomicInteger(0)
        val cuts = AtomicInteger(0)
        @Volatile var ready = true
        @Volatile var engine: ContinuousAsr? = null
        override fun isReady(): Boolean = ready
        override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = engine?.transcribe(pcm) ?: channelFlow {
            launch { pcm.collect { (if (it.isEmpty()) cuts else framesRead).incrementAndGet() } }
            events.collect { send(it) }
        }
    }

    /** What the mocked dispatcher answers to every action. */
    @Volatile var dispatchResult: DispatchResult = DispatchResult(true)

    /** The same by action and car data, for the tests where the answer depends on them. */
    @Volatile var answerTo: (ActionDef, DiParsData?) -> DispatchResult = { _, _ -> dispatchResult }

    /** Whether an app is open on a screen of the car; null when that cannot be read. */
    @Volatile var isOpen: (String) -> Boolean? = { false }

    /** The speed every action was sent with. */
    val speeds: MutableList<Int?> = CopyOnWriteArrayList()

    /** The setting that ends the conversation after one command. */
    @Volatile var closeAfterCommand: Boolean = false

    /** The setting of the spoken replies. */
    @Volatile var voiceOn: Boolean = true

    /** How many times that setting was asked for: once for every reply that may end the conversation. */
    val closeChecks = AtomicInteger(0)

    /** Runs inside every dispatch, before it answers: a test holds the action here to look at the state meanwhile. */
    @Volatile var dispatchGate: suspend () -> Unit = {}

    /** Every state the overlay card was handed, with its hint, in order. */
    val statuses: MutableList<Pair<VoiceUiState, String?>> = CopyOnWriteArrayList()

    @Volatile var lastTrip: TripEntity? = null
    @Volatile var lastTripFailure: Throwable? = null

    /** What the driver called his places, automations and applications. */
    val names = MutableStateFlow(KnownNames.NONE)
    val places: MutableList<PlaceEntity> = CopyOnWriteArrayList()
    @Volatile var gpsFix: AgentTools.GpsFix? = AgentTools.GpsFix(52.1, 21.0, ageMs = 1_000L, live = true)

    /** Every state of the microphone the card was handed, in order. */
    val mics: MutableList<MicStatus> = CopyOnWriteArrayList()
    /** What was put on the card outside a conversation. */
    val announced: MutableList<String> = CopyOnWriteArrayList()

    private val asr = FakeAsr()
    val frames = MutableSharedFlow<ShortArray>(extraBufferCapacity = 16)
    val journal = VoiceJournal()
    val spoken: MutableList<Pair<String, VoiceLanguage?>> = CopyOnWriteArrayList()
    val actions: MutableList<ActionDef> = CopyOnWriteArrayList()
    val earcon = mockk<VoiceEarcon>(relaxed = true)
    val agent = mockk<AgentOrchestrator>(relaxed = true)
    val audioCapture = mockk<AudioCapture>(relaxed = true)
    val rules = mockk<VoiceAutomationResolver>()
    val engine = mockk<AutomationEngine>(relaxed = true)
    val tools = mockk<AgentTools>(relaxed = true)
    val car = mockk<CarReads>(relaxed = true)
    val now = AtomicLong(START_MS)
    /** The echo filter runs on the clock of the rig unless a test brings its own. */
    val echo: SelfEchoFilter = echoFilter ?: SelfEchoFilter { now.get() }
    val controller: VoiceController

    /** The vehicle commands dispatched, in order (media, music and map actions have an empty command). */
    val dispatched: List<String> get() = actions.map { it.command }.filter { it.isNotEmpty() }

    /** What the speaker is physically playing: read by the controller on every captured frame. */
    @Volatile var audibleNow: Boolean = false

    /** Whether the speech files are there. */
    var asrReady: Boolean
        get() = asr.ready
        set(value) { asr.ready = value }

    /** A real recognizer in place of the events the test sends itself; for the next session. */
    fun listenWith(engine: ContinuousAsr) {
        asr.engine = engine
    }

    /** How many empty frames, which end a speech, reached the recognizer. */
    val cuts: Int get() = asr.cuts.get()

    val eventSubscribers: Int get() = asr.events.subscriptionCount.value

    init {
        val gate = mockk<VoiceGate> {
            every { isEnabled() } answers { gateEnabled }
            every { masterEnabled() } returns true
            every { phoneSession() } answers { phoneSession }
            every { vehicleSnapshot() } answers { snapshot }
            every { snapshotAgeMs() } returns 1_000L
            coEvery { lastTrip() } answers { lastTripFailure?.let { throw it }; lastTrip }
            every { rangeKm() } returns null
            every { ttsEnabled() } answers { voiceOn }
            every { closeAfterCommand() } answers { closeChecks.incrementAndGet(); closeAfterCommand }
        }
        audioCapture.stubFrames(frames)
        coEvery { rules.match(any()) } returns null
        coEvery { rules.isNear(any()) } returns false
        coEvery { rules.named(any()) } returns emptyList()
        // As on most cars: the snapshot itself knows the seats.
        coEvery { car.seats(any()) } answers {
            firstArg<DiParsData>().let { SeatLevels(it.seatHeatDriver, it.seatVentDriver, it.seatHeatPassenger, it.seatVentPassenger) }
        }
        coEvery { agent.ask(any(), any(), any()) } returns AgentResult.Disabled
        coEvery { agent.expectsFollowUp() } returns false
        val tts = mockk<TtsEngine>(relaxed = true) {
            every { speaking } returns MutableStateFlow(false)
            every { audible() } answers { audibleNow }
            every { speak(any(), any()) } answers {
                spoken += firstArg<String>() to secondArg<VoiceLanguage?>()
                true
            }
        }
        val dispatcher = mockk<ActionDispatcher>(relaxed = true)
        coEvery { dispatcher.dispatch(any<ActionDef>(), any()) } coAnswers {
            actions += firstArg<ActionDef>()
            speeds += secondArg<DiParsData?>()?.speed
            dispatchGate()
            answerTo(firstArg(), secondArg())
        }
        coEvery { dispatcher.isAppRunning(any()) } answers { isOpen(firstArg()) }
        controller = VoiceController(
            audioCapture, dispatcher, earcon, gate,
            engine, rules, agent, ctx, tts, journal, asr,
            agentIdentity = { AgentIdentity("", AgentPersona.NAVIGATOR, language = this.language) },
            ttsModelManager = mockk(relaxed = true),
            ruStressMarker = RuStressMarker { null },
            selectedTtsVoice = { TtsVoiceCatalog.byId("dmitri") },
            appStrings = appStringsOver(ctx),
            echoFilter = echo,
        )
        // The rules alone, unless a test is about what is offered instead of "I do not understand".
        controller.phraseGuesser = NoGuesses
        injectSources(gate)
        controller.clock = { now.get() }
        controller.statusHook = { state, hint -> statuses += state to hint }
        controller.micHook = { mics += it }
        controller.showListeningOverlay = { }
        controller.hideListeningOverlay = { }
        controller.announceHook = { announced.add(it) }
        controller.endAnnouncementHook = { }
        controller.dialogClearDelayMs = 50L
    }

    private fun injectSources(gate: VoiceGate) {
        val repository = mockk<PlaceRepository> {
            coEvery { getAllSnapshot() } answers { places.toList() }
            coEvery { insert(any()) } answers { places += firstArg<PlaceEntity>().copy(id = places.size + 1L); places.size.toLong() }
            coEvery { update(any()) } answers { places.replaceAll { if (it.id == firstArg<PlaceEntity>().id) firstArg() else it } }
        }
        every { tools.gpsFixProvider } returns { gpsFix }
        coEvery { tools.routeToPlace(any(), any()) } returns null
        controller.injectAgentTools(tools)
        controller.injectVehicleAnswers(VehicleAnswers(gate, mockk(relaxed = true), car, mockk(relaxed = true)))
        controller.injectLocalSources(mockk(relaxed = true) { every { names } returns this@LocalVoiceRig.names }, VoicePlaces(repository, tools), car)
    }

    fun start() {
        controller.onPttPressed()
        awaitTrue { controller.listening.value }
        awaitTrue { asr.events.subscriptionCount.value >= 1 }
        awaitTrue { frames.subscriptionCount.value >= 1 }
    }

    fun stop() {
        if (controller.sessionActive()) controller.onPttPressed()
        awaitTrue(CLEANUP_MS) { !controller.sessionActive() }
    }

    /** One mic frame stamped [capturedAtMs]; [earlier] reads it through an open playback window so it counts as older than the agent's voice. */
    fun hear(capturedAtMs: Long, earlier: Boolean = false) {
        val seen = asr.framesRead.get()
        val restoreNow = now.get()
        val restoreSpeaking = controller.lastSpeakingSeenMs
        now.set(capturedAtMs)
        if (earlier) controller.lastSpeakingSeenMs = 0L
        try {
            frames.tryEmit(ShortArray(1))
            awaitTrue { asr.framesRead.get() > seen }
        } finally {
            controller.lastSpeakingSeenMs = restoreSpeaking
            now.set(restoreNow)
        }
    }

    /** Two frames, one with the agent audible and one silent right after: the echo filter sees the playback end now. */
    fun endPlayback() {
        val start = now.get()
        audibleNow = true
        now.set(start + 10L)
        frames.tryEmit(ShortArray(1))
        awaitTrue { controller.lastSpeakingSeenMs == start + 10L }
        audibleNow = false
        now.set(start + 20L)
        frames.tryEmit(ShortArray(1))
        now.set(start)
        hear(start + 400L, false)
    }

    /** The tail of the assistant's own voice, heard right after it fell silent and recognized a second later. */
    fun echoOf(text: String) {
        endPlayback()
        now.addAndGet(1_000L)
        event(ContinuousAsrEvent.SpeechStart)
        awaitTrue { controller.mic.value.phase == MicPhase.HEARING }
        say(text)
    }

    /** One utterance recorded [AFTER_VOICE_MS] past now (or at [capturedAtMs]; null: no new frame, the time of the last one counts), returned once its turn is over. */
    fun say(text: String, capturedAtMs: Long? = now.get() + AFTER_VOICE_MS, earlier: Boolean = false) {
        capturedAtMs?.let { hear(it, earlier) }
        turn { event(ContinuousAsrEvent.Utterance(text)) }
    }

    /** Runs [start] and returns once the turn it began is over, or the conversation it was said in: one that
     *  ends the conversation may be cut off with it and is then never counted. */
    fun turn(start: () -> Unit) {
        val before = controller.routedForTest.value
        val talking = controller.sessionActive()
        start()
        awaitTrue { controller.routedForTest.value > before || (talking && !controller.sessionActive()) }
    }

    fun event(event: ContinuousAsrEvent) {
        asr.events.tryEmit(event)
    }

    fun endSessionBySilence() {
        event(ContinuousAsrEvent.SilenceTick(30_000L))
        awaitTrue { !controller.sessionActive() }
    }

    fun assertAskedAgent(text: String) = coVerify(exactly = 1) { agent.ask(text, any(), any()) }

    companion object {
        const val START_MS = 1_000_000L
        const val AFTER_VOICE_MS = 250L
        const val CLEANUP_MS = 2_000L
    }
}
