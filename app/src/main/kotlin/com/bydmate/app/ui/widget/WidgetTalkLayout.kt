package com.bydmate.app.ui.widget

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.bydmate.app.ui.assist.AssistEntry
import com.bydmate.app.ui.assist.TalkStatus
import com.bydmate.app.ui.assist.TalkTone
import com.bydmate.app.ui.assist.talkStatusFlow
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.voice.VoiceController
import kotlin.math.ceil

/** Geometry of the microphone to the right of the widget panel. Design dp, before the user's scale. */
internal object WidgetTalkLayout {
    const val GAP_DP = 8
    private const val MIN_TOUCH_DP = 76f

    /** Never smaller than 76 dp on screen while it still fits the panel's height. */
    fun micDp(scale: Float): Int =
        ceil(MIN_TOUCH_DP / scale).toInt().coerceIn(MIN_TOUCH_DP.toInt(), WidgetButtonLayout.PANEL_HEIGHT_DP)

    fun widthDp(scale: Float, withMic: Boolean): Int =
        WidgetButtonLayout.PANEL_WIDTH_DP + if (withMic) GAP_DP + micDp(scale) else 0

    /** The panel's share of a view [viewWidth] px wide: the tap zones are counted on it alone. */
    fun panelWidthPx(viewWidth: Int, scale: Float, withMic: Boolean): Int =
        viewWidth * WidgetButtonLayout.PANEL_WIDTH_DP / widthDp(scale, withMic)
}

/** The widget panel with the microphone beside it; [status] null = the assistant is off, panel only.
 *  Touches are handled by the widget's own listener, so the microphone can be dragged by too. */
@Composable
internal fun WidgetWithTalk(status: TalkStatus?, alpha: Float, scaleFactor: Float, panel: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        panel()
        if (status != null) {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density * scaleFactor, base.fontScale)) {
                Spacer(Modifier.width(WidgetTalkLayout.GAP_DP.dp))
                TalkMic(status, WidgetTalkLayout.micDp(scaleFactor), alpha)
            }
        }
    }
}

@Composable
private fun TalkMic(status: TalkStatus, sizeDp: Int, alpha: Float) {
    // At rest a dark disc with a green microphone; in a conversation the disc takes the turn's colour.
    val resting = status.tone == TalkTone.OFF
    Box(
        modifier = Modifier
            .alpha(alpha.coerceIn(0.3f, 1.0f))
            .size(sizeDp.dp)
            .background(if (resting) CardSurface else status.tone.color, CircleShape)
            .border(3.dp, if (resting) AccentGreen else status.tone.color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = status.icon,
            contentDescription = stringResource(status.title),
            tint = if (resting) AccentGreen else NavyDark,
            modifier = Modifier.size((sizeDp / 2).dp),
        )
    }
}

/** The microphone appears only for a driver who has the assistant switched on. */
internal fun widgetTalkEnabled(context: Context): Boolean =
    runCatching { AssistEntry.of(context).assistStarter().isEnabled() }.getOrDefault(false)

internal suspend fun collectTalkStatus(voice: VoiceController, onStatus: (TalkStatus) -> Unit) =
    talkStatusFlow(voice.state, voice.mic, voice.listening).collect { onStatus(it) }
