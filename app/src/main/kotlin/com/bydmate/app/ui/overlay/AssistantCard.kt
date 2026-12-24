package com.bydmate.app.ui.overlay

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardBorder
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.SocYellow
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.ui.theme.WithAppFontScale

private const val TONE_FADE_MS = 200
private const val BODY_LINE_SP = 40
// A little over five lines: the cut sixth one tells there is more to scroll.
private const val BODY_MAX_LINES = 5.4f
private val CARD_SHAPE = RoundedCornerShape(24.dp)
private val BUTTON_SHAPE = RoundedCornerShape(16.dp)
private val BUTTON_HEIGHT = 80.dp
private val BUTTON_SIDE_PADDING = 12.dp
private val BUTTON_TEXT_SP = listOf(26, 24, 22, 20)
private const val BUTTON_MAX_LINES = 3
private val PADDING = 16.dp
private val GAP = 12.dp
private const val HEARD_LINE_SP = 32
private val HEARD_GAP = 6.dp
// Above buttons the text gets the room of a phrase and this many lines, so short answers do not move them.
private const val BODY_MIN_LINES = 2

/** The assistant card from plain data. [headerModifier] carries the drag gesture, [textScale] the in-app text size. */
@Composable
internal fun AssistantCard(
    model: CardModel,
    onAction: (CardAction) -> Unit,
    headerModifier: Modifier = Modifier,
    textScale: Float = 1f,
) {
    val accent by animateColorAsState(model.tone.color, tween(TONE_FADE_MS), label = "cardAccent")
    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .fillMaxWidth()
            .background(CardSurface, CARD_SHAPE)
            .border(4.dp, accent, CARD_SHAPE)
            .padding(PADDING),
        verticalArrangement = Arrangement.spacedBy(GAP),
    ) {
        Header(model, accent, onAction, headerModifier)
        model.mic?.let { MicStrip(it) }
        // Buttons keep the room for text above them even without any, so they stay put when it comes.
        if (model.heard != null || model.body != null || model.buttonRows.isNotEmpty()) Content(model, textScale)
        Buttons(model.buttonRows, onAction)
    }
}

@Composable
private fun Header(model: CardModel, accent: Color, onAction: (CardAction) -> Unit, modifier: Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = BUTTON_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GAP),
    ) {
        StateBadge(model.icon, accent, model.mic?.level ?: 0f)
        Text(
            model.title,
            modifier = Modifier.weight(1f),
            fontSize = 34.sp,
            lineHeight = 38.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Button(
            onClick = { onAction(CardAction.End) },
            modifier = Modifier.heightIn(min = BUTTON_HEIGHT),
            shape = BUTTON_SHAPE,
            colors = ButtonDefaults.buttonColors(containerColor = CardBorder, contentColor = TextPrimary),
            contentPadding = PaddingValues(horizontal = 18.dp),
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(8.dp))
            Text(model.endLabel, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun ColumnScope.Content(model: CardModel, textScale: Float) {
    // The only weighted part: everything else is measured first, so a long text scrolls instead of
    // pushing the buttons off the screen.
    Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
        // Only this text follows the in-app size, and never below the sizes a driver can read.
        WithAppFontScale(textScale.coerceAtLeast(1f)) {
            val room = with(LocalDensity.current) { (HEARD_LINE_SP + BODY_LINE_SP * BODY_MIN_LINES).sp.toDp() } + HEARD_GAP
            val minHeight = if (model.buttonRows.isEmpty()) 0.dp else room
            Column(Modifier.heightIn(min = minHeight), verticalArrangement = Arrangement.spacedBy(HEARD_GAP)) {
                model.heard?.let {
                    Text(it, fontSize = 26.sp, lineHeight = HEARD_LINE_SP.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                model.body?.let { Body(it, model.title) }
            }
        }
    }
}

@Composable
private fun ColumnScope.Body(text: String, title: String) {
    val maxHeight = with(LocalDensity.current) { (BODY_LINE_SP * BODY_MAX_LINES).sp.toDp() }
    // A new state starts at the top of its text; an answer that grows keeps its place.
    val scroll = key(title) { rememberScrollState() }
    Box(Modifier.weight(1f, fill = false).heightIn(max = maxHeight).verticalScroll(scroll)) {
        Text(text, fontSize = 32.sp, lineHeight = BODY_LINE_SP.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
    }
}

@Composable
private fun Buttons(rows: List<List<CardButton?>>, onAction: (CardAction) -> Unit) {
    if (rows.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    BoxWithConstraints {
        val rowWidth = maxWidth
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            for (row in rows) {
                val labelWidth = (rowWidth - GAP * (row.size - 1)) / row.size - BUTTON_SIDE_PADDING * 2
                val labelWidthPx = with(LocalDensity.current) { labelWidth.toPx().toInt() - 1 }.coerceAtLeast(0)
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                ) {
                    for (button in row) {
                        if (button == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            // Keyed by the action: a press begun on a replaced button dies with it.
                            key(button.action) {
                                val label = remember(button.label, labelWidthPx, style, measurer) {
                                    buttonLabelStyle(measurer, button.label, style, labelWidthPx)
                                }
                                ActionButton(button, label, Modifier.weight(1f).fillMaxHeight()) { onAction(button.action) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The largest text size that shows the whole [label]: two lines at the usual size, three at the smaller ones. */
private fun buttonLabelStyle(measurer: TextMeasurer, label: String, base: TextStyle, width: Int): TextStyle {
    val styles = BUTTON_TEXT_SP.map { base.copy(fontSize = it.sp, lineHeight = (it + 4).sp) }
    return styles.firstOrNull { style ->
        val lines = if (style == styles.first()) 2 else BUTTON_MAX_LINES
        val text = measurer.measure(label, style, maxLines = lines, constraints = Constraints(maxWidth = width))
        // The second condition: no word is broken in the middle.
        !text.hasVisualOverflow && text.multiParagraph.minIntrinsicWidth <= width
    } ?: styles.last()
}

@Composable
private fun ActionButton(button: CardButton, labelStyle: TextStyle, modifier: Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = BUTTON_HEIGHT),
        shape = BUTTON_SHAPE,
        colors = ButtonDefaults.buttonColors(
            containerColor = when (button.tone) {
                ButtonTone.GO -> AccentGreen
                ButtonTone.NEUTRAL -> CardBorder
                ButtonTone.OPTION -> CardSurfaceElevated
            },
            contentColor = if (button.tone == ButtonTone.GO) NavyDark else TextPrimary,
        ),
        border = if (button.tone == ButtonTone.OPTION) BorderStroke(2.dp, SocYellow) else null,
        contentPadding = PaddingValues(horizontal = BUTTON_SIDE_PADDING, vertical = 8.dp),
    ) {
        Text(
            button.label,
            style = labelStyle,
            maxLines = BUTTON_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
