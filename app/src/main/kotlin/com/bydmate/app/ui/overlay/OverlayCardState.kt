package com.bydmate.app.ui.overlay

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

private const val FAREWELL_MS = 2_000L
private const val SETUP_FAREWELL_MS = 8_000L

/** What [ListeningOverlay] was told so far, and the card drawn from it. */
internal class OverlayCardState(nowMs: () -> Long) {
    /** Compared by identity: the same state set again is a new event and gets its full reading time. */
    class Status(val state: VoiceUiState, val hint: String?)

    val status = MutableStateFlow(Status(VoiceUiState.Preparing, null))
    val mic = MutableStateFlow(MicStatus())
    val heard = MutableStateFlow<String?>(null)
    val answer = MutableStateFlow<String?>(null)
    val announcement = MutableStateFlow<String?>(null)
    val texts = MutableStateFlow(CardTexts.BLANK)
    val taps = CardTapGate(nowMs)

    /** The conversation takes the card: no announcement, and no farewell left over from the last one. */
    fun startConversation() {
        announcement.value = null
        val last = status.value
        if (last.state is VoiceUiState.Closing) status.compareAndSet(last, Status(VoiceUiState.Preparing, null))
    }

    /** How long the card stays after hide(): the driver has to read why it ends, and reach the setup button. */
    fun farewellMs(): Long {
        val state = status.value.state
        return when {
            announcement.value != null -> 0L
            needsSetup(state) -> SETUP_FAREWELL_MS
            state is VoiceUiState.Closing -> FAREWELL_MS
            else -> 0L
        }
    }

    @Composable
    fun Content(textScale: Float, onAction: (CardAction) -> Unit, onDrag: (Int, Int) -> Unit, onDragEnd: () -> Unit) {
        val current by status.collectAsState()
        val micNow by mic.collectAsState()
        val heardNow by heard.collectAsState()
        val answerNow by answer.collectAsState()
        val message by announcement.collectAsState()
        val textsNow by texts.collectAsState()
        var elapsed by remember(current) { mutableStateOf(false) }
        LaunchedEffect(current, micNow.phase) {
            when (micNow.phase) {
                // Speaking ends a result for good, and restarts the wait for the example phrase.
                MicPhase.HEARING -> { elapsed = isResult(current.state) }
                MicPhase.OPEN -> cardWaitMs(current.state, current.hint)?.let {
                    delay(it)
                    elapsed = true
                }
                else -> Unit
            }
        }
        val model = cardModel(CardInput(current.state, micNow, current.hint, heardNow, answerNow, elapsed, message), textsNow)
        SideEffect { taps.shown(model.buttonRows.flatten().mapNotNull { it?.action }) }
        AssistantCard(
            model = model,
            onAction = onAction,
            headerModifier = Modifier.pointerInput(Unit) {
                detectDragGestures(onDragEnd = onDragEnd, onDragCancel = onDragEnd) { change, drag ->
                    change.consume()
                    onDrag(drag.x.toInt(), drag.y.toInt())
                }
            },
            textScale = textScale,
        )
    }
}
