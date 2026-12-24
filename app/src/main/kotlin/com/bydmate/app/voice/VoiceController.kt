package com.bydmate.app.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.agent.AgentResult
import com.bydmate.app.agent.AgentTools
import com.bydmate.app.agent.AgentTrace
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.AutomationEngine
import com.bydmate.app.R
import com.bydmate.app.diagnostics.Trace
import com.bydmate.app.diagnostics.TraceArea
import com.bydmate.app.ui.overlay.ListeningOverlay
import com.bydmate.app.util.AppStrings
import com.bydmate.app.voice.answers.CarReads
import com.bydmate.app.voice.answers.VehicleAnswers
import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.guess.Lessons
import com.bydmate.app.voice.guess.OfferMaker
import com.bydmate.app.voice.guess.OfferTurn
import com.bydmate.app.voice.guess.PhraseGuesser
import com.bydmate.app.voice.guess.ShippedGuesser
import com.bydmate.app.voice.run.DispatchRefusals
import com.bydmate.app.voice.run.LocalActions
import com.bydmate.app.voice.run.LocalClimate
import com.bydmate.app.voice.run.LocalGoals
import com.bydmate.app.voice.run.LocalRules
import com.bydmate.app.voice.run.LocalStartTexts
import com.bydmate.app.voice.run.LocalTexts
import com.bydmate.app.voice.run.VoicePlaces
import com.bydmate.app.voice.session.AfterReply
import com.bydmate.app.voice.session.AnswerReader
import com.bydmate.app.voice.session.CaptureGate
import com.bydmate.app.voice.session.CardLink
import com.bydmate.app.voice.session.CommandRunner
import com.bydmate.app.voice.session.CommandTools
import com.bydmate.app.voice.session.LastReply
import com.bydmate.app.voice.session.LocalReport
import com.bydmate.app.voice.session.MicTracker
import com.bydmate.app.voice.session.OwnSpeech
import com.bydmate.app.voice.session.PhraseResolver
import com.bydmate.app.voice.session.QuestionAsker
import com.bydmate.app.voice.session.QuestionDesk
import com.bydmate.app.voice.session.Reply
import com.bydmate.app.voice.session.Resolution
import com.bydmate.app.voice.session.Said
import com.bydmate.app.voice.session.SessionEvents
import com.bydmate.app.voice.session.SessionLabels
import com.bydmate.app.voice.session.SessionStop
import com.bydmate.app.voice.session.SessionTexts
import com.bydmate.app.voice.session.SpeechSource
import com.bydmate.app.voice.session.TurnHost
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@Suppress("LargeClass") // the whole voice session: capture marks, ASR events, routing, agent turns
class VoiceController @Inject @Suppress("LongParameterList") constructor( // Hilt-injected dependencies
    private val audioCapture: AudioCapture,
    private val actionDispatcher: ActionDispatcher,
    private val earcon: VoiceEarcon,
    private val gate: VoiceGate,
    private val automationEngine: AutomationEngine,
    private val automationResolver: VoiceAutomationResolver,
    private val agentOrchestrator: AgentOrchestrator,
    @ApplicationContext private val context: Context,
    private val ttsEngine: TtsEngine,
    private val journal: VoiceJournal,
    private val continuousAsr: ContinuousAsr,
    private val agentIdentity: () -> AgentIdentity,
    private val ttsModelManager: TtsModelManager,
    private val ruStressMarker: RuStressMarker,
    private val selectedTtsVoice: () -> TtsVoice,
    private val appStrings: AppStrings,
    private val echoFilter: SelfEchoFilter = SelfEchoFilter(),
    private val autoVoiceDuck: AutoVoiceDuck = AutoVoiceDuck.OFF,
) {
    // Method injection, like AgentTools.injectSplit: keeps every existing constructor call intact.
    // The offline «домой» and «открой навигатор» run the agent's own navigation code through it.
    private lateinit var agentTools: AgentTools

    @Inject
    internal fun injectAgentTools(tools: AgentTools) {
        agentTools = tools
    }

    // Method injection too; null in tests that do not care, so the session start just skips it.
    @Volatile private var voiceModelDownloads: VoiceModelDownloads? = null

    @Inject
    internal fun injectVoiceModelDownloads(downloads: VoiceModelDownloads) {
        voiceModelDownloads = downloads
    }

    @Volatile private var vehicleAnswers: VehicleAnswers? = null

    @Inject
    internal fun injectVehicleAnswers(answers: VehicleAnswers) {
        vehicleAnswers = answers
    }

    // What only the PL/UK conversation uses; null in tests that do not care.
    @Volatile private var knownNames: VoiceKnownNames? = null
    @Volatile private var places: VoicePlaces? = null
    @Volatile private var carReads: CarReads? = null

    @Inject
    internal fun injectLocalSources(names: VoiceKnownNames, savedPlaces: VoicePlaces, reads: CarReads) {
        knownNames = names
        places = savedPlaces
        carReads = reads
    }

    @Volatile private var aliasStore: VoiceAliasStore? = null

    @Inject
    internal fun injectAliasStore(store: VoiceAliasStore) {
        aliasStore = store
    }

    @Volatile private var voiceSamples: VoiceSamples? = null

    @Inject
    internal fun injectVoiceSamples(samples: VoiceSamples) {
        voiceSamples = samples
    }

    // Process-lifetime scope (@Singleton): intentionally never cancelled.
    private val scope = CoroutineScope(SupervisorJob())
    private val _state = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    // Continuous session indicator (Wave B), consumed by the listening-widget UI. Distinct from
    // [state], which flashes each utterance's terminal outcome and resets independently.
    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening.asStateFlow()

    private val micTracker = MicTracker()
    /** What the microphone really does. */
    val mic: StateFlow<MicStatus> = micTracker.status

    private val desk = QuestionDesk { clock() }
    /** The question waiting for the driver's answer, by voice or [answerByTouch]. */
    val question: StateFlow<VoiceQuestion?> = desk.question

    private val busy = AtomicBoolean(false)
    @Volatile private var sessionJob: Job? = null
    // Android 10 head units: the press is waiting for the ASR warm-up (startContinuousSessionWhenWarm).
    @Volatile private var warmupJob: Job? = null
    @Volatile private var routingJob: Job? = null
    @Volatile private var cancellableAskJob: Job? = null
    // Busy drops are Log.i-only by contract (no journal/earcon/state change), so tests have no
    // observable signal that the sequential collect consumed a dropped utterance; this counter
    // is that signal. @Volatile: written by the collect coroutine, read from the test thread.
    @Volatile private var droppedWhileBusy = 0

    /** The utterance being routed: when routing started (dispatch latency in the journal) and,
     *  once no local resolver claimed it, why it went to the agent. Routing is sequential (one
     *  routingJob at a time), so a single slot is enough. [heardId] is its trace event, the
     *  cause of everything the turn does. */
    private data class Turn(val startedAtMs: Long = 0L, val agentReason: String? = null, val heardId: Long = 0L)
    @Volatile private var turn = Turn()

    // Trace event of the running continuous session, and why it is being stopped.
    @Volatile private var sessionTraceId = 0L
    @Volatile private var stopReason: String? = null
    @Volatile private var closeReason = CloseReason.USER

    // The running session: where its turns run, how its frames are marked, what its events mean.
    private class Live(val scope: CoroutineScope, val capture: CaptureGate, val events: SessionEvents)
    @Volatile private var live: Live? = null

    // The phrase a session was started for (runPhrase): its first turn.
    private val firstPhrase = AtomicReference<String?>(null)

    /**
     * Returns true when any voice session is active: the continuous GigaAM session (sets both
     * _listening and busy for its whole duration), or the brief window the "model not ready"
     * branch of onPttPressed() holds busy while it journals and announces the failure.
     * Used by VoiceAutomationActions to gate speak/agent_query actions.
     */
    fun sessionActive(): Boolean = listening.value || busy.get()

    /** Test seams, same rationale as [lastSpeakingSeenMs]: deterministic await conditions
     *  instead of fixed sleeps, no public API surface added. */
    internal fun routingJobForTest(): Job? = routingJob
    internal fun droppedWhileBusyForTest(): Int = droppedWhileBusy
    internal fun warmupJobForTest(): Job? = warmupJob
    private val _routed = MutableStateFlow(0)
    /** Turns finished so far (a phrase or a touch, whatever came of it): set last, the next one is accepted by then. */
    internal val routedForTest: StateFlow<Int> = _routed.asStateFlow()
    // Hard-stop contract: orb press (stopContinuousSession) cancels routingJob immediately.
    // A vehicle-write unit that has already started runs to completion regardless — VehicleApiImpl
    // wraps composite (window fan-out, fridge preset) and seat (switch+level) write sequences in
    // withContext(NonCancellable), so a cancellation mid-sequence can never leave the car
    // half-commanded. processingUtterance lets one turn in at a time, a phrase or a touch: the
    // one that comes second is dropped.
    private val processingUtterance = AtomicBoolean(false)

    // PL/UK users only: the language of the utterance being routed (script of its letters), null
    // outside routeUtterance and for every other language, so TTS then keeps the settings language.
    @Volatile private var utteranceLanguage: VoiceLanguage? = null

    // The last thing said in this session, for a driver who did not catch it.
    @Volatile private var lastReply: LastReply? = null

    private val resolver = PhraseResolver(automationResolver, agentOrchestrator, { aliasStore }, { vehicleAnswers },
        { knownNames?.names?.value ?: KnownNames.NONE })
    private val host = Host()
    private val commandTools = CommandTools(context, gate, actionDispatcher, automationEngine, { agentTools }, VoiceOnlineActions(context))
    private val commandRunner = CommandRunner(host, commandTools, earcon) { transcript ->
        scope.launch { runCatching { agentOrchestrator.noteAction(transcript) } }
    }

    /** Guesses what a PL/UK phrase the rules do not know may have meant. */
    @Volatile internal var phraseGuesser: PhraseGuesser = ShippedGuesser()
    private val localTurn = localTurn()

    /** The PL/UK side of the session: understands, asks, carries out and tells, all on the device. */
    private fun localTurn(): LocalTurn {
        val actions = LocalActions(gate, actionDispatcher, DispatchRefusals(context))
        val runner = LocalRunner(commandTools, actions, LocalClimate(gate, actions) { carReads }, LocalGoals(actions, commandTools) { places },
            LocalRules(gate, automationEngine, automationResolver)) { vehicleAnswers }
        val asker = QuestionAsker(host, desk, gate, earcon) { agentIdentity().language }
        val report = LocalReport(host, earcon) { clock() }
        val lessons = Lessons({ aliasStore }) { clock() }
        val doer = LocalDoer(host, asker, report, LocalWork(runner, gate) { clock() }, lessons)
        return LocalTurn(host, resolver, desk, asker, OfferTurn(host, OfferMaker { phraseGuesser }, asker, report, doer, lessons), doer)
    }

    private fun replyLanguage(): VoiceLanguage = utteranceLanguage ?: agentIdentity().language
    private val stopRequested = AtomicBoolean(false)
    // Playback window of the continuous session: while our own TTS is audible and for
    // TTS_ECHO_GRACE_MS after it, the mic hears the agent's voice too, and the car has no working
    // echo cancellation. Frames captured in the window never reach the recognizer: the echo would
    // open a VAD segment, and a driver answering without a pause would be glued into it and lost
    // with it. Stamped two ways:
    // (1) at call time, right after ttsEngine.speak() returns true (announce()/agent answer) --
    // this is the floor, since we always know when we start our own TTS, and it also covers a
    // short utterance that starts AND ends entirely between two mic frames, which would otherwise
    // never be observed. speak() returning false (blank text, or engine not ready -- e.g. voice
    // not downloaded) means no audio was actually enqueued, so no stamp: a playback window for a
    // no-op would swallow the start of the user's next phrase for nothing.
    // (2) in the capture-time frame mark for every frame where ttsEngine.audible() reads
    // true, which extends the stamp across longer utterances (no collect()-based watcher --
    // collecting a StateFlow can conflate a fast true->false->true transition away, silently
    // missing a window; reading .value per frame always reflects that exact instant).
    // inPlaybackWindow() stays true for TTS_ECHO_GRACE_MS after this timestamp.
    // 0 outside a continuous session -- inPlaybackWindow() then always reports false, so the legacy
    // one-shot path (whose mic already closed before it speaks) is never affected.
    // internal (not private): lets tests await the exact moment either stamp fires as a
    // deterministic condition, instead of a fixed sleep -- no public API surface added.
    internal var lastSpeakingSeenMs: Long
        get() = ownSpeech.lastSeenMs
        set(value) {
            ownSpeech.lastSeenMs = value
        }
    private val ownSpeech = OwnSpeech()

    // Test seam: the clock of the playback window.
    internal var clock: () -> Long = System::currentTimeMillis

    // After a terminal state (Done/NotUnderstood/Blocked) the voice UI state auto-returns to Idle
    // so it never sticks (the "не распознал" red used to stay forever). Kept short so it
    // feels instant. resetGen invalidates a pending reset once a newer session owns the state
    // machine; the busy check stops a stale reset from firing mid-session.
    @Volatile private var resetJob: Job? = null
    private val resetGen = AtomicInteger(0)
    // Test seams — overridable so unit tests need not wait the full delay.
    internal var idleResetDelayMs: Long = IDLE_RESET_DELAY_MS
    internal var closingDelayMs: Long = CLOSING_DELAY_MS

    // Wave D2: the orb dialog block ("Ты: …" / "Агент: …") is cleared this long after the spoken
    // answer finishes (or after it is shown, if TTS is off). Overridable so unit tests need not wait
    // the full 6s -- mirrors idleResetDelayMs above.
    internal var dialogClearDelayMs: Long
        get() = afterReply.clearDelayMs
        set(value) {
            afterReply.clearDelayMs = value
        }

    // What follows a reply: the dialog block is put away and, when asked for, the session closes.
    private val afterReply = AfterReply(scope, ttsEngine, gate, { sessionJob }, ::stopContinuousSession) { clearDialogHook() }

    // Test seams — real impl shows/hides the assistant card for the whole continuous-session lifetime.
    internal var showListeningOverlay: suspend () -> Unit = { ListeningOverlay.show(context) }
    internal var hideListeningOverlay: () -> Unit = { ListeningOverlay.hide() }

    // Test seams — the running orb dialog block (Wave D2): the recognized user phrase ("Ты: …"),
    // the agent/command answer ("Агент: …"), and clearing both. All three are no-op-safe when the
    // orb is not shown (they only mutate state the dialog window observes). Mirror the overlay seams.
    internal var showHeardHook: (String) -> Unit = { text -> ListeningOverlay.showHeard(text) }
    internal var showAnswerHook: (String) -> Unit = { text -> ListeningOverlay.showAnswer(text) }
    internal var clearDialogHook: () -> Unit = { ListeningOverlay.clearDialog() }

    // Test seam: the overlay card renders the typed state; the hint is the "what can I say" line (PL/UK only).
    internal var statusHook: (VoiceUiState, String?) -> Unit = { s, hint -> ListeningOverlay.setStatus(s, hint) }

    // Test seams: the card outside a conversation, for an undo touched on the farewell card.
    internal var announceHook: suspend (String) -> Boolean = { ListeningOverlay.announce(context, it) }
    internal var endAnnouncementHook: () -> Unit = { ListeningOverlay.endAnnouncement() }

    // Test seam: with a dispatcher that holds the session coroutine back, a session can be ended before it began.
    internal var sessionDispatcher: CoroutineDispatcher = Dispatchers.Default

    internal var micHook: (MicStatus) -> Unit = { ListeningOverlay.setMic(it) }

    init {
        scope.launch { _state.collect { s -> runCatching { statusHook(s, overlayHint(s)) } } }
        scope.launch { mic.collect { m -> runCatching { micHook(m) } } }
        runCatching { ListeningOverlay.actions = CardLink(this) }
    }

    private fun overlayHint(s: VoiceUiState): String? {
        if (s !is VoiceUiState.NotUnderstood && s != VoiceUiState.Listening) return null
        val lang = runCatching { replyLanguage() }.getOrNull()?.takeIf { it.localOnly } ?: return null
        return if (s == VoiceUiState.Listening) SessionTexts.example(lang) else VoiceRefusalText.hint(lang)
    }

    /** Speak a short phrase for every session outcome (not only agent answers).
     *  Overlay text stays detailed; the spoken phrase is terse for the road. */
    private suspend fun announce(overlay: String, spoken: String, done: Boolean = false) {
        // Hard stop gate: never start a new announcement after the orb went off — the callers'
        // runCatching wrappers swallow the cancellation that would otherwise stop this path.
        // coroutineContext.isActive is the per-turn mark: a cancelled routing turn stays
        // cancelled even after a following session has reset the global stopRequested flag.
        if (stopRequested.get() || !currentCoroutineContext().isActive) return
        lastReply = LastReply(overlay, spoken, replyLanguage())
        var didSpeak = false
        if (gate.ttsEnabled()) {
            // Stamp at the moment we ourselves start TTS, not only from the mic filter's
            // per-frame read of ttsEngine.speaking: a short utterance that starts AND ends
            // entirely between two mic frames (see lastSpeakingSeenMs above) would otherwise
            // never get stamped at all, since speaking never reads true on any frame. Only
            // stamp when speak() actually enqueued playback -- see lastSpeakingSeenMs above.
            val identity = agentIdentity()
            val lang = replyLanguage()
            val phrase = if (lang == VoiceLanguage.RU) {
                identity.persona.spokenPhrase(spoken, gender = identity.gender)
            } else {
                lang.outcome(spoken) ?: spoken
            }
            if (runCatching { ttsEngine.speak(phrase, utteranceLanguage) }.getOrDefault(false)) {
                noteOwnSpeech(phrase)
                didSpeak = true
            }
        }
        // Orb dialog: mirror the detailed overlay text into the "Агент: …" row, then arm the clear.
        // Placed here so every announce() terminal (command outcomes + agent Disabled/Error) feeds the
        // orb; the agent Answer branch, which does not call announce(), does the same two calls itself.
        showAnswerHook(overlay)
        afterReply.clearDialog(overlay, didSpeak)
        if (done) afterReply.closeIfWanted(overlay, didSpeak)
    }

    /** Everything the agent hands to TTS: the echo filter's memory and the playback-window stamp
     *  (see [lastSpeakingSeenMs]). */
    private fun noteOwnSpeech(text: String) {
        echoFilter.noteSpoken(text)
        lastSpeakingSeenMs = clock()
    }

    /** Records one journal entry + matching logcat lines for a terminal voice-session outcome.
     *  The Chinese command string (if any) belongs only in [logMsg], never in the entry — its
     *  fields stay user-displayable for the debug journal screen. An entry with [asrMs] belongs
     *  to a routed utterance and gets its dispatch latency stamped here. */
    private fun record(entry: VoiceJournalEntry, logMsg: String) {
        val startedAt = turn.startedAtMs
        val e = if (entry.asrMs != null && startedAt > 0L) entry.copy(dispatchMs = entry.timestampMs - startedAt) else entry
        journal.add(e)
        Log.i(TAG, logLine(e))
        Log.i(TAG, logDetail(logMsg))
        Trace.event(TraceArea.VOICE, "result", "route" to e.route.code, "outcome" to e.outcome, "reason" to e.refusal,
            by = if (e.asrMs != null) turn.heardId else null)
    }

    /** Supertonic voices need a side-loaded dictionary for uppercase stress marking. This runs
     *  out-of-band so a missing network/dict never blocks recognition; [TtsModelManager] itself
     *  no-ops when the file is already present and fails soft when it cannot be fetched. */
    private fun ensureSupertonicStressDict() {
        val voice = runCatching { selectedTtsVoice() }.getOrDefault(TtsVoiceCatalog.byId(TtsModelManager.DEFAULT_VOICE_ID))
        if (voice.engine != TtsVoiceEngine.SUPERTONIC) return
        scope.launch {
            if (ttsModelManager.ensureStressDict(voice)) ruStressMarker.preload()
        }
    }

    /** PTT toggle (Wave B): no session running -> start one (continuous GigaAM session when the
     *  model is ready, whatever the app language), else report the missing model without starting
     *  a session (#87); a session already listening -> stop it immediately (barge-in stops TTS
     *  too). PL/UK: a press while the assistant speaks only silences it, so the driver can talk. */
    fun onPttPressed() {
        val ptt = Trace.event(TraceArea.USER, "ptt", "listening" to _listening.value)
        if (!gate.isEnabled()) {
            Trace.event(TraceArea.VOICE, "ptt-ignored", "reason" to "voice-off", by = ptt)
            return
        }
        // Android 10 head units: the warm-up job starts the session off the main thread. Until it
        // is done a press is dropped: the session may already be listening while its job is not
        // assigned yet, and a stop would miss it.
        if (warmupJob?.isActive == true) {
            Trace.event(TraceArea.VOICE, "ptt-ignored", "reason" to "warming", by = ptt)
            return
        }
        when {
            _listening.value ->
                if (agentIdentity().language.localOnly && isSpeaking()) interrupt() else stopContinuousSession(SessionStop.KEY)
            !continuousAsr.isReady() -> reportNotReady()
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED -> reportNoMic()
            continuousAsr.requiresWarmBeforeListening() && !continuousAsr.isWarm() -> startContinuousSessionWhenWarm(ptt)
            else -> startContinuousSession(ptt)
        }
    }

    private fun isSpeaking(): Boolean =
        mic.value.phase == MicPhase.SPEAKING || runCatching { ttsEngine.audible() }.getOrDefault(false)

    /** Silences the assistant; the session, if any, listens at once. An open question stays open. */
    fun interrupt() {
        // Otherwise the end of the speech would close the session the driver wants to talk to.
        afterReply.cancelClose()
        runCatching { ttsEngine.stop() }
    }

    /** Ends the conversation; without one, silences whatever is being said (an automation's message). */
    fun endByTouch() {
        val warming = warmupJob?.takeIf { it.isActive }
        when {
            _listening.value -> stopContinuousSession(SessionStop.TOUCH)
            warming != null -> {
                warming.cancel()
                abandonOpening(CloseReason.USER)
            }
            else -> {
                runCatching { ttsEngine.stop() }
                // The card that says why a session could not start.
                if (!busy.get() && _state.value is VoiceUiState.Blocked) abandonOpening(CloseReason.USER)
            }
        }
    }

    /** Takes back the last change, the way the spoken "cofnij" does. The card may still offer it when the
     *  conversation is over: then the result is only shown, and the microphone stays off. */
    fun undoByTouch() {
        val language = agentIdentity().language
        if (!language.localOnly) return
        val said = Said(LocalTexts.undoLabel(language), decodeMs = 0L, touched = true)
        val session = live
        if (session != null) {
            startTouchTurn(session, said.text) {
                desk.clear()
                beginTurn(said.text, language)
                localTurn.doer.undo(said)
            }
            return
        }
        scope.launch {
            val undo = runCatching { localTurn.doer.undoQuietly(said, language) }
                .onFailure { Log.w(TAG, "undo failed: ${it.message}") }
            val text = undo.getOrNull()
            if (text == null) {
                Trace.event(TraceArea.VOICE, "undo-ignored")
                return@launch
            }
            if (!runCatching { announceHook(text) }.getOrDefault(false)) return@launch
            delay(dialogClearDelayMs)
            endAnnouncementHook()
        }
    }

    /** Answers the question [questionId] with its option [index]; ignored when that question is gone
     *  or a phrase is being carried out. */
    fun answerByTouch(questionId: Long, index: Int) {
        val asked = desk.current?.takeIf { it.question.id == questionId } ?: return
        val reply = AnswerReader.touched(asked, index) ?: return
        val label = asked.question.options[index]
        startTouchTurn(live ?: return, label) {
            beginTurn(label, asked.language)
            localTurn.answer(asked, reply, Said(label, decodeMs = 0L, touched = true))
        }
    }

    /** Carries out [text] as if the driver had said it; without a session it starts one with it. */
    fun runPhrase(text: String) {
        val phrase = text.trim()
        if (phrase.isEmpty()) return
        if (_listening.value) {
            startPhrase(phrase)
            return
        }
        firstPhrase.set(phrase)
        onPttPressed()
        if (!_listening.value && warmupJob?.isActive != true) firstPhrase.set(null)
    }

    private fun startPhrase(phrase: String) {
        val session = live
        if (session == null) {
            // The session is just being set up: it takes the phrase itself.
            firstPhrase.set(phrase)
            return
        }
        startTouchTurn(session, phrase) {
            desk.clear()
            val language = agentIdentity().language
            beginTurn(phrase, detectLocalLanguage(phrase, language).takeIf { language.localOnly })
            val said = Said(phrase, decodeMs = 0L, touched = true)
            if (language.localOnly) localTurn.phrase(said, asked = null, inTime = false, Reply.Other) else resolveAndApply(said)
        }
    }

    /** ASR not ready (its files are missing, or the online setup is not finished): the card and a
     *  journal ERROR say why, long enough to be read. */
    private fun reportNotReady() {
        if (!busy.compareAndSet(false, true)) return
        // A prior continuous-session hard stop (stopContinuousSession()) leaves stopRequested
        // set; only startContinuousSession() used to clear it. Without this reset, announce()
        // below would silently suppress this branch's overlay+speech forever for a user who
        // can never start a continuous session again to reset the flag (I-1).
        stopRequested.set(false)
        val identity = agentIdentity()
        val offline = identity.language.offline
        val msg = appStrings.get(if (offline) R.string.voice_error_model_missing else R.string.voice_error_cloud_stt_missing)
        val spoken = spokenReason(identity.language, msg, LocalStartTexts::noSpeechFiles)
        takeOverCard()
        _state.value = VoiceUiState.Blocked(msg, needsSetup = offline)
        record(
            VoiceJournalEntry(transcript = "", route = VoiceJournalEntry.Route.REFUSED, detail = "",
                outcome = VoiceJournalEntry.Outcome.ERROR, reason = msg, refusal = VoiceRefusal.MODEL_MISSING),
            if (offline) "GigaAM model not ready" else "Cloud STT not ready"
        )
        busy.set(false)
        scheduleIdleReset(idleResetDelayMs, hideCard = true).start()
        scope.launch {
            runCatching { showListeningOverlay() }
            announce(msg, spoken)
        }
    }

    /** The driver has not allowed the microphone: the card says so and leads to the setup. */
    private fun reportNoMic() {
        stopRequested.set(false) // left over from the last session, it would silence announce()
        val language = agentIdentity().language
        val msg = appStrings.get(R.string.card_close_no_mic)
        showOpening()
        record(
            VoiceJournalEntry(transcript = "", route = VoiceJournalEntry.Route.REFUSED, detail = "",
                outcome = VoiceJournalEntry.Outcome.ERROR, reason = msg, refusal = VoiceRefusal.ASR_FAILED),
            "No microphone permission"
        )
        scope.launch {
            runCatching { showListeningOverlay() }
            abandonOpening(CloseReason.NO_MIC)
            announce(msg, spokenReason(language, msg, LocalStartTexts::noMic))
        }
    }

    /** [msg] is in the UI language, so only Russian speaks it verbatim. Polish and Ukrainian say the
     *  reason in their own words, other voice languages their terse failed phrase. */
    private fun spokenReason(language: VoiceLanguage, msg: String, local: (VoiceLanguage) -> String): String = when {
        language == VoiceLanguage.RU -> msg
        language.localOnly -> local(language)
        else -> language.failed
    }

    /** Android 10 head units (see [ContinuousAsr.requiresWarmBeforeListening]): the start cue and
     *  the mic wait until the recognizer and the VAD are built, or the driver's first words go
     *  to a mic that is not open yet. The card answers the press at once: not yet.
     *  A warm-up that could not finish still starts the session: its own build then either
     *  works or reports the failure the usual way. */
    private fun startContinuousSessionWhenWarm(cause: Long) {
        showOpening()
        warmupJob = scope.launch(Dispatchers.IO) {
            runCatching { showListeningOverlay() }
            val startedMs = System.currentTimeMillis()
            runCatching { continuousAsr.warmUp() }
            val waitedMs = System.currentTimeMillis() - startedMs
            val warm = continuousAsr.isWarm()
            Log.i(TAG, "warm-up before listening: ${waitedMs}ms warm=$warm")
            Trace.event(TraceArea.VOICE, "warm-wait", "ms" to waitedMs, "warm" to warm, by = cause)
            when {
                !isActive -> Unit   // endByTouch() has already put the card away
                gate.isEnabled() -> startContinuousSession(cause)
                else -> abandonOpening(phoneStop()?.reason ?: CloseReason.USER)
            }
        }
    }

    private fun showOpening() {
        takeOverCard()
        micTracker.opening()
        _state.value = VoiceUiState.Preparing
    }

    private fun abandonOpening(reason: CloseReason) {
        firstPhrase.set(null)
        closeCard(reason)
        scheduleIdleReset(closingDelayMs).start()
    }

    /** The microphone is off and the card says why. The hooks are called directly: the collectors
     *  could skip a state that is replaced soon, and the card has to know before it is hidden. */
    private fun closeCard(reason: CloseReason) {
        micTracker.close()
        val closing = VoiceUiState.Closing(reason)
        _state.value = closing
        runCatching { micHook(mic.value) }
        runCatching { statusHook(closing, null) }
        runCatching { hideListeningOverlay() }
    }

    /** A call or a projection that has started meanwhile; it takes the microphone and the screen. */
    private fun phoneStop(): SessionStop? = when (runCatching { gate.phoneSession() }.getOrNull()) {
        PhoneSession.CALL -> SessionStop.CALL
        PhoneSession.PROJECTION -> SessionStop.PROJECTION
        null -> null
    }

    /** Neither a projection nor, before Android 12, a call announces itself: a look every second. */
    private fun checkPhone(language: VoiceLanguage, tick: Int) {
        if (!language.localOnly || tick % PHONE_CHECK_TICKS != 0) return
        stopContinuousSession(phoneStop() ?: return)
    }

    /** Continuous PTT-toggled session (Wave B): one long-lived mic capture feeds VAD-segmented
     *  utterances into the shared NLU/agent router (routeUtterance), so a follow-up question from
     *  the agent keeps listening for free — the loop just collects again. Auto-stops after a
     *  while of silence, see [com.bydmate.app.voice.session.ListenWindow] (Wave P: no session cap). */
    private fun startContinuousSession(cause: Long) {
        val language = agentIdentity().language
        if (!busy.compareAndSet(false, true)) {
            Trace.event(TraceArea.VOICE, "ptt-ignored", "reason" to "busy", by = cause)
            return
        }
        val traceId = Trace.event(TraceArea.VOICE, "session-start", by = cause)
        sessionTraceId = traceId
        stopReason = null
        closeReason = CloseReason.USER
        ensureSupertonicStressDict()
        // A voice archive that moved on (TtsVoice.archiveRevision) is fetched out-of-band, like
        // the stress dictionary above: the old voice keeps speaking until the new one lands.
        voiceModelDownloads?.updateOutdatedTts()
        voiceModelDownloads?.updateLocalAsr()
        // Cancel any preview sample still queued or decoding before barge-in stops TTS.
        runCatching { voiceSamples?.stop() }
        // Barge-in: kill any ongoing TTS so it neither talks over the user nor bleeds into capture.
        runCatching { ttsEngine.stop() }
        lastSpeakingSeenMs = 0L
        processingUtterance.set(false)
        desk.clear()
        lastReply = null
        localTurn.sessionStarted()
        routingJob = null
        cancellableAskJob = null
        stopRequested.set(false)
        // Not "listening" yet: that, and the start cue, wait for the first captured frame.
        showOpening()
        _listening.value = true
        // Duck the music the instant the orb appears -- captureSession's own duck fires only after
        // the GigaAM recognizer is constructed (~1.3 s, field defect APK 337). duckMusic() is
        // idempotent (volume already at the duck target returns null), so the inner call becomes
        // a no-op and this early saved volume is the one restored at session teardown.
        // #353: first ask the firmware to duck the stock assistant's way (session coroutine
        // below); once a car is known not to take it, the duck stays right here.
        val askFirmwareDuck = autoVoiceDuck.mayApply()
        val syncDuck = if (askFirmwareDuck) null else runCatching { audioCapture.duckMusic() }.getOrNull()
        // Warm the model and online-voice connections while the driver is still speaking: a cold
        // turn otherwise pays DNS + TLS on both hosts inside the reply latency. PL/UK never go online.
        if (!language.localOnly) {
            runCatching { if (gate.ttsEnabled()) ttsEngine.prewarmNetwork() }
            scope.launch { runCatching { agentOrchestrator.prewarm() } }
        } else {
            scope.launch { runCatching { knownNames?.refresh() } }
            scope.launch(Dispatchers.IO) { phraseGuesser.prepare() }
        }
        val events = SessionEvents(language, micTracker, eventsHost)
        // ATOMIC: a session ended before its coroutine got a thread must still run the finally below,
        // or busy and listening would stay set for good. So nothing may stand before the try.
        @OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
        sessionJob = scope.launch(sessionDispatcher, CoroutineStart.ATOMIC) {
            var cardUp: Job? = null
            var duckLease: AutoVoiceDuck.Lease? = null
            var lastForwardedCapturedAtMs: Long? = null
            var speechStartedAtMs: Long? = null
            var ticks = 0
            try {
                ensureActive()
                if (stopRequested.get()) throw StopSession   // stopped before sessionJob was there to cancel
                val capture = CaptureGate(SpeechSource(ttsEngine, echoFilter, ownSpeech), micTracker, { clock() }) {
                    micOpened()
                    playStartCue()
                }
                val session = Live(this, capture, events)
                live = session
                // On its own: neither the duck nor the card may wait for the other.
                cardUp = launch { runCatching { showListeningOverlay() } }
                // Bounded by the duck's budget. Applied = STREAM_MUSIC is left alone (its volume is the
                // amp's); otherwise the duck runs the media duck as before and gives it back on deactivate.
                duckLease = if (askFirmwareDuck) {
                    runCatching { autoVoiceDuck.activate(audioCapture::duckMusic, audioCapture::restoreMusic) }.getOrNull()
                } else null
                firstPhrase.getAndSet(null)?.let { startPhrase(it) }
                // Wave P: no session cap; silence auto-stop below is the only auto-exit.
                val pcm = audioCapture.captureSession(maxMs = Long.MAX_VALUE) { samples -> capture.mark(samples) }
                    // Once a stop has been requested (see stopContinuousSession()) no further
                    // frames are forwarded to the recognizer, even while an in-flight utterance
                    // started before the stop is still being routed.
                    .filter { !stopRequested.get() }
                    .transform { frame ->
                        if (events.onFrame(frame.mark.gated, frame.pcm.size)) {
                            lastForwardedCapturedAtMs = frame.mark.capturedAtMs
                            emit(frame.pcm)
                        } else if (events.cutsSpeech) emit(ShortArray(0))   // ends speech our own voice cut in two
                    }
                continuousAsr.transcribe(pcm).collect { ev ->
                    if (events.on(ev)) {
                        noteStop(if (desk.current != null) SessionStop.NO_ANSWER else SessionStop.SILENCE)
                        throw StopSession
                    }
                    when (ev) {
                        is ContinuousAsrEvent.DecodeFailed -> reportDecodeFailed(ev.reason)
                        ContinuousAsrEvent.SpeechStart -> speechStartedAtMs = lastForwardedCapturedAtMs
                        is ContinuousAsrEvent.Utterance -> hearUtterance(session, Said(ev.text, events.decodeMs()),
                            Heard(lastForwardedCapturedAtMs, speechStartedAtMs ?: lastForwardedCapturedAtMs))
                        is ContinuousAsrEvent.SilenceTick -> checkPhone(language, ++ticks)
                        else -> Unit
                    }
                    // The next phrase may come without a SpeechStart (noise): it must not get the time of this one.
                    if (ev is ContinuousAsrEvent.Utterance || ev == ContinuousAsrEvent.NothingRecognized) speechStartedAtMs = null
                }
            } catch (e: StopSession) {
                // Expected silence auto-stop. Deferred PTT-stop after an in-flight utterance uses
                // session cancellation from the routing child so the session finally still runs.
                Log.i(TAG, "session over: $stopReason")
            } catch (t: Throwable) {
                // A real coroutine cancellation (e.g. stopContinuousSession() cancelling sessionJob
                // while idle) must propagate. Anything else is a genuine capture/ASR failure (e.g.
                // GigaAM's transcribe() throwing) -- unlike a single utterance's routing crash
                // (session stays open), this tears the whole session down.
                if (t is CancellationException) throw t
                reportSessionFailed(t)
            } finally {
                routingJob?.cancel()
                routingJob = null
                cancellableAskJob = null
                live = null
                firstPhrase.set(null)
                processingUtterance.set(false)
                desk.clear()
                runCatching { audioCapture.restoreMusic(syncDuck) }
                duckLease?.let { runCatching { autoVoiceDuck.deactivate(it) } }
                _listening.value = false
                // A card still on its way up would come after the hide and stay for good.
                withContext(NonCancellable) { cardUp?.cancelAndJoin() }
                closeCard(closeReason)
                // Distinct off-cue so the driver can tell session start and stop apart by ear.
                earcon.off()
                sessionJob = null
                // Before busy is released: a new session resets the reason.
                if (events.heardOnlyNoise && closeReason != CloseReason.ERROR) {
                    record(VoiceJournalEntry(transcript = "", route = VoiceJournalEntry.Route.REFUSED, detail = "",
                        outcome = VoiceJournalEntry.Outcome.NOT_UNDERSTOOD,
                        reason = SessionLabels.noPhrase(language), refusal = VoiceRefusal.NO_SEGMENT),
                        "Continuous session heard speech but no phrase: stop=${stopReason ?: "cancel"}")
                }
                Trace.event(TraceArea.VOICE, "session-stop", "reason" to (stopReason ?: "cancel"), by = traceId)
                // Before busy is released too: the reset of a session that starts right away is newer.
                val idleReset = scheduleIdleReset(closingDelayMs)
                busy.set(false)
                idleReset.start()
            }
        }
    }

    private val eventsHost = object : SessionEvents.Host {
        override val inTurn: Boolean get() = processingUtterance.get()
        override val asking: Boolean get() = desk.current != null
        override fun showWaiting() = this@VoiceController.showWaiting()
        override fun showRecognizing() {
            _state.value = VoiceUiState.Thinking
        }
    }

    /** What the session waits for now: the answer to the open question, or any phrase. */
    private fun showWaiting() {
        _state.value = desk.question.value?.let { VoiceUiState.Asking(it) } ?: VoiceUiState.Listening
    }

    /** Capture thread, first frame: the microphone works. Off that thread, a tone takes a while to set up. */
    private fun playStartCue() {
        scope.launch { if (!stopRequested.get()) earcon.start() }
    }

    private fun micOpened() {
        micTracker.open()
        _state.compareAndSet(VoiceUiState.Preparing, VoiceUiState.Listening)
    }

    private fun reportDecodeFailed(reason: String) {
        earcon.fail()
        Log.w(TAG, "Cloud STT decode failed: $reason")
        record(VoiceJournalEntry(transcript = "", route = VoiceJournalEntry.Route.REFUSED, detail = "",
            outcome = VoiceJournalEntry.Outcome.ERROR, reason = reason, refusal = VoiceRefusal.CLOUD_STT_FAILED),
            "Cloud STT decode failed: $reason")
    }

    private suspend fun reportSessionFailed(t: Throwable) {
        stopReason = "error:${t.javaClass.simpleName}"
        closeReason = CloseReason.ERROR
        Log.w(TAG, "Continuous session failed: ${t.message}")
        record(VoiceJournalEntry(transcript = "", route = VoiceJournalEntry.Route.REFUSED, detail = "",
            outcome = VoiceJournalEntry.Outcome.ERROR, reason = t.message, refusal = VoiceRefusal.ASR_FAILED),
            "Continuous session failed: ${t.message}")
        announceCrash(agentIdentity().language, t)
    }

    private suspend fun announceCrash(lang: VoiceLanguage, t: Throwable) {
        // The message of an exception is no text for a driver of the languages that never show it otherwise.
        val message = t.message?.takeIf { !lang.localOnly }
        val reason = message?.let { VoiceOverlayText.localizeKnownError(lang, it) } ?: VoiceOverlayText.internalError(lang)
        announce(VoiceOverlayText.error(lang, reason), "Ошибка")
    }

    private fun hearUtterance(session: Live, said: Said, heard: Heard) {
        if (!processingUtterance.compareAndSet(false, true)) {
            Log.i(TAG, busyDropLine(said.text))
            Trace.event(TraceArea.VOICE, "dropped", "reason" to "busy", by = turn.heardId)
            droppedWhileBusy++
            return
        }
        startTurn(session, said.text, said.decodeMs) { routeUtterance(said, heard) }
    }

    /** A touch goes the same way as a phrase, one at a time; it silences what is being said. */
    private fun startTouchTurn(session: Live, text: String, route: suspend () -> Unit) {
        if (stopRequested.get()) return
        if (!processingUtterance.compareAndSet(false, true)) {
            Trace.event(TraceArea.VOICE, "dropped", "reason" to "busy-touch", by = turn.heardId)
            return
        }
        interrupt()
        startTurn(session, text, 0L, route)
    }

    /** Runs one turn; the caller has already set [processingUtterance]. */
    private fun startTurn(session: Live, text: String, decodeMs: Long, route: suspend () -> Unit) {
        val job = session.scope.launch(start = CoroutineStart.LAZY) {
            micTracker.busy(true)
            try {
                route()
            } catch (t: Throwable) {
                // A single utterance's routing crashed. Only capture/ASR failures tear the session
                // down -- this one just gets journaled as an error, and the session keeps listening.
                if (t is CancellationException) throw t
                earcon.fail()
                _state.value = VoiceUiState.NotUnderstood(text)
                record(VoiceJournalEntry(transcript = text, route = VoiceJournalEntry.Route.REFUSED,
                    detail = withDecodeMs(text, decodeMs), outcome = VoiceJournalEntry.Outcome.ERROR,
                    reason = t.message, refusal = VoiceRefusal.INTERNAL_ERROR, asrMs = decodeMs),
                    "Continuous session utterance failed: decodeMs=$decodeMs ${t.message}")
                announceCrash(replyLanguage(), t)
            } finally {
                endTurn(session, text)
            }
        }
        routingJob = job
        job.start()
    }

    private fun endTurn(session: Live, text: String) {
        // A turn cancelled by a hard stop may end after its session: a newer one is not its business.
        if (live !== session) return
        // Nothing may go on showing "working" once the turn is over.
        val left = _state.value
        if (!stopRequested.get() && (left == VoiceUiState.Thinking || left is VoiceUiState.Working)) showWaiting()
        micTracker.busy(false)
        session.events.turnOver(restarts = text.isNotBlank())
        utteranceLanguage = null
        routingJob = null
        processingUtterance.set(false)
        _routed.update { it + 1 }
        if (stopRequested.get()) session.scope.coroutineContext[Job]?.cancel()
    }

    private fun noteStop(stop: SessionStop) {
        stopReason = stop.code
        closeReason = stop.reason
    }

    /** User contract: orb button is a hard OFF switch. Cancels everything immediately, regardless
     *  of whether an utterance is mid-routing. Order: (1) set stop flag FIRST so every
     *  continuation path (pcm filter, routing finally, ask callback) sees it before any job is
     *  cancelled; (2) stop TTS; (3) cancel ask job; (4) cancel routing job; (5) cancel session.
     *
     *  Vehicle-write safety: a single binder.transact() is a blocking native call that completes
     *  even when the coroutine is cancelled mid-call, but compound commands (seat switch→level,
     *  fridge mode→temp, composite sequences) issue several writes. VehicleApiImpl wraps one
     *  command's write unit in withContext(NonCancellable), so a started sequence always runs to
     *  completion and cancellation lands between commands; dispatch wrappers rethrow
     *  CancellationException so a cancelled turn is never announced as a failure. */
    private fun stopContinuousSession(stop: SessionStop) {
        noteStop(stop)
        stopRequested.set(true)   // (1) gate every continuation before cancelling anything
        runCatching { ttsEngine.stop() }
        desk.clear()
        // The half-streamed answer would otherwise flash again when the next session opens.
        runCatching { clearDialogHook() }
        Log.i(TAG, "stopContinuousSession: hard stop; askActive=${cancellableAskJob?.isActive} routingActive=${routingJob?.isActive}")
        cancellableAskJob?.cancel()  // (2) cancel pending agent ask / follow-up
        routingJob?.cancel()         // (3) cancel in-flight routing (NLU dispatch or agent path)
        sessionJob?.cancel()         // (4) full teardown; routing finally also cancels session
                                     //     via stopRequested, but we do it here too so idle-
                                     //     session stops are instant and not deferred to finally
    }

    /** A call came in: ends a running session without speech. */
    fun endSessionForCall() {
        if (sessionActive()) stopContinuousSession(SessionStop.CALL)
    }

    private fun journalAskHardStop(transcript: String, decodeMs: Long) {
        record(VoiceJournalEntry(transcript = transcript, route = VoiceJournalEntry.Route.AGENT,
            detail = withDecodeMs(transcript, decodeMs), outcome = VoiceJournalEntry.Outcome.ERROR,
            refusal = VoiceRefusal.HARD_STOP, asrMs = decodeMs), "Agent ask cancelled: hard stop")
    }

    /** When the phrase was captured: its last frame, and the first one of its speech. */
    private class Heard(val capturedAtMs: Long?, val startedAtMs: Long?)

    /** The turn of [text] starts: the card shows it as "You: ..." (clearing any prior answer) and a
     *  pending clear is off, so a fresh turn keeps the block visible. */
    private fun beginTurn(text: String, language: VoiceLanguage?) {
        turn = Turn(startedAtMs = System.currentTimeMillis())
        utteranceLanguage = language
        showTurn(text)
    }

    private fun showTurn(text: String) {
        showHeardHook(text)
        afterReply.keepDialog()
    }

    /** Routes one spoken phrase: our own voice is dropped, anything else is resolved and carried out.
     *  decodeMs is also logged for RTF measurement on the car, and threaded into the VoiceJournal
     *  detail for each utterance. */
    private suspend fun routeUtterance(said: Said, heard: Heard) {
        Log.i(TAG, "Continuous session utterance: decodeMs=${said.decodeMs}")
        val identity = agentIdentity()
        val command = AgentNameMatcher.stripLeadingName(said.text, identity.name)
        if (identity.language.localOnly) return routeLocally(said, command, identity.language, heard)
        beginTurn(said.text, language = null)
        // A leading agent name means the driver is addressing the agent, so that is not self-echo. The
        // age is taken here, at the check: a late start of this turn must not age the phrase.
        val captureAgeMs = heard.capturedAtMs?.let(::ageOf) ?: 0L
        if (said.text == command && echoFilter.isEcho(said.text, captureAgeMs)) return dropAsEcho(said)
        afterReply.keepSessionOpen()
        resolveAndApply(Said(command, said.decodeMs))
    }

    /** PL/UK: a reply to the open question answers it. The card keeps what it showed until the phrase
     *  is known not to be our own voice. */
    private suspend fun routeLocally(said: Said, command: String, settings: VoiceLanguage, heard: Heard) {
        turn = Turn(startedAtMs = System.currentTimeMillis())
        utteranceLanguage = detectLocalLanguage(command, settings)
        val asked = desk.waiting(settings, lastSpeakingSeenMs)
        // Begun after the question was spoken: earlier speech is no answer, even when it ended later.
        val inTime = asked != null && heard.startedAtMs != null && heard.startedAtMs >= maxOf(asked.atMs, lastSpeakingSeenMs)
        val reply = if (asked != null && inTime) AnswerReader.read(asked, command) else Reply.Other
        // The words of an answer are often words of the question: they are its echo only right after it.
        val window = if (reply == Reply.Other) SelfEchoFilter.TAIL_START_MS else SelfEchoFilter.ANSWER_TAIL_START_MS
        val mayBeEcho = said.text == command && heard.startedAtMs != null
        if (mayBeEcho && echoFilter.isTail(said.text, ageOf(heard.startedAtMs), window)) return dropAsEcho(said)
        showTurn(said.text)
        afterReply.keepSessionOpen()
        localTurn.phrase(Said(command, said.decodeMs), asked, inTime, reply)
    }

    private fun ageOf(atMs: Long): Long = (clock() - atMs).coerceAtLeast(0L)

    /** Echo filter: a silent drop (no earcon, no spoken "Не понял"; the card goes back to waiting):
     *  speaking that phrase would itself be noteSpoken'd and risk being echo-caught again, looping the
     *  agent's own voice. */
    private fun dropAsEcho(said: Said) {
        heard(said.decodeMs, "echo")
        record(said.entry(VoiceJournalEntry.Route.REFUSED, VoiceJournalEntry.Outcome.NOT_UNDERSTOOD)
            .copy(reason = SessionLabels.echo(replyLanguage()), refusal = VoiceRefusal.ECHO),
            "Echo filtered: transcript=\"${said.text}\"")
    }

    /** Every language but Polish and Ukrainian: the built-in commands, then the agent. */
    private suspend fun resolveAndApply(said: Said) {
        val res = resolver.resolve(said.text, replyLanguage())
        heard(said.decodeMs, res.route, (res as? Resolution.None)?.reason)
        _state.value = VoiceUiState.Thinking
        if (res is Resolution.None) turn = turn.copy(agentReason = res.reason) else _state.value = VoiceUiState.Working(said.text)
        val carriedOut = when (res) {
            is Resolution.Do -> commandRunner.run(res.result, said)
            is Resolution.Answer -> true.also { commandRunner.answer(res, said) }
            is Resolution.Auto -> true.also { commandRunner.fireAutomation(res.match, said) }
            is Resolution.Ask, is Resolution.None -> false
        }
        if (!carriedOut) agentFallback(said.text, said.decodeMs)
    }

    /** What the classes that carry out the turns see of this session. */
    private inner class Host : TurnHost {
        override val language: VoiceLanguage get() = replyLanguage()
        override val lastReply: LastReply? get() = this@VoiceController.lastReply
        override fun replyIn(language: VoiceLanguage) {
            utteranceLanguage = language
        }
        override fun show(state: VoiceUiState) {
            _state.value = state
        }
        override fun showWaiting() = this@VoiceController.showWaiting()
        override fun heard(decodeMs: Long, route: String, why: String?) = this@VoiceController.heard(decodeMs, route, why)
        override fun record(entry: VoiceJournalEntry, logMsg: String) = this@VoiceController.record(entry, logMsg)
        override suspend fun announce(overlay: String, spoken: String, done: Boolean) = this@VoiceController.announce(overlay, spoken, done)
        override fun end(stop: SessionStop) = stopContinuousSession(stop)
        override fun endAfterReply(stop: SessionStop) = afterReply.close(stop, waitForSpeech = true)
    }

    /** Trace event of the phrase: where it went (never what was said); the cause of the turn. */
    private fun heard(decodeMs: Long, route: String, why: String? = null) {
        val id = Trace.event(TraceArea.VOICE, "heard", "route" to route, "why" to why, "asr_ms" to decodeMs,
            by = sessionTraceId)
        turn = turn.copy(heardId = id)
    }

    /** Appends the continuous-session decode latency to a journal detail string. */
    private fun withDecodeMs(text: String, decodeMs: Long): String =
        "$text decodeMs=$decodeMs"

    /** The voice UI state's fall-back to Idle after a terminal state. Cancels any prior pending
     *  reset; the generation token + busy check guarantee a newer session's state is never
     *  clobbered (a reset only fires if its generation is still current and no session is active).
     *  [hideCard]: the card goes away with it. The caller starts the returned job. */
    private fun scheduleIdleReset(delayMs: Long, hideCard: Boolean = false): Job {
        val gen = takeOverCard()
        return scope.launch(start = CoroutineStart.LAZY) {
            delay(delayMs)
            synchronized(resetGen) {
                if (resetGen.get() == gen && !busy.get()) {
                    if (hideCard) runCatching { hideListeningOverlay() }
                    _state.value = VoiceUiState.Idle
                }
            }
        }.also { resetJob = it }
    }

    /** The state and the card now belong to the caller: a reset still waiting must not touch them. */
    private fun takeOverCard(): Int = synchronized(resetGen) {
        resetJob?.cancel()
        resetGen.incrementAndGet()
    }

    /** A phrase with no words is no question, and PL/UK never reach the cloud agent, whatever led here:
     *  both end in a local refusal. True when [transcript] was refused here. */
    private suspend fun refuseWithoutAgent(transcript: String, decodeMs: Long): Boolean {
        val lang = replyLanguage()
        if (transcript.isNotBlank() && !lang.localOnly) return false
        earcon.fail()
        _state.value = VoiceUiState.NotUnderstood(transcript.trim())
        val refusal = if (transcript.isBlank()) VoiceRefusal.ASR_EMPTY else VoiceRefusal.UNRECOGNIZED
        record(Said(transcript, decodeMs).entry(VoiceJournalEntry.Route.REFUSED, VoiceJournalEntry.Outcome.NOT_UNDERSTOOD)
            .copy(refusal = refusal), "Agent skipped: blank transcript")
        announce(VoiceOverlayText.notUnderstoodBlank(lang), "Не понял")
        return true
    }

    /** LLM-agent fallback for FINAL transcripts no local resolver matched. A disabled or
     *  unconfigured-off agent degrades to the pre-agent NotUnderstood behaviour. The agent's
     *  own tools re-check every dispatcher safety gate — nothing here bypasses them. */
    private suspend fun agentFallback(transcript: String, decodeMs: Long) {
        // Why no local resolver took the phrase: the agent entries below carry it.
        val why = turn.agentReason ?: VoiceRefusal.UNRECOGNIZED
        if (refuseWithoutAgent(transcript, decodeMs)) return
        _state.value = VoiceUiState.Working(transcript)
        val queue = if (gate.ttsEnabled()) runCatching { ttsEngine.startQueue() }.getOrNull() else null
        val streamed = StringBuilder()
        var queuedAny = false
        // Whether the filler alone reached the TTS queue. Audible, but not an answer sentence:
        // must not suppress the earcon+legacy-speak fallback below (queuedAny gates that), or the
        // driver hears only the filler when the real answer fails to enqueue. Still counts toward
        // "something was said aloud" for the dialog dwell timer (didSpeak below).
        var fillerQueued = false
        var r: AgentResult? = null
        coroutineScope {
            // LAZY so the body cannot run before askJob is assigned: the callback below gates
            // on askJob.isCancelled — a PER-TURN cancellation mark. The global stopRequested
            // flag alone is not enough: a following session (continuous or legacy) resets it,
            // which would un-mute late callbacks from this already-hard-stopped turn.
            lateinit var askJob: Job
            askJob = launch(Trace.causedBy(turn.heardId), start = CoroutineStart.LAZY) {
                r = agentOrchestrator.ask(
                    transcript,
                    // The filler is speech only: queued for TTS, never shown in the orb's answer
                    // row. With TTS off (no queue) there is no filler at all.
                    onFiller = queue?.let { q ->
                        { phrase ->
                            // Same hard stop gate as the sentence callback below.
                            if (!stopRequested.get() && !askJob.isCancelled &&
                                runCatching { q.enqueue(phrase, utteranceLanguage) }.getOrDefault(false)
                            ) {
                                noteOwnSpeech(phrase)
                                fillerQueued = true
                            }
                        }
                    },
                ) { sentence ->
                    // Hard stop gate: the SSE loop can emit one more sentence between the ask
                    // job's cancellation and its next suspension point; this callback is
                    // non-suspend, so it must check for itself (the TTS queue is already
                    // superseded by tts.stop(), but the orb dialog repaint is not).
                    if (stopRequested.get() || askJob.isCancelled) return@ask
                    if (queue != null && runCatching { queue.enqueue(sentence, utteranceLanguage) }.getOrDefault(false)) {
                        noteOwnSpeech(sentence)
                        queuedAny = true
                    }
                    if (streamed.isNotEmpty()) streamed.append(' ')
                    streamed.append(sentence)
                    showAnswerHook(streamed.toString())
                }
            }
            cancellableAskJob = askJob
            askJob.start()
            try {
                askJob.join()
            } catch (e: CancellationException) {
                // The hard stop cancels this routing turn together with the ask, so join() throws
                // here; the stop itself already dropped the half answer from the dialog.
                if (stopRequested.get()) journalAskHardStop(transcript, decodeMs)
                throw e
            } finally {
                cancellableAskJob = null
            }
        }
        runCatching { queue?.finish() }
        // Null only when the ask was cancelled, which only the hard stop does: when the ask ended
        // before this turn saw its own cancellation, join() returned normally.
        val result = r ?: run {
            if (stopRequested.get()) journalAskHardStop(transcript, decodeMs)
            return
        }
        // Hard stop gate: if the orb went off between ask.join() returning and this point,
        // the answer must not resurrect state, TTS, or the orb dialog (the path below has
        // no suspension point that would deliver the cancellation).
        if (stopRequested.get()) {
            record(VoiceJournalEntry(transcript = transcript, route = VoiceJournalEntry.Route.AGENT,
                detail = withDecodeMs(transcript, decodeMs), outcome = VoiceJournalEntry.Outcome.ERROR,
                refusal = VoiceRefusal.HARD_STOP, asrMs = decodeMs), "Agent answer suppressed: hard stop")
            return
        }
        when (result) {
            is AgentResult.Answer -> {
                // Gated on queuedAny (an actual successful enqueue), not "sentences arrived": the
                // queue can fail to start or to enqueue (TTS toggle on but voice model not ready /
                // native exception), and that turn must still fall through to the legacy
                // earcon+speak below instead of going completely silent. When queuedAny is true,
                // the reply was already spoken sentence-by-sentence via the queue above -- the
                // earcon and a second full-text speak() would be noise on top of live audio.
                if (!queuedAny) earcon.ok()
                _state.value = VoiceUiState.AgentAnswer(result.text)
                // Tool outcomes make the turn auditable from the journal screen: the
                // driver sees WHICH tools ran and whether each succeeded (no emoji — DiLink).
                val toolsNote = if (result.tools.isEmpty()) "" else
                    " [${SessionLabels.tools(replyLanguage())}: " + result.tools.joinToString(", ") { "${it.name}:${if (it.ok) "ok" else "err"}" } + "]"
                record(VoiceJournalEntry(transcript = transcript, route = VoiceJournalEntry.Route.AGENT,
                    detail = withDecodeMs(result.text + toolsNote, decodeMs), outcome = VoiceJournalEntry.Outcome.OK,
                    tools = result.tools, answer = result.text, refusal = why, asrMs = decodeMs),
                    "Agent answered: transcript=\"$transcript\" tools=${result.tools.size}")
                var didSpeak = queuedAny || fillerQueued
                if (!queuedAny && gate.ttsEnabled()) {
                    // See announce() for why this is stamped at call time, not only per-frame,
                    // and only when speak() actually enqueued playback.
                    if (runCatching { ttsEngine.speak(result.text, utteranceLanguage) }.getOrDefault(false)) {
                        noteOwnSpeech(result.text)
                        didSpeak = true
                    }
                }
                // Orb dialog: this branch does not go through announce(), so feed the orb here.
                showAnswerHook(result.text)
                afterReply.clearDialog(result.text, didSpeak)
                // Wave P: a successful play_music closes the whole session after the reply -- the orb's
                // presence ducks the very music the agent just started. end_conversation is the driver
                // asking the agent to close; any other final answer (not a question, no failed tool:
                // the driver will rephrase) closes only with the close-after-command toggle on. Gated
                // on sessionJob so the legacy single-shot path (which has no session to close) is
                // untouched.
                val reply = queue.takeIf { queuedAny }
                if (sessionJob != null) when {
                    result.tools.any { it.name == "play_music" && it.ok } ->
                        afterReply.close(SessionStop.PLAY_MUSIC, waitForSpeech = true, reply = reply)
                    result.tools.any { it.name == "end_conversation" && it.ok } ->
                        afterReply.close(SessionStop.ASKED_TO, waitForSpeech = didSpeak,
                            dwellMs = afterReply.readingMs(result.text, spoken = false), reply = reply)
                    !VoiceText.isQuestion(result.text) && result.tools.all { it.ok } ->
                        afterReply.closeIfWanted(result.text, didSpeak, reply)
                }
            }
            AgentResult.Disabled -> {
                earcon.fail(); _state.value = VoiceUiState.NotUnderstood(transcript)
                record(VoiceJournalEntry(transcript = transcript, route = VoiceJournalEntry.Route.REFUSED,
                    detail = withDecodeMs(transcript, decodeMs), outcome = VoiceJournalEntry.Outcome.NOT_UNDERSTOOD,
                    refusal = why, asrMs = decodeMs), "Agent disabled: transcript=\"$transcript\"")
                val lang = replyLanguage()
                announce(VoiceOverlayText.notUnderstood(lang, transcript), "Не понял")
            }
            is AgentResult.Error -> {
                val lang = replyLanguage()
                val reason = VoiceOverlayText.localizeKnownError(lang, result.message)
                earcon.fail(); _state.value = VoiceUiState.Blocked(reason)
                record(VoiceJournalEntry(transcript = transcript, route = VoiceJournalEntry.Route.AGENT,
                    detail = withDecodeMs(result.message, decodeMs), outcome = VoiceJournalEntry.Outcome.ERROR,
                    reason = result.message, refusal = why, asrMs = decodeMs),
                    "Agent error: ${result.message} transcript=\"$transcript\"")
                announce(VoiceOverlayText.refused(lang, transcript, reason), "Не получилось")
            }
        }
    }

    companion object {
        private const val TAG = "VoiceController"

        // Longest value one logcat summary field may carry (an automation name, an utterance).
        private const val LOG_FIELD_CHARS = 200

        /** The one-line logcat summary of a journal entry: every value flattened to one line,
         *  quotes escaped and capped, so a name with a newline or a quote cannot break it. */
        internal fun logLine(e: VoiceJournalEntry): String {
            fun v(s: String?) = s?.let { AgentTrace.clip(VoiceJournalDump.oneLine(it), LOG_FIELD_CHARS) } ?: "-"
            return "heard=\"${v(e.transcript)}\" route=${e.route.code} cmd=${v(e.command)} reason=${v(e.refusal)}"
        }

        /** The free-form detail line next to [logLine]: it may quote the transcript or an
         *  automation name, so it is flattened and capped the same way. */
        internal fun logDetail(msg: String): String =
            AgentTrace.clip(VoiceJournalDump.oneLine(msg), LOG_DETAIL_CHARS)

        private const val LOG_DETAIL_CHARS = 500

        /** An utterance heard while another one is routed: its transcript is capped like any detail. */
        internal fun busyDropLine(transcript: String): String = logDetail("Utterance dropped while busy: $transcript")

        // How long the reason stays on the card when a session cannot start: time to read it.
        private const val IDLE_RESET_DELAY_MS = 4_000L

        // Every how many silence ticks (100 ms each) a call or a projection is looked for.
        private const val PHONE_CHECK_TICKS = 10

        // How long "the conversation is over" stays the state after a session.
        private const val CLOSING_DELAY_MS = 1_600L

        /** Pure so it is unit-testable without a real clock/session: whether the mic currently
         *  hears our own playback -- either TTS is audible right now, or we're still inside the
         *  post-speech grace window. */
        internal fun inPlaybackWindow(nowMs: Long, windowEndMs: Long, audible: Boolean): Boolean =
            audible || nowMs < windowEndMs
    }
}

/** Capture-thread mark attached to each mic frame: whether playback gated it and when it was read. */
internal data class FrameMark(val gated: Boolean, val capturedAtMs: Long)

/** Control-flow signal to auto-stop the continuous session on prolonged silence. A
 *  CancellationException so it tears down the collect chain (mic, VAD, recognizer) cleanly. */
private object StopSession : CancellationException("voice-session-silence-timeout")
