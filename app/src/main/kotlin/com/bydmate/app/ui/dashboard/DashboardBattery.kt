package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingFlat
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.data.nativestack.VehicleKind
import com.bydmate.app.domain.calculator.Trend
import com.bydmate.app.ui.components.consumptionColor
import com.bydmate.app.ui.components.shrinkToWidth
import com.bydmate.app.ui.tech.cellDeltaColor
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.SocYellow
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.ui.widget.TRIP_DISTANCE_TREND_THRESHOLD_KM
import com.bydmate.app.ui.widget.formatDurationShort
import com.bydmate.app.ui.widget.formatTripKm
import kotlinx.coroutines.delay

/** The faint car drawn behind the battery part of the dashboard. */
@Composable
internal fun GhostCar(modifier: Modifier) {
    Image(
        painter = painterResource(R.drawable.leopard3),
        contentDescription = null,
        modifier = modifier.graphicsLayer { alpha = 0.06f },
        contentScale = ContentScale.Fit,
        alignment = Alignment.Center
    )
}

/**
 * Two symmetric rows of widget-style stats under the SOC gauge (mirrors FloatingWidgetView):
 *   duration | odometer | inside temp
 *   trip km  | range    | consumption + trend
 */
@Composable
internal fun LiveStats(state: DashboardUiState) {
    val context = LocalContext.current
    // Live-ticking duration text (refresh every 15s, like in widget).
    var durationText by remember { mutableStateOf(formatDurationShort(context, state.sessionStartedAt)) }
    LaunchedEffect(state.sessionStartedAt) {
        while (true) {
            durationText = formatDurationShort(context, state.sessionStartedAt)
            delay(15_000L)
        }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        StatsRow(
            start = { CornerStat(icon = Icons.Outlined.Schedule, text = durationText) },
            center = {
                Text(
                    text = stringResource(R.string.plua_start_odometer, state.odometer?.let { "%.1f".format(it) } ?: "—"),
                    color = TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    modifier = Modifier.shrinkToWidth(),
                )
            },
            end = {
                CornerStat(
                    icon = Icons.Outlined.DirectionsCar,
                    text = formatCabinOutside(state.insideTemp, state.exteriorTemp),
                    iconLast = true,
                )
            },
        )
        StatsRow(
            start = { CornerStat(icon = Icons.Outlined.Route, text = formatTripKm(context, state.tripDistanceKm)) },
            center = { RangeStat(state) },
            end = { ConsumptionStat(state) },
        )
    }
}

@Composable
private fun StatsRow(start: @Composable () -> Unit, center: @Composable () -> Unit, end: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { start() }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { center() }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { end() }
    }
}

@Composable
private fun RangeStat(state: DashboardUiState) {
    // DM-i: the car's own range on battery; our SOC-based estimate means nothing there.
    val hybrid = state.vehicleKind == VehicleKind.HYBRID
    val rangeText = if (hybrid) state.evRangeKm?.let { "~$it" } ?: "—"
        else state.estimatedRangeKm?.let { "~${"%.0f".format(it)}" } ?: "—"
    val labelRes = if (hybrid) R.string.dashboard_range_label_battery else R.string.dashboard_range_label
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // The figure and its unit shrink together.
        Row(modifier = Modifier.shrinkToWidth(), verticalAlignment = Alignment.Bottom) {
            Text(rangeText, color = AccentGreen, fontSize = 32.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, maxLines = 1)
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.dashboard_unit_km), color = AccentGreen.copy(alpha = 0.7f), fontSize = 18.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
        }
        Text(stringResource(labelRes), color = TextMuted, fontSize = 14.sp, maxLines = 1, modifier = Modifier.shrinkToWidth())
    }
}

@Composable
private fun ConsumptionStat(state: DashboardUiState) {
    // Trend logic mirrors widget: suppress arrow within first 300m of session.
    val effectiveTrend = if (
        state.sessionStartedAt != null &&
        (state.tripDistanceKm ?: 0.0) < TRIP_DISTANCE_TREND_THRESHOLD_KM
    ) Trend.NONE else state.consumptionTrend
    val trendColor = when (effectiveTrend) {
        Trend.DOWN -> AccentGreen
        Trend.UP -> SocYellow
        Trend.FLAT -> TextPrimary
        Trend.NONE -> TextMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (effectiveTrend != Trend.NONE) {
            Icon(
                imageVector = when (effectiveTrend) {
                    Trend.DOWN -> Icons.Outlined.TrendingDown
                    Trend.UP -> Icons.Outlined.TrendingUp
                    else -> Icons.Outlined.TrendingFlat
                },
                contentDescription = null,
                tint = trendColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = state.consumption?.let { "%.1f".format(it) } ?: "—",
            fontSize = 18.sp,
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false).shrinkToWidth(),
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            // Number colour is decoupled from the trend: it always reflects
            // the consumption magnitude (consumptionColor). Trend direction is
            // conveyed solely by the arrow above, which hides on Trend.NONE.
            // Fixes the mid-trip "grey number" report where a momentary
            // Trend.NONE greyed out a number that was still updating.
            color = state.consumption?.let { consumptionColor(it) } ?: TextMuted,
        )
    }
}

/** Insight, battery health, fuel (DM-i) and the TRIP counters. */
@Composable
internal fun HealthCards(
    state: DashboardUiState,
    onOpenInsight: () -> Unit,
    onOpenTechPanel: () -> Unit,
    onOpenFuel: () -> Unit,
    onTripTap: (Int) -> Unit,
    onTripReset: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        InsightCard(
            title = state.insightTitle,
            summary = state.insightSummary,
            borderColor = statusColor(state.effectiveInsightTone),
            onClick = onOpenInsight
        )
        // Battery card: SoH | battery temp | 12 V | cell delta | insulation
        val sohStatus = when {
            (state.currentSoh ?: 100f) < 80f -> "critical"
            (state.currentSoh ?: 100f) < 90f -> "warning"
            else -> "ok"
        }
        val sohColor = statusColor(sohStatus)
        val tempColor = statusColor(state.batteryHealthStatus)
        val voltageColor = statusColor(state.voltage12vStatus)
        // МОм: ≥1 healthy, 0.5-1 watch, <0.5 the pack is leaking to the body.
        val insulationMohm = state.insulationKohm?.let { it / 1000.0 }
        val insulationStatus = when {
            insulationMohm == null -> "ok"
            insulationMohm >= 1.0 -> "ok"
            insulationMohm >= 0.5 -> "warning"
            else -> "critical"
        }
        val insulationColor = if (insulationMohm == null) TextPrimary else statusColor(insulationStatus)
        // batteryHealthStatus already folds in the cell delta (same 50/90 mV
        // thresholds as the cell colour), so the border only gains insulation here.
        val worstColor = when {
            sohStatus == "critical" ||
                state.batteryHealthStatus == "critical" ||
                state.voltage12vStatus == "critical" ||
                insulationStatus == "critical" -> SocRed
            sohStatus == "warning" ||
                state.batteryHealthStatus == "warning" ||
                state.voltage12vStatus == "warning" ||
                insulationStatus == "warning" -> SocYellow
            else -> AccentGreen
        }
        BatteryCompactCard(
            sohText = state.currentSoh?.let { "%.0f%%".format(it) } ?: "—",
            sohColor = sohColor,
            tempText = state.avgBatTemp?.let { "${it}°" } ?: "—",
            tempColor = tempColor,
            voltageText = state.voltage12v?.let { stringResource(R.string.dashboard_voltage_value, it) } ?: "—",
            voltageColor = voltageColor,
            cellDeltaText = state.cellVoltageDelta
                ?.let { stringResource(R.string.tech_value_mv, Math.round(it * 1000.0).toInt()) } ?: "—",
            cellDeltaColor = cellDeltaColor(state.cellVoltageDelta, state.soc),
            insulationText = insulationMohm
                ?.let { stringResource(R.string.tech_value_mohm, it) } ?: "—",
            insulationColor = insulationColor,
            borderColor = worstColor,
            onClick = onOpenTechPanel
        )
        if (state.vehicleKind == VehicleKind.HYBRID) {
            FuelCompactCard(
                tankText = state.fuelPercent?.let { "$it%" } ?: "—",
                rangeText = state.fuelRangeKm
                    ?.let { "$it ${stringResource(R.string.dashboard_unit_km)}" } ?: "—",
                onClick = onOpenFuel,
            )
            EnergyFlowCard(energyFlowUi(state.workMode, state.batteryPowerW, state.engineRpm))
        }
        // TRIP 1 / TRIP 2 resettable counters row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TripCounterButton(stringResource(R.string.dashboard_trip1_label), state.trip1,
                Modifier.weight(1f),
                onClick = { onTripTap(1) },
                onLongClick = { onTripReset(1) })
            TripCounterButton(stringResource(R.string.dashboard_trip2_label), state.trip2,
                Modifier.weight(1f),
                onClick = { onTripTap(2) },
                onLongClick = { onTripReset(2) })
        }
    }
}

/** Colour of an "ok" / "warning" / "critical" reading. */
internal fun statusColor(status: String): Color = when (status) {
    "critical" -> SocRed
    "warning" -> SocYellow
    else -> AccentGreen
}

/**
 * Cabin and outside temperature in the one slot the car icon already owns (#210): «22° / 8°»,
 * cabin first. Without an outside reading the slot shows the cabin alone, exactly as before,
 * so a car that does not report it loses nothing. Numbers only — the row carries no words.
 */
internal fun formatCabinOutside(inside: Int?, outside: Int?): String = when {
    inside == null && outside == null -> "—"
    outside == null -> "$inside°"
    inside == null -> "— / $outside°"
    else -> "$inside° / $outside°"
}

/**
 * Compact widget-style stat under the gauge, like IconText in FloatingWidgetView: a muted icon
 * and a monospace value. [iconLast] puts the value before the icon for the right-hand side.
 */
@Composable
private fun CornerStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconLast: Boolean = false,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!iconLast) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            fontSize = 16.sp,
            fontFamily = FontFamily.Monospace,
            color = TextPrimary,
            maxLines = 1,
            modifier = Modifier.weight(1f, fill = false).shrinkToWidth(),
        )
        if (iconLast) {
            Spacer(Modifier.width(5.dp))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
