package com.bydmate.app.ui.overlay

import android.animation.ValueAnimator
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardBorder
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private const val PULSE_MS = 1_100
private const val PULSE_SCALE = 1.12f
private const val LEVEL_SCALE = 0.25f
private const val LEVEL_MS = 100
private const val COUNTDOWN_TICK_MS = 100L
private const val COUNTDOWN_STATIC_TICK_MS = 1_000L

private fun CardIcon.vector(): ImageVector = when (this) {
    CardIcon.BUSY -> Icons.Filled.HourglassEmpty
    CardIcon.MIC -> Icons.Filled.Mic
    CardIcon.VOICE -> Icons.Filled.GraphicEq
    CardIcon.SPEAKING -> Icons.Filled.RecordVoiceOver
    CardIcon.CHECK -> Icons.Filled.Check
    CardIcon.INFO -> Icons.Filled.Info
    CardIcon.WARNING -> Icons.Filled.PriorityHigh
    CardIcon.QUESTION -> Icons.Filled.QuestionMark
    CardIcon.ENDED -> Icons.Filled.PowerSettingsNew
    CardIcon.BELL -> Icons.Filled.Notifications
}

/** The round state sign. It breathes while waiting for the driver and follows the voice while hearing it. */
@Composable
internal fun StateBadge(icon: CardIcon, accent: Color, level: Float) {
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    Box(Modifier.size(72.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
        when {
            icon == CardIcon.BUSY && animated ->
                CircularProgressIndicator(modifier = Modifier.size(42.dp), color = NavyDark, strokeWidth = 5.dp)
            icon == CardIcon.MIC && animated -> BreathingIcon(icon.vector())
            icon == CardIcon.VOICE -> {
                val scale = 1f + LEVEL_SCALE * smoothLevel(level, animated)
                BadgeIcon(icon.vector(), Modifier.graphicsLayer(scaleX = scale, scaleY = scale))
            }
            else -> BadgeIcon(icon.vector())
        }
    }
}

@Composable
private fun BadgeIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Icon(icon, contentDescription = null, tint = NavyDark, modifier = modifier.size(46.dp))
}

@Composable
private fun BreathingIcon(icon: ImageVector) {
    val scale by rememberInfiniteTransition(label = "badge").animateFloat(
        initialValue = 1f,
        targetValue = PULSE_SCALE,
        animationSpec = infiniteRepeatable(tween(PULSE_MS), RepeatMode.Reverse),
        label = "badgeScale",
    )
    BadgeIcon(
        icon,
        Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    )
}

@Composable
private fun smoothLevel(level: Float, animated: Boolean): Float {
    val value by animateFloatAsState(level.coerceIn(0f, 1f), if (animated) tween(LEVEL_MS) else snap(), label = "level")
    return value
}

/** The microphone strip. Its height is the same in every state. */
@Composable
internal fun MicStrip(bar: MicBar) {
    val open = bar.kind == MicBarKind.OPEN
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .background(CardSurfaceElevated, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            if (open) Icons.Filled.Mic else Icons.Filled.MicOff,
            contentDescription = null,
            tint = if (open) AccentGreen else TextSecondary,
            modifier = Modifier.size(44.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                bar.label,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                color = if (open) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Track(smoothLevel(if (open) bar.level else 0f, animated), 12.dp, AccentGreen, CardBorder)
            Track(timeLeft(bar.closesAtMs, bar.windowMs, animated), 4.dp, TextPrimary, Color.Transparent)
        }
    }
}

private fun timeShare(closesAtMs: Long?, windowMs: Long): Float {
    if (closesAtMs == null || windowMs <= 0L) return 0f
    return ((closesAtMs - System.currentTimeMillis()).toFloat() / windowMs).coerceIn(0f, 1f)
}

/** The share of the listening window still left, 0 when nothing is being counted. */
@Composable
private fun timeLeft(closesAtMs: Long?, windowMs: Long, animated: Boolean): Float {
    var left by remember(closesAtMs, windowMs) { mutableFloatStateOf(timeShare(closesAtMs, windowMs)) }
    LaunchedEffect(closesAtMs, windowMs) {
        while (left > 0f) {
            delay(if (animated) COUNTDOWN_TICK_MS else COUNTDOWN_STATIC_TICK_MS)
            left = timeShare(closesAtMs, windowMs)
        }
    }
    return left
}

@Composable
private fun Track(share: Float, height: Dp, color: Color, background: Color) {
    Box(
        Modifier.fillMaxWidth().height(height).drawBehind {
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(background, cornerRadius = radius)
            if (share > 0f) drawRoundRect(color, size = Size(size.width * share, size.height), cornerRadius = radius)
        },
    )
}
