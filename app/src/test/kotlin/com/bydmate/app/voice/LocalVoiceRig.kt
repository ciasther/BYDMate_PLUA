package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.agent.AgentResult
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.AutomationEngine
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.TripEntity
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.util.appStringsOver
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
    val echoFilter: SelfEchoFilter = SelfEchoFilter(),
) {
    private class FakeAsr : ContinuousAsr {
        val events = MutableSharedFlow<ContinuousAsrEvent>(extraBufferCapacity = 16)
        val framesRead = AtomicInteger(0)
        override fun isReady(): Boolean = true
        override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = channelFlow {
            launch { pcm.collect { framesRead.incrementAndGet() } }
            events.collect { send(it) }
        }
    }

    /** What the mocked dispatcher answers to every action. */
    @Volatile var dispatchResult: DispatchResult = DispatchResult(true)

    /** Runs inside every dispatch, before it answers: a test holds the action here to look at the state meanwhile. */
    @Volatile var dispatchGate: () -> Unit = {}

    /** Every state the overlay card was handed, with its hint, in order. */
    val statuses: MutableList<Pair<VoiceUiState, String?>> = CopyOnWriteArrayList()

    @Volatile var lastTrip: TripEntity? = null
    @Volatile var lastTripFailure: Throwable? = null

    private val asr = FakeAsr()
    val frames = MutableSharedFlow<ShortArray>(extraBufferCapacity = 16)
    val journal = VoiceJournal()
    val spoken: MutableList<Pair<String, VoiceLanguage?>> = CopyOnWriteArrayList()
    val actions: MutableList<ActionDef> = CopyOnWriteArrayList()
    val earcon = mockk<VoiceEarcon>(relaxed = true)
    val agent = mockk<AgentOrchestrator>(relaxed = true)
    val audioCapture = mockk<AudioCapture>(relaxed = true)
    val now = AtomicLong(START_MS)
    private val overlayUpdates = AtomicInteger(0)
    val controller: VoiceController

    /** The vehicle commands dispatched, in order (media, music and map actions have an empty command). */
    val dispatched: List<String> get() = actions.map { it.command }.filter { it.isNotEmpty() }

    /** What the speaker is physically playing: read by the controller on every captured frame. */
    @Volatile var audibleNow: Boolean = false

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
            every { ttsEnabled() } returns true
            every { closeAfterCommand() } returns false
        }
        audioCapture.stubFrames(frames)
        val resolver = mockk<VoiceAutomationResolver>()
        coEvery { resolver.match(any()) } returns null
        coEvery { resolver.isNear(any()) } returns false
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
        coEvery { dispatcher.dispatch(any<ActionDef>(), any()) } answers {
            actions += firstArg<ActionDef>()
            dispatchGate()
            dispatchResult
        }
        controller = VoiceController(
            audioCapture, dispatcher, earcon, gate,
            mockk<AutomationEngine>(relaxed = true), resolver, agent, ctx, tts, journal, asr,
            agentIdentity = { AgentIdentity("", AgentPersona.NAVIGATOR, language = this.language) },
            ttsModelManager = mockk(relaxed = true),
            ruStressMarker = RuStressMarker { null },
            selectedTtsVoice = { TtsVoiceCatalog.byId("dmitri") },
            appStrings = appStringsOver(ctx),
            echoFilter = echoFilter,
        )
        controller.clock = { now.get() }
        controller.statusHook = { state, hint -> statuses += state to hint }
        controller.showListeningOverlay = { }
        controller.hideListeningOverlay = { }
        controller.updateListeningOverlay = { overlayUpdates.incrementAndGet() }
        controller.dialogClearDelayMs = 50L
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
    private fun hear(capturedAtMs: Long, earlier: Boolean) {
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

    /** One utterance recorded [AFTER_VOICE_MS] past now (or at [capturedAtMs]), returned once its routing is over. */
    fun say(text: String, capturedAtMs: Long = now.get() + AFTER_VOICE_MS, earlier: Boolean = false) {
        hear(capturedAtMs, earlier)
        val before = overlayUpdates.get()
        asr.events.tryEmit(ContinuousAsrEvent.Utterance(text))
        awaitTrue { overlayUpdates.get() >= before + 2 }
    }

    fun endSessionBySilence() {
        asr.events.tryEmit(ContinuousAsrEvent.SilenceTick(30_000L))
        awaitTrue { !controller.sessionActive() }
    }

    fun assertAskedAgent(text: String) = coVerify(exactly = 1) { agent.ask(text, any(), any()) }

    companion object {
        const val START_MS = 1_000_000L
        const val AFTER_VOICE_MS = 250L
        const val CLEANUP_MS = 2_000L
    }
}
