package com.bydmate.app.voice

/** Whose turn it is and what became of the last phrase; the overlay card and the voice screen render it. */
sealed interface VoiceUiState {
    data object Idle : VoiceUiState
    /** The microphone is being opened: speaking now would be lost. */
    data object Preparing : VoiceUiState
    data object Listening : VoiceUiState
    /** The phrase has ended and is being recognized. */
    data object Thinking : VoiceUiState
    /** The phrase is understood and its action is running. */
    data class Working(val transcript: String) : VoiceUiState
    /** [result]: what was done, in words ("Otwieram okno pasażera"); null keeps the plain "done". */
    data class Done(val transcript: String, val result: String? = null, val canUndo: Boolean = false) : VoiceUiState
    /** [needsSetup]: the speech files are missing, so the card leads to the assistant setup. */
    data class Blocked(val reason: String, val transcript: String? = null, val needsSetup: Boolean = false) : VoiceUiState
    data class NotUnderstood(val transcript: String) : VoiceUiState
    /** Understood, but the car has no fresh reading to answer with. */
    data class NoData(val transcript: String, val text: String) : VoiceUiState
    data class Asking(val question: VoiceQuestion) : VoiceUiState
    /** A free-form spoken answer. */
    data class AgentAnswer(val text: String) : VoiceUiState
    data class Closing(val reason: CloseReason) : VoiceUiState
}

enum class CloseReason { SILENCE, NO_ANSWER, DONE, USER, CALL, PROJECTION, ERROR, NO_MIC }
