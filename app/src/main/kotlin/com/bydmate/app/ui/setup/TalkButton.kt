package com.bydmate.app.ui.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bydmate.app.R
import com.bydmate.app.diagnostics.Trace
import com.bydmate.app.diagnostics.TraceArea
import com.bydmate.app.ui.assist.AssistEntry
import com.bydmate.app.ui.assist.TalkStatus
import com.bydmate.app.ui.assist.talkCanEnd
import com.bydmate.app.ui.assist.talkStatusFlow
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceUiState

/**
 * Round talk button: starts a conversation or ends the open one, with the live state below.
 * With [onAskMic] the microphone is not allowed yet and the button asks for it instead.
 */
@Composable
internal fun TalkButton(
    onNotReady: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onAskMic: (() -> Unit)? = null,
) {
    if (onAskMic != null) {
        RoundButton(
            face = ButtonFace(R.string.plua_start_mic_allow, Icons.Filled.MicOff, AccentGreen, NavyDark, AccentGreen),
            caption = stringResource(R.string.plua_start_access_missing),
            modifier = modifier,
            onClick = onAskMic,
        )
        return
    }
    val context = LocalContext.current
    val entry = remember { AssistEntry.of(context) }
    val controller = remember { entry.voiceController() }
    val state by controller.state.collectAsStateWithLifecycle()
    val listening by controller.listening.collectAsStateWithLifecycle()
    val talking = talkCanEnd(state, listening)
    val status by remember { talkStatusFlow(controller.state, controller.mic, controller.listening) }
        .collectAsStateWithLifecycle(TalkStatus.IDLE)
    val question = (state as? VoiceUiState.Asking)?.question?.text

    RoundButton(
        // As on the main screen: "End" is dark with the colour of the state around it, green means "you may start".
        face = if (talking) {
            ButtonFace(R.string.card_button_end, Icons.Filled.Stop, NavyDark, TextPrimary, status.tone.color)
        } else {
            ButtonFace(R.string.talk_button_speak, Icons.Filled.Mic, AccentGreen, NavyDark, AccentGreen)
        },
        caption = question ?: stringResource(status.title),
        modifier = modifier,
        enabled = enabled,
    ) {
        Trace.event(TraceArea.USER, "talk_button", "end" to talking)
        if (talking) controller.endByTouch() else if (!entry.assistStarter().talk()) onNotReady()
    }
}

private class ButtonFace(
    @StringRes val label: Int,
    val icon: ImageVector,
    val container: Color,
    val content: Color,
    val border: Color,
)

@Composable
private fun RoundButton(
    face: ButtonFace,
    caption: String,
    modifier: Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier.widthIn(min = 160.dp, max = 260.dp).alpha(if (enabled) 1f else 0.45f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .background(face.container)
                .border(4.dp, face.border, CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp),
        ) {
            Icon(face.icon, contentDescription = null, tint = face.content, modifier = Modifier.size(44.dp))
            Text(
                stringResource(face.label),
                color = face.content,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = caption,
            color = TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

/** The phrase offered for the first try: a harmless command in the local languages, a question elsewhere. */
internal fun trialPhrase(language: VoiceLanguage): String = when (language) {
    VoiceLanguage.PL -> "zrób trochę cieplej"
    VoiceLanguage.UK -> "зроби трохи тепліше"
    else -> language.testPhrase
}
