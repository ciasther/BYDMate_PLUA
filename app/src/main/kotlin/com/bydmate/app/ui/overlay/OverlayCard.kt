package com.bydmate.app.ui.overlay

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.ui.theme.AccentBlue
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.AccentTeal
import com.bydmate.app.ui.theme.CardBorder
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.SocYellow
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary

private const val FADE_MS = 200
private const val PULSE_MS = 900
private const val DIALOG_MAX_HEIGHT_FRACTION = 0.5f
private val CARD_SHAPE = RoundedCornerShape(24.dp)

private fun OverlayKind.accent(): Color = when (this) {
    OverlayKind.LISTENING, OverlayKind.DONE -> AccentGreen
    OverlayKind.NO_SPEECH, OverlayKind.NOT_UNDERSTOOD -> SocYellow
    OverlayKind.RECOGNIZING, OverlayKind.WORKING -> AccentBlue
    OverlayKind.FAILED -> SocRed
    OverlayKind.ANSWER -> AccentTeal
}

private fun OverlayKind.icon(): ImageVector = when (this) {
    OverlayKind.LISTENING -> Icons.Filled.Mic
    OverlayKind.NO_SPEECH -> Icons.Filled.MicOff
    OverlayKind.DONE -> Icons.Filled.Check
    OverlayKind.NOT_UNDERSTOOD -> Icons.Filled.QuestionMark
    OverlayKind.FAILED -> Icons.Filled.Warning
    OverlayKind.ANSWER, OverlayKind.RECOGNIZING, OverlayKind.WORKING -> Icons.Filled.Info
}

/** The state card: coloured frame, round badge, title and text. Colour, icon and title each tell the state. */
@Composable
internal fun OverlayCard(status: OverlayStatus, modifier: Modifier = Modifier) {
    val accent by animateColorAsState(status.kind.accent(), tween(FADE_MS), label = "overlayAccent")
    Row(
        modifier = modifier
            .widthIn(min = 420.dp, max = 560.dp)
            .background(CardSurface.copy(alpha = 0.96f), CARD_SHAPE)
            .border(3.dp, accent, CARD_SHAPE)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        StatusBadge(status.kind)
        Crossfade(
            targetState = status,
            modifier = Modifier.weight(1f),
            animationSpec = tween(FADE_MS),
            label = "overlayText",
        ) { StatusText(it) }
    }
}

@Composable
private fun StatusBadge(kind: OverlayKind) {
    val accent by animateColorAsState(kind.accent(), tween(FADE_MS), label = "badgeAccent")
    Box(
        modifier = Modifier
            .size(72.dp)
            .background(accent.copy(alpha = 0.18f), CircleShape)
            .border(2.dp, accent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = kind, animationSpec = tween(FADE_MS), label = "overlayIcon") { k ->
            when (k) {
                OverlayKind.RECOGNIZING, OverlayKind.WORKING ->
                    CircularProgressIndicator(modifier = Modifier.size(44.dp), color = k.accent(), strokeWidth = 4.dp)
                OverlayKind.LISTENING -> PulsingIcon(k.icon(), k.accent())
                else -> Icon(k.icon(), contentDescription = null, tint = k.accent(), modifier = Modifier.size(44.dp))
            }
        }
    }
}

@Composable
private fun PulsingIcon(icon: ImageVector, tint: Color) {
    val scale by rememberInfiniteTransition(label = "micPulse").animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse),
        label = "micScale",
    )
    Icon(
        icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(44.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    )
}

@Composable
private fun StatusText(status: OverlayStatus) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(status.title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = status.kind.accent())
        status.heard?.let { Text(it, fontSize = 18.sp, color = TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis) }
        status.detail?.let {
            val strong = status.kind == OverlayKind.FAILED || status.kind == OverlayKind.ANSWER
            Text(
                it,
                fontSize = if (status.kind == OverlayKind.ANSWER) 20.sp else 16.sp,
                color = if (strong) TextPrimary else TextSecondary,
            )
        }
    }
}

/** The running dialog under the card. Rows the card already shows are left out. */
@Composable
internal fun OverlayDialog(
    youLabel: String,
    agentLabel: String,
    heard: String?,
    answer: String?,
    shown: OverlayStatus,
) {
    val heardRow = heard?.takeIf { quoted(it) != shown.heard }
    val answerRow = answer?.takeIf { it != shown.detail }
    if (heardRow == null && answerRow == null) return
    // The dialog window is WRAP_CONTENT and NOT_TOUCHABLE, so there is nothing to scroll:
    // the block simply grows with the answer until it would cover half the screen.
    val maxHeight = (LocalConfiguration.current.screenHeightDp * DIALOG_MAX_HEIGHT_FRACTION).dp
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .widthIn(max = 560.dp)
            .heightIn(max = maxHeight)
            .background(CardSurface.copy(alpha = 0.94f), RoundedCornerShape(14.dp))
            .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        heardRow?.let { DialogRow(youLabel, TextMuted, it) }
        answerRow?.let { DialogRow(agentLabel, AccentGreen, it) }
    }
}

@Composable
private fun DialogRow(label: String, labelColor: Color, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(text = label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = labelColor)
        Spacer(Modifier.width(8.dp))
        // No line cap: a long answer must be readable in full for a driver with TTS off.
        Text(text = text, fontSize = 17.sp, color = TextPrimary, overflow = TextOverflow.Ellipsis)
    }
}
