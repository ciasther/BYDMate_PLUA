package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.data.nativestack.VehicleKind
import com.bydmate.app.ui.components.TripCard
import com.bydmate.app.ui.components.shrinkToWidth
import com.bydmate.app.ui.components.tripColumnsArrangement
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.ui.trips.columnWeights

/**
 * Recent trips. With a bounded [listModifier] only whole rows that fit are shown; in a scrolling
 * column the list takes its natural height.
 */
@Composable
internal fun TripsSection(state: DashboardUiState, listModifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.dashboard_recent_trips_title),
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth()
    )
    // DM-i adds the litres column between kWh and /100; EV keeps six weights.
    val showFuel = state.vehicleKind == VehicleKind.HYBRID
    val showDuration = !isThirdOfScreen()
    val weights = columnWeights(state.vehicleKind).filterIndexed { i, _ -> showDuration || i != 1 }
    val captions = listOfNotNull(
        stringResource(R.string.dashboard_col_time),
        if (showDuration) stringResource(R.string.dashboard_col_duration) else null,
        stringResource(R.string.dashboard_unit_km),
        stringResource(R.string.dashboard_unit_kwh),
        if (showFuel) stringResource(R.string.dashboard_unit_liters) else null,
        stringResource(R.string.dashboard_col_per100),
        state.currencySymbol,
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = tripColumnsArrangement(showDuration),
    ) {
        captions.forEachIndexed { i, caption ->
            Text(
                caption, color = TextMuted, fontSize = 14.sp, maxLines = 1,
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                modifier = Modifier.weight(weights[i]).shrinkToWidth(),
            )
        }
    }
    if (state.recentTrips.isEmpty()) {
        Text(
            text = stringResource(R.string.dashboard_empty_no_trips),
            color = TextSecondary,
            fontSize = 16.sp,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            fontWeight = FontWeight.Medium
        )
        return
    }
    // The bottom padding matches the left column's, so the last row ends level with the TRIP cards.
    WholeRowsColumn(
        rowSpacing = 4.dp,
        maxRows = DASHBOARD_TRIP_ROWS,
        modifier = listModifier.padding(bottom = 4.dp),
    ) {
        state.recentTrips.forEach { trip ->
            TripCard(
                trip = trip,
                onClick = { },
                currencySymbol = state.currencySymbol,
                verticalPadding = 6.dp,
                showFuel = showFuel,
                showDuration = showDuration,
            )
        }
    }
}

private const val DASHBOARD_TRIP_ROWS = 6

/**
 * Vertical list of at most [maxRows] rows that only shows rows which fit completely within the
 * available height; a row cut in half by the bottom edge is never shown. When the list is full
 * (capped by [maxRows] or by the height), the height left over is shared out among the rows so
 * the last one ends exactly at the bottom edge. Rows keep [rowSpacing] between them.
 */
@Composable
private fun WholeRowsColumn(
    rowSpacing: Dp,
    maxRows: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Rows are measured twice: once at their natural height to pick the count, then at the fitted
    // height. A measurable can be measured only once per pass, hence two subcompositions.
    SubcomposeLayout(modifier) { constraints ->
        val spacingPx = rowSpacing.roundToPx()
        val width = constraints.maxWidth
        val natural = subcompose(WholeRowsSlot.Natural, content)
            .take(maxRows)
            .map { it.measure(Constraints(maxWidth = width)).height }
        val heights = fitWholeRows(natural, spacingPx, constraints.maxHeight, maxRows)
        val placeables = subcompose(WholeRowsSlot.Fitted, content)
            .zip(heights) { measurable, h -> measurable.measure(Constraints(maxWidth = width, minHeight = h, maxHeight = h)) }
        val usedHeight = heights.sum() + spacingPx * (heights.size - 1).coerceAtLeast(0)
        layout(width, constraints.constrainHeight(usedHeight)) {
            var y = 0
            placeables.forEach { placeable ->
                placeable.place(0, y)
                y += placeable.height + spacingPx
            }
        }
    }
}

private enum class WholeRowsSlot { Natural, Fitted }

/**
 * Heights of the rows [WholeRowsColumn] shows, given their [naturalHeights], the [spacing] between
 * them and the [availableHeight] ([Constraints.Infinity] when unbounded). Takes as many whole rows
 * as fit, at most [maxRows]. When the list is full ([maxRows] rows, or fewer because the height
 * ran out), the leftover is spread over the shown rows so they fill [availableHeight] exactly; the
 * first rows take the remainder pixels. A list shorter than [maxRows] that fits entirely keeps its
 * natural heights, and so does an unbounded one.
 */
internal fun fitWholeRows(naturalHeights: List<Int>, spacing: Int, availableHeight: Int, maxRows: Int): List<Int> {
    val candidates = naturalHeights.take(maxRows)
    if (availableHeight == Constraints.Infinity) return candidates
    var count = 0
    var used = 0
    for (height in candidates) {
        val next = used + (if (count > 0) spacing else 0) + height
        if (next > availableHeight) break
        used = next
        count++
    }
    if (count == 0) return emptyList()
    if (count == candidates.size && count < maxRows) return candidates
    val leftover = availableHeight - used
    val extra = leftover / count
    val remainder = leftover % count
    return candidates.take(count).mapIndexed { i, height -> height + extra + if (i < remainder) 1 else 0 }
}
