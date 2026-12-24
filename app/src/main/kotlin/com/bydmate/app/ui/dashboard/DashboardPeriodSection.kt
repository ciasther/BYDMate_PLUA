package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.data.nativestack.VehicleKind
import com.bydmate.app.ui.components.consumptionColor
import com.bydmate.app.ui.components.shrinkToLongestWord
import com.bydmate.app.ui.components.shrinkToWidth
import com.bydmate.app.ui.theme.AccentBlue
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextSecondary

/** The period filter and the four figures of the chosen period. */
@Composable
internal fun PeriodSection(state: DashboardUiState, onPeriod: (DashboardPeriod) -> Unit) {
    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier.fillMaxWidth().fadingEdges(scrollState).horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PERIOD_LABELS.forEach { (period, label) ->
            DashboardPeriodChip(stringResource(label), state.period == period) { onPeriod(period) }
        }
    }
    // Equal heights, also when one subtitle takes a second line.
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (state.vehicleKind == VehicleKind.HYBRID) {
            HybridStatCards(state)
        } else {
            StatCard(stringResource(R.string.dashboard_stat_distance), stringResource(R.string.dashboard_stat_km_value, state.totalKm), stringResource(R.string.dashboard_trip_count, state.tripCount), Color.White, Modifier.weight(1f))
            StatCard(stringResource(R.string.dashboard_stat_energy), stringResource(R.string.dashboard_stat_kwh_value, state.totalKwh), null, AccentBlue, Modifier.weight(1f))
            val consColor = if (state.avgConsumption > 0) consumptionColor(state.avgConsumption) else TextSecondary
            StatCard(stringResource(R.string.dashboard_stat_consumption), if (state.avgConsumption > 0) "%.1f/100".format(state.avgConsumption) else "—", null, consColor, Modifier.weight(1f))
            StatCard(stringResource(R.string.dashboard_stat_cost), "%.2f %s".format(state.totalCost, state.currencySymbol), null, AccentGreen, Modifier.weight(1f))
        }
    }
}

private val PERIOD_LABELS = listOf(
    DashboardPeriod.TODAY to R.string.dashboard_period_day,
    DashboardPeriod.WEEK to R.string.dashboard_period_week,
    DashboardPeriod.MONTH to R.string.dashboard_period_month,
    DashboardPeriod.YEAR to R.string.dashboard_period_year,
    DashboardPeriod.ALL to R.string.dashboard_period_all,
)

@Composable
private fun DashboardPeriodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 16.sp, maxLines = 1) },
        modifier = Modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(8.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AccentGreen,
            selectedLabelColor = NavyDark,
            containerColor = CardSurface,
            labelColor = TextSecondary
        ),
        border = FilterChipDefaults.filterChipBorder(
            borderColor = Color.Transparent,
            selectedBorderColor = Color.Transparent,
            enabled = true,
            selected = selected
        )
    )
}

@Composable
internal fun StatCard(
    title: String,
    value: String,
    subtitle: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        modifier = modifier.fillMaxHeight()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(title, color = TextSecondary, fontSize = 14.sp, maxLines = 1, modifier = Modifier.shrinkToWidth())
            Text(value, color = accentColor, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, maxLines = 1, modifier = Modifier.shrinkToWidth())
            // A third of the screen is too narrow even for a number with its unit: there any space may break the line.
            val tiny = isThirdOfScreen()
            Text(if (tiny) subtitle.orEmpty() else breakAtSeparators(subtitle.orEmpty()), color = TextMuted,
                fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = if (tiny) 3 else 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.shrinkToLongestWord())
        }
    }
}

/** The narrowest split window. */
@Composable
internal fun isThirdOfScreen(): Boolean = LocalConfiguration.current.screenWidthDp < 480

/** Lets a line break only after "·" or "+", so a number stays with its unit. */
internal fun breakAtSeparators(text: String): String =
    text.replace(' ', NBSP).replace("·$NBSP", "· ").replace("+$NBSP", "+ ")

private const val NBSP = '\u00A0'
