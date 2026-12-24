package com.bydmate.app.voice.session

import android.util.Log
import com.bydmate.app.voice.ContinuousAsrEvent
import com.bydmate.app.voice.VoiceLanguage

/**
 * What one running session makes of the recognizer's events between the phrases: who is heard, and
 * when silence has lasted long enough. Called from the session's collector only, except [turnOver].
 */
internal class SessionEvents(language: VoiceLanguage, private val mic: MicTracker, private val host: Host) {

    /** The session as seen from here. */
    interface Host {
        /** A phrase or a touch is being carried out. */
        val inTurn: Boolean
        /** A question waits for the driver's answer. */
        val asking: Boolean

        /** Shows what the session waits for now: a phrase, or the answer to the open question. */
        fun showWaiting()
        fun showRecognizing()
    }

    private val local = language.localOnly
    private val window = ListenWindow(language)
    private var lastEventMs = System.currentTimeMillis()
    private var wasGated = false
    private var forwarding = false

    /** PL/UK: the last frame of [onFrame] is the first one kept from the recognizer after others went there. */
    var cutsSpeech = false
        private set
    private var tickedInTurn = false
    @Volatile private var hadTurn = false
    @Volatile private var turnEnded = false

    /** The session heard something the VAD took for speech, and what came of it (journal of the road-noise case). */
    private var heardSpeech = false
    private var phrases = 0
    private var decodeFailures = 0
    val heardOnlyNoise: Boolean get() = heardSpeech && phrases == 0 && decodeFailures == 0

    /** Every captured frame, in order; true when it goes to the recognizer. */
    fun onFrame(gated: Boolean, samples: Int): Boolean {
        if (!gated) {
            // PL/UK: the driver's time starts when the microphone opens after the assistant's own speech.
            if (wasGated && local) window.restart(kind())
            if (!host.inTurn) window.frame(samples / SAMPLES_PER_MS)
        }
        cutsSpeech = gated && forwarding && local
        forwarding = !gated
        wasGated = gated
        return !gated
    }

    /** True when the wait is over and the session has to end. */
    fun on(event: ContinuousAsrEvent): Boolean {
        val inTurn = host.inTurn
        var over = false
        when (event) {
            ContinuousAsrEvent.SpeechStart -> speechStart(inTurn)
            is ContinuousAsrEvent.SilenceTick -> over = tick(event.silentMs, inTurn)
            // While a turn runs the state belongs to it: a phrase said now is dropped anyway.
            ContinuousAsrEvent.Decoding -> if (!inTurn) {
                mic.busy(true)
                host.showRecognizing()
            }
            ContinuousAsrEvent.NothingRecognized -> if (!inTurn) {
                mic.busy(false)
                host.showWaiting()
                over = local && window.isOver
            }
            is ContinuousAsrEvent.DecodeFailed -> {
                decodeFailures++
                if (!inTurn) {
                    mic.busy(false)
                    host.showWaiting()
                }
            }
            is ContinuousAsrEvent.Utterance -> {
                phrases++
                if (event.text.isNotBlank()) window.words()
            }
        }
        if (event !is ContinuousAsrEvent.Utterance) lastEventMs = System.currentTimeMillis()
        return over
    }

    /** How long the phrase just recognized took to decode. */
    fun decodeMs(): Long = System.currentTimeMillis() - lastEventMs

    /** A turn has ended; [restarts]: its phrase had words, so the wait starts over. Any thread. */
    fun turnOver(restarts: Boolean) {
        hadTurn = true
        if (restarts) turnEnded = true
    }

    private fun speechStart(inTurn: Boolean) {
        heardSpeech = true
        window.speechStart()
        if (inTurn) return
        mic.hearing(true)
        host.showWaiting()
    }

    /** Silence for the auto-stop: a turn does not count (playback never reaches the recognizer at
     *  all), and the wait starts over once the turn is over, so neither a long thinking phase nor a
     *  long answer eats the driver's time after it. */
    private fun tick(cumulativeMs: Long, inTurn: Boolean): Boolean {
        if (!inTurn && (turnEnded || tickedInTurn)) {
            turnEnded = false
            tickedInTurn = false
            window.restart(kind())
            Log.i(TAG, "Silence auto-stop countdown restarted: the agent's turn is over")
        }
        window.tick(cumulativeMs, counts = !inTurn)
        if (inTurn) {
            tickedInTurn = true
            return false
        }
        mic.hearing(false)
        mic.countdown(window.remainingMs, window.windowMs)
        return window.isOver
    }

    private fun kind(): ListenWindow.Kind = when {
        host.asking -> ListenWindow.Kind.ANSWER
        hadTurn -> ListenWindow.Kind.FOLLOW_UP
        else -> ListenWindow.Kind.FIRST
    }

    private companion object {
        const val TAG = "VoiceController"
        const val SAMPLES_PER_MS = 16L
    }
}
