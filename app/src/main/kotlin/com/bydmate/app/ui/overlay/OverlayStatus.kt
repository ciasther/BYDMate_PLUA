package com.bydmate.app.ui.overlay

import android.content.Context
import com.bydmate.app.R
import com.bydmate.app.voice.VoiceUiState

internal enum class OverlayKind { LISTENING, NO_SPEECH, RECOGNIZING, WORKING, DONE, NOT_UNDERSTOOD, FAILED, ANSWER }

/** What the card shows: [title] is the state in the app language, [heard] the quoted phrase, [detail] the second line. */
internal data class OverlayStatus(
    val kind: OverlayKind,
    val title: String,
    val heard: String? = null,
    val detail: String? = null,
)

/** State titles in the app language; set at attach and by [ListeningOverlay.relocale]. */
internal data class OverlayLabels(
    val listening: String,
    val listeningHint: String,
    val noSpeech: String,
    val noSpeechHint: String,
    val recognizing: String,
    val working: String,
    val done: String,
    val notUnderstood: String,
    val failed: String,
    val answer: String,
) {
    companion object {
        val BLANK = OverlayLabels("", "", "", "", "", "", "", "", "", "")

        fun from(context: Context) = OverlayLabels(
            listening = context.getString(R.string.ovl_listening),
            listeningHint = context.getString(R.string.ovl_listening_hint),
            noSpeech = context.getString(R.string.ovl_no_speech),
            noSpeechHint = context.getString(R.string.ovl_no_speech_hint),
            recognizing = context.getString(R.string.ovl_recognizing),
            working = context.getString(R.string.ovl_working),
            done = context.getString(R.string.ovl_done),
            notUnderstood = context.getString(R.string.ovl_not_understood),
            failed = context.getString(R.string.ovl_failed),
            answer = context.getString(R.string.ovl_answer),
        )
    }
}

/** Maps the assistant's typed state to the card. [hint] is the "what can I say" line, null for languages without it. */
internal fun overlayStatus(state: VoiceUiState, hint: String?, labels: OverlayLabels): OverlayStatus = when (state) {
    VoiceUiState.Idle, VoiceUiState.Listening ->
        OverlayStatus(OverlayKind.LISTENING, labels.listening, detail = labels.listeningHint)
    VoiceUiState.Thinking -> OverlayStatus(OverlayKind.RECOGNIZING, labels.recognizing)
    is VoiceUiState.Working -> OverlayStatus(OverlayKind.WORKING, labels.working, heard = quoted(state.transcript))
    is VoiceUiState.Done -> OverlayStatus(OverlayKind.DONE, labels.done, heard = quoted(state.transcript))
    is VoiceUiState.Blocked -> OverlayStatus(OverlayKind.FAILED, labels.failed, detail = state.reason)
    is VoiceUiState.AgentAnswer -> OverlayStatus(OverlayKind.ANSWER, labels.answer, detail = state.text)
    is VoiceUiState.NotUnderstood ->
        if (state.transcript.isBlank()) {
            OverlayStatus(OverlayKind.NO_SPEECH, labels.noSpeech, detail = labels.noSpeechHint)
        } else {
            OverlayStatus(OverlayKind.NOT_UNDERSTOOD, labels.notUnderstood, heard = quoted(state.transcript), detail = hint)
        }
}

internal fun quoted(transcript: String): String? = transcript.trim().takeIf { it.isNotEmpty() }?.let { "“$it”" }

private const val DWELL_MIN_MS = 2_500L
private const val DWELL_PER_CHAR_MS = 45L
private const val DWELL_MAX_MS = 12_000L

/** How long a finished state stays on the card before it falls back to listening; null for states that stay. */
internal fun revertDelayMs(status: OverlayStatus): Long? = when (status.kind) {
    OverlayKind.LISTENING, OverlayKind.RECOGNIZING, OverlayKind.WORKING -> null
    else -> {
        val chars = (status.heard?.length ?: 0) + (status.detail?.length ?: 0)
        (DWELL_MIN_MS + chars * DWELL_PER_CHAR_MS).coerceAtMost(DWELL_MAX_MS)
    }
}
