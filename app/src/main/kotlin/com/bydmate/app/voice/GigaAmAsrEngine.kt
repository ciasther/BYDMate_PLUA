package com.bydmate.app.voice

import android.util.Log
import com.bydmate.app.diagnostics.Trace
import com.bydmate.app.diagnostics.TraceArea
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineCanaryModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Isolates all sherpa-onnx JNI recognizer access behind primitive-only signatures so unit
 *  tests never load com.k2fsa.sherpa.onnx.* (its companion init calls System.loadLibrary and
 *  crashes the JVM, same reason SherpaTtsEngine isolates OfflineTts). */
internal interface RecognizerHandle {
    /** How it decodes, for the diagnostic line; null when there is only one way. */
    val method: String? get() = null

    /** Runs one decode pass over a full utterance and returns the transcript ("" if none).
     *  [hotwords]: words to listen for, see [AsrHotwords.words]; "" for none. */
    fun decode(samples: FloatArray, hotwords: String): String
    fun close()
}

/** Isolates all sherpa-onnx JNI VAD access behind primitive-only signatures. */
internal interface VadHandle {
    fun acceptWaveform(samples: FloatArray)
    fun isSpeechDetected(): Boolean
    fun empty(): Boolean
    /** Oldest queued speech segment's samples; caller must pop() after consuming it. */
    fun front(): FloatArray
    fun frontWithStart(): Pair<Long, FloatArray> = 0L to front()
    fun pop()
    /** Ends the speech segment in progress now, as if silence had followed (road noise, see
     *  NoiseEndpointer). Default no-op so test fakes need not implement it. */
    fun flush() {}
    fun close()
}

private class RealRecognizerHandle(modelManager: GigaAmModelManager) : RecognizerHandle {
    // Only with a valid vocabulary: without its path the library ends the whole process.
    private val bpeVocab: String? =
        if (modelManager.kind == AsrModelKind.TRANSDUCER) modelManager.bpeVocabPath() else null
    private val decodingMethod = if (bpeVocab != null) "modified_beam_search" else "greedy_search"
    override val method: String? = decodingMethod.takeIf { modelManager.kind == AsrModelKind.TRANSDUCER }

    private val recognizer = OfflineRecognizer(
        config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = GigaAmAsrEngine.SAMPLE_RATE, featureDim = 80),
            modelConfig = if (modelManager.kind == AsrModelKind.TRANSDUCER) {
                OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = modelManager.encoderPath(),
                        decoder = modelManager.decoderPath(),
                        joiner = modelManager.joinerPath(),
                    ),
                    modelType = "nemo_transducer",
                    modelingUnit = if (bpeVocab != null) "bpe" else "",
                    bpeVocab = bpeVocab.orEmpty(),
                    tokens = modelManager.tokensPath(),
                    numThreads = 4,
                    provider = "cpu",
                )
            } else if (modelManager.kind == AsrModelKind.CANARY) {
                OfflineModelConfig(
                    canary = OfflineCanaryModelConfig(
                        encoder = modelManager.encoderPath(),
                        decoder = modelManager.decoderPath(),
                        srcLang = "es",
                        tgtLang = "es",
                        usePnc = false,
                    ),
                    tokens = modelManager.tokensPath(),
                    numThreads = 4,
                    provider = "cpu",
                )
            } else {
                OfflineModelConfig(
                    nemo = OfflineNemoEncDecCtcModelConfig(model = modelManager.modelPath()),
                    tokens = modelManager.tokensPath(),
                    numThreads = 4,
                    provider = "cpu",
                )
            },
            decodingMethod = decodingMethod,
            maxActivePaths = 4,
            hotwordsScore = 1.0f,
        ),
    )

    override fun decode(samples: FloatArray, hotwords: String): String {
        val stream =
            if (bpeVocab != null && hotwords.isNotEmpty()) recognizer.createStream(hotwords) else recognizer.createStream()
        return try {
            stream.acceptWaveform(samples, GigaAmAsrEngine.SAMPLE_RATE)
            recognizer.decode(stream)
            recognizer.getResult(stream).text
        } finally {
            stream.release()
        }
    }

    override fun close() = recognizer.release()
}

private class RealVadHandle(modelManager: GigaAmModelManager) : VadHandle {
    // Trade-off: minSilenceDuration=0.8s finalizes an utterance ~0.55s later than the sherpa-onnx
    // default (0.25s), a deliberate cost to stop mid-sentence splits (field defect APK 335).
    private val vad = Vad(
        config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = modelManager.vadPath(),
                threshold = GigaAmAsrEngine.VAD_THRESHOLD,
                minSilenceDuration = GigaAmAsrEngine.VAD_MIN_SILENCE_SEC,
                minSpeechDuration = VadTuning.forKind(modelManager.kind).minSpeechSec,
                maxSpeechDuration = GigaAmAsrEngine.VAD_MAX_SPEECH_SEC,
            ),
            sampleRate = GigaAmAsrEngine.SAMPLE_RATE,
        ),
    )

    override fun acceptWaveform(samples: FloatArray) = vad.acceptWaveform(samples)
    override fun isSpeechDetected(): Boolean = vad.isSpeechDetected()
    override fun empty(): Boolean = vad.empty()
    override fun front(): FloatArray = vad.front().samples
    override fun frontWithStart(): Pair<Long, FloatArray> = vad.front().let { it.start.toLong() to it.samples }
    override fun pop() = vad.pop()
    override fun flush() = vad.flush()
    override fun close() = vad.release()
}

/**
 * Road noise can hold the VAD in "speech" past the end of a phrase ([NoiseEndpointer]); this ends
 * it by loudness against the cabin's own noise floor (quiet cabin: no change) and keeps the
 * counters of one collection for its `vad-summary` line: whether the VAD heard speech, how much,
 * and whether the noise floor had to end phrases. Speech and no segment is the road-noise case.
 */
private class NoiseGate(private val quietAfterEnd: Boolean) {
    private val endpointer = NoiseEndpointer()
    private var heardMs = 0L
    private var speechMs = 0L
    private var segments = 0
    private var flushes = 0

    /** The VAD still takes the noise that ended the last phrase for speech ([VadTuning.quietAfterNoiseEnd]). */
    var onlyNoise = false
        private set

    /** True when the phrase must be ended now: the caller flushes the VAD. */
    fun endsPhrase(frame: ShortArray, inSpeech: Boolean): Boolean {
        val frameMs = frame.size * 1000L / GigaAmAsrEngine.SAMPLE_RATE
        heardMs += frameMs
        if (inSpeech) speechMs += frameMs
        val rms = NoiseEndpointer.rms(frame)
        val decision = endpointer.onFrame(rms, frameMs, inSpeech)
        if (!inSpeech || endpointer.isLoud(rms)) onlyNoise = false
        if (decision != NoiseEndpointer.Decision.FLUSH) return false
        onlyNoise = quietAfterEnd
        flushes++
        Log.i("VoiceController", "vad end by noise floor: floor=${endpointer.floor.toInt()} loud_ms=${endpointer.lastLoudMs}")
        Trace.event(TraceArea.VOICE, "vad-endpoint", "floor" to endpointer.floor.toInt(), "loud_ms" to endpointer.lastLoudMs)
        return true
    }

    fun onCut() {
        onlyNoise = false
    }

    fun onSegment() {
        segments++
    }

    fun summary() {
        Trace.event(TraceArea.VOICE, "vad-summary", "heard_ms" to heardMs, "speech_ms" to speechMs,
            "segments" to segments, "noise_flushes" to flushes, "floor" to endpointer.floor.toInt(),
            "noisy" to endpointer.noisy)
    }
}

/** What the VAD says about each frame of one collection, turned into its events and phrases. */
private class SpeechTracker(private val noise: NoiseGate, preRollMs: Int, private val skipsEmpty: Boolean) {
    private val preRoll = if (preRollMs > 0) SpeechPreRoll(preRollMs * GigaAmAsrEngine.SAMPLE_RATE / 1000) else null
    private var speaking = false
    private var announced = false
    private var silentMs = 0L

    /** Hands one frame to [vad]; its event, see [onFrame]. An empty one is a [cut]. */
    fun hear(shorts: ShortArray, vad: VadHandle): ContinuousAsrEvent? {
        if (shorts.isEmpty()) {
            cut(vad)
            return null
        }
        feed(FloatArray(shorts.size) { i -> shorts[i] / 32768f }, vad)
        val inSpeech = vad.isSpeechDetected()
        if (noise.endsPhrase(shorts, inSpeech)) vad.flush()
        return onFrame(shorts.size, inSpeech)
    }

    /** Sound was left out here: silence ends the phrase begun before it, so what comes next cannot join it.
     *  In small pieces: the VAD ends a phrase only on a piece that is silent as a whole. */
    private fun cut(vad: VadHandle) {
        repeat(CUT_PIECES) { feed(FloatArray(CUT_PIECE_SAMPLES), vad) }
        noise.onCut()
        if (!vad.empty()) return
        // Too short for a phrase: the next speech is a new one all the same.
        speaking = false
        announced = false
    }

    private fun feed(frame: FloatArray, vad: VadHandle) {
        vad.acceptWaveform(frame)
        preRoll?.append(frame)
    }

    /** The event of one frame; null while the speech already reported goes on, or only noise does. */
    private fun onFrame(samples: Int, inSpeech: Boolean): ContinuousAsrEvent? {
        if (!inSpeech) {
            silentMs += (samples * 1000L) / GigaAmAsrEngine.SAMPLE_RATE
            return ContinuousAsrEvent.SilenceTick(silentMs)
        }
        if (!speaking) {
            preRoll?.speechStart()
            speaking = true
            silentMs = 0L
        }
        if (announced || noise.onlyNoise) return null
        announced = true
        return ContinuousAsrEvent.SpeechStart
    }

    /** Takes the oldest phrase off [vad]; null when it holds no sound and is to be ignored. */
    fun takeSegment(vad: VadHandle): FloatArray? {
        val (start, samples) = if (preRoll == null) 0L to vad.front() else vad.frontWithStart()
        vad.pop()
        speaking = false
        announced = false
        if (skipsEmpty && samples.isEmpty()) return null
        return preRoll?.finish(start, samples) ?: samples
    }

    private companion object {
        // One second: longer than VAD_MIN_SILENCE_SEC.
        const val CUT_PIECES = 10
        const val CUT_PIECE_SAMPLES = GigaAmAsrEngine.SAMPLE_RATE / CUT_PIECES
    }
}

/** GigaAM v3 / v4 nemo-CTC recognizer segmented by a silero VAD, for the continuous voice
 *  session. The recognizer is cached across sessions (see cachedRecognizer below) since
 *  constructing it loads the model from disk; the VAD stays per-collection, created and
 *  released in transcribe()'s finally block, so neither cancellation nor a second collect can
 *  leak or clobber a VAD handle. With [warmVad] (Android 10 head units) that per-collection VAD
 *  is built ahead of the session instead of on its path, see spareVad. */
internal class GigaAmAsrEngine @Suppress("LongParameterList") constructor(
    private val modelManager: GigaAmModelManager,
    private val recognizerFactory: () -> RecognizerHandle = { RealRecognizerHandle(modelManager) },
    private val vadFactory: () -> VadHandle = { RealVadHandle(modelManager) },
    private val loadGuard: AsrLoadGuard? = null,
    private val warmVad: Boolean = false,
    // Test seam: where the next spare VAD gets built.
    private val prewarmExecutor: Executor = Executor { task ->
        thread(name = "gigaam-vad-prewarm", isDaemon = true) { task.run() }
    },
    private val preRollMs: Int = 0,
    // Test seam: where the known-good hashes of freshly loaded files are taken (~230 MB read).
    private val integrityExecutor: Executor = Executor { task ->
        thread(name = "gigaam-integrity", isDaemon = true) { task.run() }
    },
    /** When non-null, segments from the local VAD go here instead of an offline recognizer. */
    private val cloudDecode: (suspend (FloatArray) -> Result<String>)? = null,
    /** Non-blocking readiness check for [cloudDecode] (checked by [isReady] in cloud mode). */
    private val cloudReady: () -> Boolean = { true },
    private val quietAfterNoiseEnd: Boolean = false,
    /** Words to listen for, asked before every phrase: they follow the language and the driver's own names. */
    private val hotwords: () -> String = { "" },
) : ContinuousAsr {

    // A tripped guard means the last loads aborted the whole process from native code
    // (corrupt .onnx): reporting not-ready blocks every load path (warmUp and transcribe
    // both gate on isReady) until TrackingService has checked the files (AsrGuardRecovery) and reset it.
    override fun isReady(): Boolean =
        (if (cloudDecode != null) modelManager.isVadReady() && cloudReady() else modelManager.isReady()) &&
            loadGuard?.isTripped() != true

    // Cached across sessions: creating the recognizer loads the GigaAM model from disk (about a
    // second on the head unit; historically ~1.3 s for v3 on the 780G, field defect APK 337) —
    // paying that on every PTT press delayed both the music duck and the first listened words.
    // The VAD stays per-collection: it is cheap and stateful, so a fresh instance per session
    // is the safe reset.
    @Volatile private var cachedRecognizer: RecognizerHandle? = null

    // warmVad only: one VAD built ahead and not used yet (PR #261, DiLink 3.0 ATTO 3: building it
    // after the start cue swallowed the first words). A session takes it and owns it from then on
    // (closed in its finally), and the next one is built in the background. Written under this
    // engine's monitor; volatile so isWarm() reads it from the main thread without the monitor,
    // which a recognizer load can hold for seconds.
    @Volatile private var spareVad: VadHandle? = null
    private val spareInFlight = AtomicBoolean(false)

    override fun isWarm(): Boolean = when {
        !warmVad -> isReady()
        cloudDecode != null -> isReady() && spareVad != null
        else -> isReady() && cachedRecognizer != null && spareVad != null
    }

    override fun requiresWarmBeforeListening(): Boolean = warmVad

    /** Pre-builds the cached recognizer (about a second cold load on the head unit; historically
     *  ~1.3 s for v3) so the first PTT's transcribe() starts the mic immediately instead of after
     *  model load (field defect: first words swallowed on the first session after app start).
     *  With [warmVad] also the spare VAD. In cloud mode only the spare VAD is built (no offline
     *  recognizer). */
    @Synchronized
    override fun warmUp() {
        if (!isReady()) return
        if (cloudDecode != null) {
            if (warmVad && spareVad == null) runCatching { spareVad = buildVad() }
            return
        }
        val recognizer = runCatching { obtainRecognizer() }
        if (warmVad && recognizer.isSuccess && spareVad == null) runCatching { spareVad = buildVad() }
    }

    @Synchronized
    override fun release() {
        cachedRecognizer?.let { runCatching { it.close() } }
        cachedRecognizer = null
        spareVad?.let { runCatching { it.close() } }
        spareVad = null
    }

    /** Single synchronized build point for the shared recognizer: warmUp() and transcribe()
     *  both funnel through here, so a background warm-up racing a PTT session can never each
     *  load the GigaAM model and orphan the loser's handle. */
    @Synchronized
    private fun obtainRecognizer(): RecognizerHandle =
        cachedRecognizer ?: run {
            // Bracket the native load with the crash-loop guard: a corrupt model aborts
            // the process inside recognizerFactory() (SIGABRT from JNI), so only the
            // begin mark survives — that asymmetry is how the next start detects it.
            loadGuard?.noteLoadBegin(
                AsrLoadGuard.ARTIFACT_RECOGNIZER,
                modelManager.spec.id.takeIf { it.isNotBlank() },
            )
            val handle = recognizerFactory()
            loadGuard?.noteLoadSuccess(AsrLoadGuard.ARTIFACT_RECOGNIZER)
            // The number of words only: names of places are private.
            handle.method?.let { method ->
                val count = hotwords().split('/').count { it.isNotEmpty() }
                Log.i(TAG, "recognizer: method=$method hotwords=$count")
                Trace.event(TraceArea.VOICE, "asr-recognizer", "method" to method, "hotwords" to count)
            }
            recordIntegrity(model = true)
            handle.also { cachedRecognizer = it }
        }

    // Same crash-loop bracket as the recognizer: the silero VAD is a native .onnx load
    // too, and a corrupt file aborts the process the same way. Separate artifact key so
    // a successful recognizer load can't wipe the VAD's crash evidence.
    private fun buildVad(): VadHandle {
        loadGuard?.noteLoadBegin(AsrLoadGuard.ARTIFACT_VAD)
        val vad = vadFactory()
        loadGuard?.noteLoadSuccess(AsrLoadGuard.ARTIFACT_VAD)
        recordIntegrity(model = false)
        return vad
    }

    private val modelIntegrityQueued = AtomicBoolean(false)
    private val vadIntegrityQueued = AtomicBoolean(false)

    /** Once per process and file kind, off the load path: files the native loader just accepted
     *  get their SHA-256 recorded when none is (installs older than the hashes), so a later
     *  tripped load guard can tell a process kill from a corrupt file instead of deleting. */
    private fun recordIntegrity(model: Boolean) {
        val queued = if (model) modelIntegrityQueued else vadIntegrityQueued
        if (!queued.compareAndSet(false, true)) return
        runCatching {
            integrityExecutor.execute {
                runCatching { runBlocking { modelManager.recordIntegrityIfMissing(model) } }
                    .onFailure { Log.w(TAG, "integrity record failed: ${it.message}") }
            }
        }
    }

    /** Builds the next spare off the session's path. One build at a time; a failure only leaves
     *  the next session building its own VAD, as on other cars. */
    private fun prewarmNextVad() {
        if (!spareInFlight.compareAndSet(false, true)) return
        prewarmExecutor.execute {
            try {
                synchronized(this@GigaAmAsrEngine) {
                    if (spareVad == null && isReady()) {
                        runCatching { spareVad = buildVad() }
                            .onFailure { Log.w(TAG, "spare vad build failed", it) }
                    }
                }
            } finally {
                spareInFlight.set(false)
            }
        }
    }

    // VAD is a local of the flow builder, so each collection owns its own instance: a second
    // (even concurrent) collect can never clobber or double-release another collection's VAD.
    // The recognizer is shared (cachedRecognizer above) and deliberately outlives every
    // collection's finally block.
    override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow {
        if (!isReady()) return@flow
        val cloud = cloudDecode
        // All offline builds go through the synchronized obtainRecognizer(): warmUp() (fired from
        // TrackingService/SettingsViewModel outside VoiceController's busy gate) is a second
        // call site into this engine, so the old unsynchronized check-then-act could have
        // double-loaded the model and orphaned one handle.
        val recognizer = if (cloud == null) obtainRecognizer() else null
        val vadStartNs = System.nanoTime()
        val spare = if (warmVad) synchronized(this@GigaAmAsrEngine) { spareVad.also { spareVad = null } } else null
        val vad = spare ?: buildVad()   // recognizer is cached -- no paired close needed on this throw path
        val noise = NoiseGate(quietAfterNoiseEnd)
        try {
            // One line per session on every car: how long the session waited for its VAD, so a
            // normal drive shows whether newer head units need the spare too. Milliseconds only.
            val vadMs = (System.nanoTime() - vadStartNs) / NANOS_PER_MS
            Log.i(TAG, "vad ready: ms=$vadMs prebuilt=${spare != null}")
            Trace.event(TraceArea.VOICE, "vad-ready", "ms" to vadMs, "prebuilt" to (spare != null))
            if (warmVad) prewarmNextVad()
            val speech = SpeechTracker(noise, preRollMs, quietAfterNoiseEnd)
            pcm.collect { shorts ->
                val event = speech.hear(shorts, vad)
                // A tick may end the session, and a phrase that is ready goes first; the next tick has this time too.
                if (event != null && (event !is ContinuousAsrEvent.SilenceTick || vad.empty())) emit(event)
                while (!vad.empty()) {
                    val segment = speech.takeSegment(vad) ?: continue
                    emit(ContinuousAsrEvent.Decoding)
                    val decoded = decodeSegment(segment, recognizer, hotwords, cloud)
                    noise.onSegment()
                    emit(decoded)
                }
            }
        } finally {
            noise.summary()
            vad.close()   // recognizer intentionally NOT closed: cached for the next session
        }
    }

    companion object {
        const val SAMPLE_RATE = 16000
        // Recorded by LogRecorder: the VAD line belongs to the voice session's story.
        private const val TAG = "VoiceController"
        private const val NANOS_PER_MS = 1_000_000L

        // Silero VAD tuning against field defect APK 335: default threshold=0.5 clipped soft
        // speech onsets ("лышишь меня"); default minSilenceDuration=0.25s split phrases
        // mid-sentence ("в том это где").
        internal const val VAD_THRESHOLD = 0.4f
        internal const val VAD_MIN_SILENCE_SEC = 0.8f
        internal const val VAD_MAX_SPEECH_SEC = 15.0f
    }
}

private suspend fun decodeSegment(
    segment: FloatArray,
    recognizer: RecognizerHandle?,
    hotwords: () -> String,
    cloud: (suspend (FloatArray) -> Result<String>)?,
): ContinuousAsrEvent {
    if (cloud != null) {
        return cloud(segment).fold(
            onSuccess = ::recognized,
            onFailure = { err ->
                val reason = err.message?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName
                ContinuousAsrEvent.DecodeFailed(reason)
            },
        )
    }
    return recognized(recognizer!!.decode(segment, hotwords()))
}

private fun recognized(text: String): ContinuousAsrEvent =
    if (text.isBlank()) ContinuousAsrEvent.NothingRecognized else ContinuousAsrEvent.Utterance(text)
