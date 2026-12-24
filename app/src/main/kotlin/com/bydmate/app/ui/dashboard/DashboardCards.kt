package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.data.remote.DynamicMetric
import com.bydmate.app.data.trips.TripCounterUi
import com.bydmate.app.ui.components.shrinkToWidth
import com.bydmate.app.ui.theme.*
import java.util.Locale

// ============================================================================
// AI Insight card — text-based, different from value-pair cards
// ============================================================================

@Composable
internal fun InsightCard(
    title: String?,
    summary: String?,
    borderColor: Color,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            if (title != null) borderColor.copy(alpha = 0.5f) else TextMuted.copy(alpha = 0.3f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("✦", fontSize = 16.sp, color = if (title != null) borderColor else TextMuted)
            Spacer(modifier = Modifier.width(8.dp))
            if (title != null) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        title,
                        color = borderColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (summary != null) {
                        Text(
                            summary,
                            color = borderColor.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Text(
                    stringResource(R.string.dashboard_insight_no_data),
                    color = TextMuted,
                    fontSize = 14.sp
                )
            }
        }
    }
}

// ============================================================================
// TRIP 1 / TRIP 2 counter button
// ============================================================================

/** TRIP card kilometres: one decimal, like the details dialog. */
internal fun formatTripCounterKm(km: Double?, locale: Locale = Locale.getDefault()): String =
    String.format(locale, "%.1f", km ?: 0.0)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TripCounterButton(
    label: String,
    ui: TripCounterUi?,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, AccentGreen.copy(alpha = 0.5f)),
        modifier = modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = AccentGreen, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CELL_GAP)) {
                ValueCell(formatTripCounterKm(ui?.km), stringResource(R.string.dashboard_unit_km), AccentGreen, Modifier.weight(1f))
                ValueCell("%.1f".format(ui?.kwh ?: 0.0), stringResource(R.string.dashboard_unit_kwh), AccentGreen, Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun BatteryCompactCard(
    sohText: String,
    sohColor: Color,
    tempText: String,
    tempColor: Color,
    voltageText: String,
    voltageColor: Color,
    cellDeltaText: String,
    cellDeltaColor: Color,
    insulationText: String,
    insulationColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(CELL_GAP)
        ) {
            ValueCell(value = sohText, label = "SoH", color = sohColor, modifier = Modifier.weight(1f))
            ValueCell(value = tempText, label = stringResource(R.string.dashboard_battery_temp_label), color = tempColor, modifier = Modifier.weight(1f))
            ValueCell(value = voltageText, label = stringResource(R.string.dashboard_battery_voltage_label), color = voltageColor, modifier = Modifier.weight(1f))
            ValueCell(value = cellDeltaText, label = stringResource(R.string.battery_health_cell_delta_label), color = cellDeltaColor, modifier = Modifier.weight(1f))
            ValueCell(value = insulationText, label = stringResource(R.string.dashboard_battery_insulation_label), color = insulationColor, modifier = Modifier.weight(1f))
        }
    }
}

/** DM-i only: tank level and the car's range on fuel, same shape as [BatteryCompactCard]. */
@Composable
internal fun FuelCompactCard(tankText: String, rangeText: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, AccentOrange.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(CELL_GAP)
        ) {
            ValueCell(value = tankText, label = stringResource(R.string.dashboard_fuel_tank), color = AccentOrange, modifier = Modifier.weight(1f))
            ValueCell(value = rangeText, label = stringResource(R.string.dashboard_fuel_range), color = TextPrimary, modifier = Modifier.weight(1f))
        }
    }
}

/** A figure over its caption; both stay on one line and shrink when the cell is too narrow. */
@Composable
internal fun ValueCell(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace, maxLines = 1, modifier = Modifier.shrinkToWidth())
        Text(label, color = TextMuted, fontSize = 14.sp, maxLines = 1, modifier = Modifier.shrinkToWidth())
    }
}

private val CELL_GAP = 6.dp

/**
 * The four period cards on a hybrid (#184): every figure is over all km of the period, the
 * way the instrument cluster's «Accumulated AEC» counts, except litres per 100, which divide by
 * the km of the trips that know their litres. Missing sums leave their subtitle out.
 */
@Composable
internal fun RowScope.HybridStatCards(state: DashboardUiState) {
    val tripCount = stringResource(R.string.dashboard_trip_count, state.tripCount)
    StatCard(
        stringResource(R.string.dashboard_stat_distance),
        stringResource(R.string.dashboard_stat_km_value, state.totalKm),
        state.periodHevKm?.let { stringResource(R.string.dashboard_distance_hev_subtitle, tripCount, it) } ?: tripCount,
        Color.White, Modifier.weight(1f),
    )
    StatCard(
        stringResource(R.string.dashboard_stat_energy),
        stringResource(R.string.dashboard_stat_kwh_value, state.totalKwh),
        state.periodLiters?.let { stringResource(R.string.dashboard_energy_fuel_subtitle, it) },
        AccentBlue, Modifier.weight(1f),
    )
    val litersPer100 = periodLitersPer100(state.periodLiters, state.periodLitersKm)
    if (litersPer100 != null) {
        StatCard(
            stringResource(R.string.dashboard_stat_consumption),
            stringResource(R.string.dashboard_consumption_fuel_value, litersPer100),
            if (state.avgConsumption > 0) stringResource(R.string.dashboard_consumption_elec_subtitle, state.avgConsumption) else null,
            AccentOrange, Modifier.weight(1f),
        )
    } else {
        StatCard(
            stringResource(R.string.dashboard_stat_consumption),
            "—",
            if (state.avgConsumption > 0) "%.1f/100".format(state.avgConsumption) else null,
            TextSecondary, Modifier.weight(1f),
        )
    }
    StatCard(
        stringResource(R.string.dashboard_stat_cost),
        "%.2f %s".format(state.totalCost, state.currencySymbol),
        state.periodFuelCost?.let {
            stringResource(R.string.dashboard_cost_split_subtitle, state.periodElecCost ?: 0.0, it)
        },
        AccentGreen, Modifier.weight(1f),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DynamicsRow(metric: DynamicMetric) {
    val changeColor = when (metric.sentiment) {
        "good" -> AccentGreen
        "bad" -> SocRed
        else -> TextMuted
    }
    val arrow = when {
        metric.changePct == null -> ""
        metric.changePct > 0 -> "▲"
        metric.changePct < 0 -> "▼"
        else -> ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // A value that does not fit goes to the next line whole, never split from its unit.
        FlowRow(
            modifier = Modifier.weight(1f).padding(end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                metric.label,
                color = TextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.width(110.dp).align(Alignment.CenterVertically)
            )
            Text(
                metric.current,
                modifier = Modifier.align(Alignment.CenterVertically),
                color = TextPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
            metric.previous?.let {
                Text(
                    "\u2190 $it",
                    modifier = Modifier.align(Alignment.CenterVertically),
                    color = TextMuted,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
        if (metric.changePct != null) {
            Text(
                "$arrow${"%.0f".format(kotlin.math.abs(metric.changePct))}%",
                color = changeColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

// Highlight numbers in insight text with amber color, bold text before first dash
@Composable
internal fun StyledInsightText(text: String, bulletColor: Color) {
    val numberPattern = Regex("""(\d+[.,]\d+|\d+)(%| кВт·год(?:/100(?: ?км)?)?| кВтч?/ч| кВтч?/100км| кВтч?| км/ч| км| мВ|°C)?""")
    val annotated = buildAnnotatedString {
        var lastEnd = 0
        // Bold: text before first " —" or " —"
        val dashIdx = text.indexOf(" — ").takeIf { it > 0 }
            ?: text.indexOf(" — ").takeIf { it > 0 }
        if (dashIdx != null && dashIdx < 40) {
            withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.SemiBold)) {
                append(text.substring(0, dashIdx))
            }
            lastEnd = dashIdx
        }
        // Highlight numbers
        val remaining = text.substring(lastEnd)
        var rLastEnd = 0
        for (match in numberPattern.findAll(remaining)) {
            if (match.range.first > rLastEnd) {
                withStyle(SpanStyle(color = TextSecondary)) {
                    append(remaining.substring(rLastEnd, match.range.first))
                }
            }
            val num = match.value
            // Only highlight if it looks like a real metric (has digits)
            if (num.any { it.isDigit() } && num.length > 1) {
                withStyle(SpanStyle(color = SocYellow, fontFamily = FontFamily.Monospace, fontSize = 14.sp)) {
                    append(num)
                }
            } else {
                withStyle(SpanStyle(color = TextSecondary)) {
                    append(num)
                }
            }
            rLastEnd = match.range.last + 1
        }
        if (rLastEnd < remaining.length) {
            withStyle(SpanStyle(color = TextSecondary)) {
                append(remaining.substring(rLastEnd))
            }
        }
    }
    Text(annotated, fontSize = 14.sp, lineHeight = 20.sp)
}
