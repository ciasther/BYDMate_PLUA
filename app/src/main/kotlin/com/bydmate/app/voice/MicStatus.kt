package com.bydmate.app.voice

enum class MicPhase { CLOSED, OPENING, OPEN, HEARING, BUSY, SPEAKING }

/**
 * What the microphone really does right now. [level]: 0..1 of the last 100 ms frame. [closesAtMs]
 * (System.currentTimeMillis clock): when silence ends the session or the question, null = not
 * counting; [windowMs]: the whole window.
 */
data class MicStatus(
    val phase: MicPhase = MicPhase.CLOSED,
    val level: Float = 0f,
    val closesAtMs: Long? = null,
    val windowMs: Long = 0L,
)
