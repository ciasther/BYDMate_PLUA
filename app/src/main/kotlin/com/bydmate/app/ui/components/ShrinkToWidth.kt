package com.bydmate.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * For a one-line text (maxLines = 1): when the slot is narrower than the line, the whole line is
 * drawn smaller instead of being wrapped or cut, so a number never parts from its unit.
 */
fun Modifier.shrinkToWidth(): Modifier = layout { measurable, constraints ->
    val line = measurable.measure(constraints.copy(maxWidth = Constraints.Infinity))
    val scale = shrinkScale(line.width, constraints.maxWidth)
    layout((line.width * scale).roundToInt(), line.height) {
        if (scale == 1f) {
            line.place(0, 0)
        } else {
            line.placeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
        }
    }
}

/** For a text of several lines: drawn smaller when its longest word is wider than the slot, so no word is broken. */
fun Modifier.shrinkToLongestWord(): Modifier = layout { measurable, constraints ->
    val word = measurable.minIntrinsicWidth(Constraints.Infinity)
    val scale = shrinkScale(word, constraints.maxWidth)
    val text = measurable.measure(constraints.copy(minWidth = 0, maxWidth = maxOf(word, constraints.maxWidth)))
    layout((text.width * scale).roundToInt(), text.height) {
        text.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0.5f)
        }
    }
}

/** 1 while [width] fits [available] ([Constraints.Infinity] when unbounded), else the factor that makes it fit. */
internal fun shrinkScale(width: Int, available: Int): Float =
    if (available == Constraints.Infinity || width <= available) 1f else available / width.toFloat()
