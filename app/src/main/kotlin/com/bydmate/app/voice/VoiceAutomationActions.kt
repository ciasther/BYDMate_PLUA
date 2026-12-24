package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.R
import com.bydmate.app.agent.AgentOrchestrator
import com.bydmate.app.agent.AgentResult
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.automation.SpeechPlaceholders
import com.bydmate.app.data.automation.SpeechReadings
import com.bydmate.app.ui.overlay.ListeningOverlay
import com.bydmate.app.util.AppStrings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Voice actions fired by automations ("speak" / "agent_query" kinds). Lives ABOVE both the
 * voice stack and the dispatcher: ActionDispatcher reaches it via dagger.Lazy, because a plain
 * edge would close the DI cycle ActionDispatcher -> here -> AgentOrchestrator -> AgentTools ->
 * ActionDispatcher. Owns what the voice session normally owns: orb lifecycle (announce() alone
 * never shows the orb), music ducking (TtsEngine plays raw, no audio focus), and busy
 * arbitration: a live voice session always wins and the automation request is dropped with a
 * journaled reason; two automation utterances take turns, the later one waits for the earlier
 * up to [QUEUE_WAIT_MS] and is dropped after that.
 */
@Singleton
class VoiceAutomationActions @Inject @Suppress("LongParameterList") constructor( // Hilt-injected dependencies
    private val ttsEngine: TtsEngine,
    private val audioCapture: AudioCapture,
    private val gate: VoiceGate,
    private val agentOrchestrator: dagger.Lazy<AgentOrchestrator>,
    private val voiceController: dagger.Lazy<VoiceController>,
    @ApplicationContext private val context: Context,
    private val strings: AppStrings,
    private val autoVoiceDuck: AutoVoiceDuck = AutoVoiceDuck.OFF,
) {
    /** Held by the utterance being spoken. */
    private val turn = Mutex()
    @Volatile private var lastAgentQueryAt = 0L

    /** Test seams (JVM tests must not touch the real static overlay / clock). */
    internal var nowMs: () -> Long = { System.currentTimeMillis() }
    internal var isOrbShowing: () -> Boolean = { ListeningOverlay.isShowing() }
    internal var canShowOrb: () -> Boolean = { ListeningOverlay.canShow(context) }
    internal var announce: suspend (String) -> Boolean = { ListeningOverlay.announce(context, it) }
    internal var endAnnouncement: () -> Unit = { ListeningOverlay.endAnnouncement() }
    internal var voiceLanguage: () -> VoiceLanguage = {
        VoiceLanguage.fromCode(
            context.getSharedPreferences("voice", Context.MODE_PRIVATE).getString(VoiceLanguage.PREF_KEY, null),
        )
    }

    /** Automation action "speak": say [text] with its {markers} filled from the car (no persona
     *  wrapper -- the text is the user's own rule content, not an agent reply). */
    suspend fun speak(text: String): DispatchResult {
        val t = text.trim()
        if (t.isEmpty()) return DispatchResult(false, strings.get(R.string.dispatch_speak_text_missing))
        gateReason()?.let { return DispatchResult(false, it) }
        return inTurn { if ('{' in t) speakFilled(t) else speakNow(t) }
    }

    private suspend fun speakFilled(template: String): DispatchResult {
        val plain = SpeechPlaceholders.plainText(template)
        val language = detectLocalLanguage(plain, voiceLanguage().takeIf { it.localOnly } ?: VoiceLanguage.PL)
        val filled = SpeechPlaceholders.fill(template, readings(), language)
        if (filled.text.isNotEmpty()) return speakNow(filled.text)
        // Nothing left without a missing reading means all is well: stay silent, the rule succeeded.
        if (!filled.missing) return DispatchResult(true)
        return DispatchResult(false, strings.get(R.string.dispatch_speak_no_data))
    }

    /** A stale snapshot counts as no reading: an old value must not be spoken as the current one. */
    private fun readings(): SpeechReadings {
        val fresh = gate.snapshotAgeMs()?.let { it <= MAX_READING_AGE_MS } == true
        return SpeechReadings(
            data = if (fresh) gate.vehicleSnapshot() else null,
            rangeKm = if (fresh) gate.rangeKm() else null,
            time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(nowMs())),
        )
    }

    /** Common gates for both actions. Null = allowed. */
    private fun gateReason(): String? = when {
        !gate.masterEnabled() -> strings.get(R.string.dispatch_voice_assistant_off)
        gate.phoneSession() == PhoneSession.CALL -> strings.get(R.string.dispatch_voice_phone_call)
        !gate.ttsEnabled() -> strings.get(R.string.dispatch_voice_tts_off)
        voiceController.get().sessionActive() -> strings.get(R.string.dispatch_voice_session_active)
        else -> null
    }

    /** Runs [say] once the previous utterance is over, unless the gates have closed meanwhile: a live voice
     *  session may have started during the wait or the agent query. */
    private suspend fun inTurn(say: suspend () -> DispatchResult): DispatchResult {
        val owner = Any()
        try {
            withTimeoutOrNull(QUEUE_WAIT_MS) { turn.lock(owner) }
            // The owner tells, not the timeout's result: the lock may be granted just as the time runs out.
            if (!turn.holdsLock(owner)) return DispatchResult(false, strings.get(R.string.dispatch_voice_busy))
            return gateReason()?.let { DispatchResult(false, it) } ?: say()
        } finally {
            if (turn.holdsLock(owner)) turn.unlock(owner)
        }
    }

    private suspend fun speakNow(text: String): DispatchResult {
        // Announce only if nobody else owns the card; then never hide someone else's card.
        // Rethrow CancellationException so it is never silently swallowed by runCatching
        // around a suspend call: the caller's scope cancellation must still propagate.
        val showedOrb = if (!isOrbShowing() && canShowOrb()) {
            runCatching { announce(text) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault(false)
        } else false
        // TtsEngine plays raw AudioTrack audio: no audio focus, no ducking -- duck here.
        // restoreMusic and endAnnouncement are in a finally so cancellation mid-drain never leaks
        // the duck (music stuck silent) or the orb (stranded on screen). #353: the firmware
        // ducks instead when it takes the stock assistant's call; otherwise the duck runs the
        // media duck and gives it back on deactivate.
        var duckLease: AutoVoiceDuck.Lease? = null
        var ok = false
        var timedOut = false
        try {
            duckLease = autoVoiceDuck.activate(audioCapture::duckMusic, audioCapture::restoreMusic)
            val setting = voiceLanguage()
            val language = detectLocalLanguage(text, setting).takeIf { setting.localOnly }
            ok = runCatching { ttsEngine.speak(text, language) }.getOrDefault(false)
            if (ok) {
                val completed = withTimeoutOrNull(SPEAK_TIMEOUT_MS) {
                    // speak() only enqueues; wait for playback to start, then to drain.
                    withTimeoutOrNull(SPEAK_START_TIMEOUT_MS) { ttsEngine.speaking.first { it } }
                    ttsEngine.speaking.first { !it }
                }
                if (completed == null) {
                    // Timeout: stop TTS so it does not keep playing after the action returns.
                    runCatching { ttsEngine.stop() }
                    timedOut = true
                }
            }
        } finally {
            duckLease?.let { autoVoiceDuck.deactivate(it) }
            if (showedOrb) runCatching { endAnnouncement() }
        }
        return when {
            timedOut -> DispatchResult(false, strings.get(R.string.dispatch_voice_speak_timeout))
            ok -> DispatchResult(true)
            else -> DispatchResult(false, strings.get(R.string.dispatch_voice_speak_failed))
        }
    }

    /** Automation action "agent_query": run [prompt] through an isolated agent turn and speak
     *  the answer. Cooldown is a runaway brake on top of the per-rule cooldown: fireVoiceRule
     *  bypasses rule cooldowns, so a misconfigured rule chain must hit a wall here. */
    suspend fun agentQuery(prompt: String): DispatchResult {
        val p = prompt.trim().take(MAX_PROMPT_CHARS)
        if (p.isEmpty()) return DispatchResult(false, strings.get(R.string.dispatch_agent_query_prompt_missing))
        gateReason()?.let { return DispatchResult(false, it) }
        val now = nowMs()
        if (now - lastAgentQueryAt < AGENT_QUERY_COOLDOWN_MS) {
            return DispatchResult(false, strings.get(R.string.dispatch_agent_query_cooldown, AGENT_QUERY_COOLDOWN_MS / 1000))
        }
        lastAgentQueryAt = now
        val result = withTimeoutOrNull(AGENT_QUERY_TIMEOUT_MS) { agentOrchestrator.get().askDetached(p) }
            ?: return DispatchResult(false, strings.get(R.string.dispatch_agent_timeout))
        return when (result) {
            is AgentResult.Answer -> inTurn { speakNow(result.text) }
            AgentResult.Disabled -> DispatchResult(false, strings.get(R.string.dispatch_agent_off))
            is AgentResult.Error -> DispatchResult(false, result.message)
        }
    }

    companion object {
        internal const val SPEAK_TIMEOUT_MS = 30_000L
        internal const val QUEUE_WAIT_MS = 30_000L
        internal const val SPEAK_START_TIMEOUT_MS = 3_000L
        internal const val AGENT_QUERY_COOLDOWN_MS = 30_000L
        internal const val AGENT_QUERY_TIMEOUT_MS = 60_000L
        internal const val MAX_PROMPT_CHARS = 500
        internal const val MAX_READING_AGE_MS = 30_000L
    }
}
