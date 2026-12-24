package com.bydmate.app.voice.session

import android.util.Log
import com.bydmate.app.diagnostics.Trace
import com.bydmate.app.diagnostics.TraceArea
import com.bydmate.app.voice.EchoTailMeter
import com.bydmate.app.voice.FrameMark
import com.bydmate.app.voice.NoiseEndpointer
import com.bydmate.app.voice.SelfEchoFilter
import com.bydmate.app.voice.TtsEngine
import com.bydmate.app.voice.VoiceController

/** When the assistant was last heard, or started to speak (see VoiceController.lastSpeakingSeenMs). */
internal class OwnSpeech {
    @Volatile var lastSeenMs: Long = 0L
}

/** The assistant's voice and memory of it, as one session's frames are checked against them. */
internal class SpeechSource(val tts: TtsEngine, val echoFilter: SelfEchoFilter, val ownSpeech: OwnSpeech)

/**
 * Marks every frame of one session when it is read, on the capture thread: frames pile up in the
 * capture channel while the recognizer decodes, and a frame the assistant's voice was captured in
 * must stay gated however late it comes. The first frame is the proof that the microphone works:
 * [onFirstFrame] runs then, and from that frame on the sound goes to the recognizer, our short cues included.
 */
internal class CaptureGate(
    private val speech: SpeechSource,
    private val mic: MicTracker,
    private val clock: () -> Long,
    private val onFirstFrame: () -> Unit,
) {
    private var wasAudible = false
    private var micGated = false
    private val echoTail = EchoTailMeter()
    private var started = false

    fun mark(samples: ShortArray): FrameMark {
        // The real, physical playback signal of this instant: audible(), not the logical speaking
        // flag, which is deliberately held true across a whole streamed reply (including silent
        // tool rounds) so this gate would otherwise deafen the mic while the agent "thinks".
        val audible = speech.tts.audible()
        val now = clock()
        if (audible) speech.ownSpeech.lastSeenMs = now else if (wasAudible) speech.echoFilter.onPlaybackEnd()
        if (audible != wasAudible) Trace.event(TraceArea.VOICE, if (audible) "tts-start" else "tts-end")
        wasAudible = audible
        val playback = VoiceController.inPlaybackWindow(now, speech.ownSpeech.lastSeenMs + TTS_ECHO_GRACE_MS, audible)
        if (playback != micGated) notePlaybackGate(playback, now)
        echoTail.onFrame(now, audible, samples)?.let {
            Log.i(TAG, it)
            Trace.event(TraceArea.VOICE, "echo-tail", "result" to it.removePrefix("echo tail: "))
        }
        if (!started) {
            started = true
            onFirstFrame()
        }
        mic.frame(NoiseEndpointer.rms(samples), playback)
        return FrameMark(playback, now)
    }

    private fun notePlaybackGate(gated: Boolean, now: Long) {
        micGated = gated
        val afterMs = now - speech.ownSpeech.lastSeenMs
        Log.i(TAG, if (gated) "mic gated: playback" else "mic open: playback ended +${afterMs}ms")
        if (gated) Trace.event(TraceArea.VOICE, "mic-gated") else Trace.event(TraceArea.VOICE, "mic-open", "after_ms" to afterMs)
    }

    private companion object {
        const val TAG = "VoiceController"

        // Playback window grace period after our own audio was last audible (or enqueued): the
        // tail of the agent's voice can still reach the mic (see VoiceController.lastSpeakingSeenMs).
        // Not measured yet (500 ms before 28.09); the "echo tail:" line logs the real tail after every reply.
        const val TTS_ECHO_GRACE_MS = 200L
    }
}
