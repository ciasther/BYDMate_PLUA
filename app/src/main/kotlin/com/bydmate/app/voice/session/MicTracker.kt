package com.bydmate.app.voice.session

import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.log10

/**
 * What the microphone really does, put together from what the capture thread ([frame]), the
 * recognizer ([hearing], [busy]) and the silence countdown report. Thread-safe.
 */
internal class MicTracker(private val wallClock: () -> Long = System::currentTimeMillis) {
    private val _status = MutableStateFlow(MicStatus())
    val status: StateFlow<MicStatus> = _status.asStateFlow()

    private enum class Capture { CLOSED, OPENING, OPEN }

    private var capture = Capture.CLOSED
    private var gated = false
    private var hearing = false
    private var busy = false
    private var level = 0f
    private var closesAtMs: Long? = null
    private var windowMs = 0L

    @Synchronized
    fun opening() {
        reset(Capture.OPENING)
    }

    @Synchronized
    fun close() {
        reset(Capture.CLOSED)
    }

    /** From now on what the driver says reaches the recognizer. */
    @Synchronized
    fun open() {
        if (capture != Capture.OPENING) return
        capture = Capture.OPEN
        publish()
    }

    /** One 100 ms frame of loudness [rms]; [gated]: it is not listened to because the assistant is heard in it. */
    @Synchronized
    fun frame(rms: Double, gated: Boolean) {
        if (capture == Capture.CLOSED) return
        this.gated = gated
        level += (loudness(rms) - level) * SMOOTHING
        publish()
    }

    @Synchronized
    fun hearing(on: Boolean) {
        hearing = on
        publish()
    }

    /** A phrase is being recognized or carried out: what is said now is not listened to. */
    @Synchronized
    fun busy(on: Boolean) {
        busy = on
        if (on) hearing = false
        publish()
    }

    /** Silence is running: [remainingMs] of [windowMs] are left. A countdown already on is not moved. */
    @Synchronized
    fun countdown(remainingMs: Long, windowMs: Long) {
        if (phase() != MicPhase.OPEN || closesAtMs != null) return
        closesAtMs = wallClock() + remainingMs
        this.windowMs = windowMs
        publish()
    }

    private fun reset(to: Capture) {
        capture = to
        gated = false
        hearing = false
        busy = false
        level = 0f
        publish()
    }

    private fun phase(): MicPhase = when {
        capture == Capture.CLOSED -> MicPhase.CLOSED
        capture == Capture.OPENING -> MicPhase.OPENING
        gated -> MicPhase.SPEAKING
        busy -> MicPhase.BUSY
        hearing -> MicPhase.HEARING
        else -> MicPhase.OPEN
    }

    private fun publish() {
        val phase = phase()
        if (phase != MicPhase.OPEN) {
            closesAtMs = null
            windowMs = 0L
        }
        _status.value = MicStatus(phase, level, closesAtMs, windowMs)
    }

    private companion object {
        const val SMOOTHING = 0.5f
        const val FULL_SCALE = 32_768.0

        // A quiet cabin sits near the floor, speech at arm's length near the ceiling.
        const val FLOOR_DB = -60.0
        const val CEILING_DB = -15.0

        fun loudness(rms: Double): Float {
            if (rms <= 0.0) return 0f
            val db = 20.0 * log10(rms / FULL_SCALE)
            return ((db - FLOOR_DB) / (CEILING_DB - FLOOR_DB)).coerceIn(0.0, 1.0).toFloat()
        }
    }
}
