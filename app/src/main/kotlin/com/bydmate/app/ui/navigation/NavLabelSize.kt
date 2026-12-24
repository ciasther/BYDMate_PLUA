package com.bydmate.app.ui.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One text size for the whole bar at which every one of [labels] fits its tab; null when only the icons do. */
@Composable
internal fun rememberNavLabelSize(labels: List<String>): TextUnit? {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val barWidth = LocalConfiguration.current.screenWidthDp.dp
    return remember(labels, measurer, style, density, barWidth) {
        // The tabs share the bar in equal parts, 8 dp apart, with 4 dp free on each side of a label.
        val tab = (barWidth - 8.dp * (labels.size - 1)) / labels.size
        fun fits(size: TextUnit, room: Dp) = labels.all {
            measurer.measure(it, style.copy(fontSize = size), softWrap = false, maxLines = 1).size.width <= with(density) { room.toPx() }
        }
        // The last resort before bare icons: the smallest text over the whole tab.
        LABEL_SP.firstOrNull { fits(it, tab - 8.dp) } ?: LABEL_SP.last().takeIf { fits(it, tab) }
    }
}

private val LABEL_SP = listOf(14.sp, 13.sp, 12.sp, 11.sp)
