package com.bydmate.app.ui.assist

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.bydmate.app.R
import com.bydmate.app.ui.theme.AccentBlue
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.SocYellow
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** What a colour always means: green = you speak, blue = the assistant works or speaks, yellow = a
 *  question to you, red = it failed, grey = nobody's turn. Shared with the overlay card. */
internal enum class TalkTone(val color: Color) {
    YOU(AccentGreen), ASSISTANT(AccentBlue), QUESTION(SocYellow), FAILED(SocRed), OFF(TextSecondary)
}

/** Whose turn it is, for the dashboard card, the talk button and the floating widget. Never told by colour alone. */
internal enum class TalkStatus(@StringRes val title: Int, val icon: ImageVector, val tone: TalkTone) {
    IDLE(R.string.talk_state_idle, Icons.Filled.Mic, TalkTone.OFF),
    PREPARING(R.string.card_preparing, Icons.Filled.HourglassTop, TalkTone.ASSISTANT),
    LISTENING(R.string.card_listening, Icons.Filled.Mic, TalkTone.YOU),
    HEARING(R.string.card_hearing, Icons.Filled.Mic, TalkTone.YOU),
    RECOGNIZING(R.string.card_thinking, Icons.Filled.HourglassTop, TalkTone.ASSISTANT),
    WORKING(R.string.card_working, Icons.Filled.HourglassTop, TalkTone.ASSISTANT),
    QUESTION(R.string.card_question, Icons.Filled.QuestionMark, TalkTone.QUESTION),
    WAITING(R.string.card_waiting, Icons.Filled.QuestionMark, TalkTone.QUESTION),
    DONE(R.string.card_done, Icons.Filled.Check, TalkTone.YOU),
    NO_DATA(R.string.card_no_data, Icons.Filled.Info, TalkTone.ASSISTANT),
    BLOCKED(R.string.card_blocked, Icons.Filled.Warning, TalkTone.FAILED),
    NOT_UNDERSTOOD(R.string.card_not_understood, Icons.Filled.QuestionMark, TalkTone.QUESTION),
    ANSWER(R.string.card_answer, Icons.Filled.Info, TalkTone.ASSISTANT),
    SPEAKING(R.string.card_speaking, Icons.Filled.RecordVoiceOver, TalkTone.ASSISTANT),
    CLOSED(R.string.card_closed, Icons.Filled.MicOff, TalkTone.OFF),
}

internal fun talkStatus(state: VoiceUiState, mic: MicPhase, listening: Boolean): TalkStatus = when (state) {
    VoiceUiState.Idle, VoiceUiState.Listening -> openStatus(mic, listening)
    VoiceUiState.Preparing -> TalkStatus.PREPARING
    VoiceUiState.Thinking -> TalkStatus.RECOGNIZING
    is VoiceUiState.Working -> TalkStatus.WORKING
    is VoiceUiState.Asking -> if (mic == MicPhase.SPEAKING) TalkStatus.QUESTION else TalkStatus.WAITING
    is VoiceUiState.Done -> resultStatus(TalkStatus.DONE, mic)
    is VoiceUiState.NoData -> resultStatus(TalkStatus.NO_DATA, mic)
    is VoiceUiState.Blocked -> resultStatus(TalkStatus.BLOCKED, mic)
    is VoiceUiState.NotUnderstood -> resultStatus(TalkStatus.NOT_UNDERSTOOD, mic)
    is VoiceUiState.AgentAnswer ->
        if (mic == MicPhase.SPEAKING) TalkStatus.SPEAKING else resultStatus(TalkStatus.ANSWER, mic)
    is VoiceUiState.Closing -> TalkStatus.CLOSED
}

/** A result stays until the driver starts speaking again. */
private fun resultStatus(result: TalkStatus, mic: MicPhase): TalkStatus =
    if (mic == MicPhase.HEARING) TalkStatus.HEARING else result

private fun openStatus(mic: MicPhase, listening: Boolean): TalkStatus = when (mic) {
    MicPhase.OPEN -> TalkStatus.LISTENING
    MicPhase.HEARING -> TalkStatus.HEARING
    MicPhase.OPENING -> TalkStatus.PREPARING
    MicPhase.BUSY -> TalkStatus.RECOGNIZING
    MicPhase.SPEAKING -> TalkStatus.SPEAKING
    // Never promise an open microphone that is not open yet.
    MicPhase.CLOSED -> if (listening) TalkStatus.PREPARING else TalkStatus.IDLE
}

/** The talk button ends a conversation, one still warming up included (Android 10), or else starts one. */
internal fun talkCanEnd(state: VoiceUiState, listening: Boolean): Boolean = listening || state == VoiceUiState.Preparing

/** [TalkStatus] over time; the microphone level alone (ten times a second) emits nothing. */
internal fun talkStatusFlow(
    state: Flow<VoiceUiState>,
    mic: Flow<MicStatus>,
    listening: Flow<Boolean>,
): Flow<TalkStatus> = combine(state, mic, listening) { s, m, l -> talkStatus(s, m.phase, l) }.distinctUntilChanged()
