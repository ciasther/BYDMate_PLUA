package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Fades the side of a horizontally scrolling row where there is more to see; goes before the scroll. */
internal fun Modifier.fadingEdges(state: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val edge = Size(FADE_WIDTH.toPx().coerceAtMost(size.width), size.height)
            val right = size.width - edge.width
            if (state.canScrollBackward) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = edge.width),
                    size = edge, blendMode = BlendMode.DstIn,
                )
            }
            if (state.canScrollForward) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = right, endX = size.width),
                    topLeft = Offset(right, 0f), size = edge, blendMode = BlendMode.DstIn,
                )
            }
        }

private val FADE_WIDTH = 48.dp
