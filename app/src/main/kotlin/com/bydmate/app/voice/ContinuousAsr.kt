package com.bydmate.app.voice

import kotlinx.coroutines.flow.Flow

/** Segment-level ASR for the continuous session. Emits Decoding, then one Utterance per
 *  VAD-detected phrase (NothingRecognized when it held no words); SilenceTick lets the session loop track auto-stop. */
sealed interface ContinuousAsrEvent {
    data class Utterance(val text: String) : ContinuousAsrEvent
    object SpeechStart : ContinuousAsrEvent
    data class SilenceTick(val silentMs: Long) : ContinuousAsrEvent
    /** The phrase has ended and is being recognized; Utterance, NothingRecognized or DecodeFailed follows. */
    object Decoding : ContinuousAsrEvent
    /** The sound that ended held no words. */
    object NothingRecognized : ContinuousAsrEvent
    data class DecodeFailed(val reason: String) : ContinuousAsrEvent
}

interface ContinuousAsr {
    fun isReady(): Boolean
    /** True once everything transcribe() builds before it reads the first frame is built. */
    fun isWarm(): Boolean = isReady()
    /** True when listening must not open before [isWarm] (Android 10 head units): there the
     *  build runs after the start cue and swallows the driver's first words. */
    fun requiresWarmBeforeListening(): Boolean = false
    /** Cold flow: collecting consumes pcm frames (16kHz ShortArray), cancelling stops.
     *  An empty frame marks sound left out of [pcm]: the phrase before it ends there. */
    fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent>
    /** Pre-build the recognizer ahead of the first PTT so its cold model load doesn't
     *  delay transcribe(). Default no-op so fakes/tests don't need to implement it. */
    fun warmUp() {}
    /** Release cached native handles (e.g. when switching recognition languages). Default no-op. */
    fun release() {}
}
