package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.bydmate.app.R
import com.bydmate.app.data.autoservice.AdbVerdict
import com.bydmate.app.ui.components.AdbVerdictDialog
import com.bydmate.app.ui.components.SocGauge
import com.bydmate.app.ui.components.adbVerdictColor
import com.bydmate.app.ui.components.adbVerdictText
import com.bydmate.app.ui.components.rememberSocGaugeMinSize
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.NavyDeep
import com.bydmate.app.ui.theme.SocYellow
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import kotlin.math.ceil

@Composable
fun DashboardScreen(
    onOpenTechPanel: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTariffPeriods: () -> Unit,
    onOpenVoiceHelp: () -> Unit,
    onOpenAssistantSetup: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // The verdict the dialog was opened for; cleared when the problem goes away so the dialog
    // cannot pop up by itself the next time a verdict appears.
    var openAdbVerdict by remember { mutableStateOf<AdbVerdict?>(null) }
    var fuelExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(state.adbVerdict) {
        if (state.adbVerdict == null || state.adbVerdict == AdbVerdict.OK) openAdbVerdict = null
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refresh()
        }
    }

    val talk: @Composable () -> Unit = { TalkCard(onOpenHelp = onOpenVoiceHelp, onOpenSetup = onOpenAssistantSetup) }
    val health: @Composable () -> Unit = {
        HealthCards(
            state = state,
            onOpenInsight = { viewModel.toggleInsightExpanded() },
            onOpenTechPanel = onOpenTechPanel,
            onOpenFuel = { fuelExpanded = true },
            onTripTap = { viewModel.toggleTripExpanded(it) },
            onTripReset = { viewModel.resetTripCounter(it) },
        )
    }
    val period: @Composable () -> Unit = { PeriodSection(state, onPeriod = { viewModel.setPeriod(it) }) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyDark, NavyDeep)))
    ) {
        val oneColumn = maxWidth < ONE_COLUMN_BELOW
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
            TopBar(
                isServiceRunning = state.isServiceRunning,
                vehicleDataConnected = state.vehicleDataConnected,
                adbVerdict = state.adbVerdict,
                adbChecking = state.adbChecking,
                onAdbTap = { openAdbVerdict = state.adbVerdict },
            )
            val adbVerdict = state.adbVerdict
            if (openAdbVerdict != null && adbVerdict != null && adbVerdict != AdbVerdict.OK) {
                AdbVerdictDialog(
                    verdict = adbVerdict,
                    restoreEnabled = viewModel.adbRestoreEnabled,
                    restoreSupported = viewModel.adbRestoreSupported,
                    onCheck = { viewModel.recheckAdb() },
                    onEnableRestore = { viewModel.enableAdbRestore() },
                    onOpenDiagnostics = onOpenSettings,
                    onDismiss = { openAdbVerdict = null },
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (oneColumn) {
                OneColumnDashboard(state, talk, health, period, Modifier.weight(1f))
            } else {
                TwoColumnDashboard(state, talk, health, period, Modifier.weight(1f))
            }
        }
    }

    if (fuelExpanded) {
        FuelDetailDialog(
            state = state,
            onEditPrice = { fuelExpanded = false; onOpenTariffPeriods() },
            onDismiss = { fuelExpanded = false },
        )
    }
    if (state.insightExpanded) {
        InsightDialog(
            state = state,
            onPeriod = { viewModel.setInsightPeriod(it) },
            onDismiss = { viewModel.toggleInsightExpanded() },
        )
    }
    // TRIP 1 popup
    state.trip1?.let { t ->
        if (state.trip1Expanded) TripCounterDialog(
            stringResource(R.string.dashboard_trip1_label), t, state.currencySymbol,
            mode = state.trip1AutoReset,
            onModeChange = { viewModel.setTripAutoReset(1, it) },
        ) { viewModel.toggleTripExpanded(1) }
    }
    // TRIP 2 popup
    state.trip2?.let { t ->
        if (state.trip2Expanded) TripCounterDialog(
            stringResource(R.string.dashboard_trip2_label), t, state.currencySymbol,
            mode = state.trip2AutoReset,
            onModeChange = { viewModel.setTripAutoReset(2, it) },
        ) { viewModel.toggleTripExpanded(2) }
    }
}

// A split window: below this width two columns leave no room for a number and its unit.
private val ONE_COLUMN_BELOW = 900.dp

/** Split window: every section over the full width, one under another, the assistant first. */
@Composable
private fun OneColumnDashboard(
    state: DashboardUiState,
    talk: @Composable () -> Unit,
    health: @Composable () -> Unit,
    period: @Composable () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        talk()
        Box(modifier = Modifier.fillMaxWidth().padding(top = GaugeGlowRoom)) {
            GhostCar(Modifier.matchParentSize())
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SocGauge(
                    soc = state.soc ?: 0,
                    modifier = Modifier.size(maxOf(rememberSocGaugeMinSize(state.isCharging), GaugeMaxSize)),
                    isCharging = state.isCharging,
                )
                LiveStats(state)
            }
        }
        health()
        period()
        TripsSection(state)
    }
}

/** Full screen: the battery on the left, the assistant, the period and the trips on the right; nothing scrolls. */
@Composable
private fun TwoColumnDashboard(
    state: DashboardUiState,
    talk: @Composable () -> Unit,
    health: @Composable () -> Unit,
    period: @Composable () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Blocks keep their own height, only the gauge yields when space runs out
        BoxWithConstraints(modifier = Modifier.weight(0.4f)) {
            val scrollState = rememberScrollState()
            // The scroll container reaches GaugeGlowRoom above the column so its clip leaves the
            // glow over the gauge alone; the content starts that much lower to stay in place.
            val density = LocalDensity.current
            val glowRoomPx = with(density) { GaugeGlowRoom.roundToPx() }
            val contentMinHeight = with(density) { (constraints.maxHeight + glowRoomPx).toDp() }
            GhostCar(Modifier.fillMaxSize())
            GaugeYieldingColumn(
                gaugeMinSize = rememberSocGaugeMinSize(state.isCharging),
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, c ->
                        val p = measurable.measure(c.copy(maxHeight = c.maxHeight + glowRoomPx))
                        layout(p.width, c.constrainHeight(p.height - glowRoomPx)) { p.place(0, -glowRoomPx) }
                    }
                    .verticalScroll(scrollState)
                    .heightIn(min = contentMinHeight)
                    .padding(top = GaugeGlowRoom + 4.dp, bottom = 4.dp),
            ) {
                SocGauge(
                    soc = state.soc ?: 0,
                    isCharging = state.isCharging,
                )
                LiveStats(state)
                health()
            }
        }
        Column(
            modifier = Modifier.weight(0.6f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            talk()
            period()
            TripsSection(state, Modifier.weight(1f))
        }
    }
}

private val GaugeMaxSize = 180.dp

// The gauge glow reaches 10.5 dp above its square; the column's 4 dp top padding covers the rest.
private val GaugeGlowRoom = 8.dp

/**
 * Left column of Главная. [content] emits the gauge, the rows under it and the card stack, in
 * that order. Rows and cards keep their own height and the cards sit at the bottom; the gauge
 * takes what is left, between [gaugeMinSize] (its text still clear of the arc) and [GaugeMaxSize].
 * When even the smallest gauge does not fit the minimum height, the column grows taller than
 * it and the caller's scroll takes over.
 */
@Composable
private fun GaugeYieldingColumn(
    gaugeMinSize: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val free = Constraints(maxWidth = width)
        val rows = measurables[1].measure(free)
        val cards = measurables[2].measure(free)
        val target = constraints.minHeight
        val gaugeSize = (target - rows.height - cards.height)
            .coerceIn(ceil(gaugeMinSize.toPx()).toInt(), maxOf(gaugeMinSize, GaugeMaxSize).roundToPx())
            .coerceAtMost(width)
        val gauge = measurables[0].measure(Constraints.fixed(gaugeSize, gaugeSize))
        val needed = gaugeSize + rows.height + cards.height
        val height = constraints.constrainHeight(maxOf(target, needed))
        layout(width, height) {
            gauge.place((width - gaugeSize) / 2, 0)
            rows.place((width - rows.width) / 2, gaugeSize)
            cards.place((width - cards.width) / 2, height - cards.height)
        }
    }
}

@Composable
private fun TopBar(
    isServiceRunning: Boolean,
    vehicleDataConnected: Boolean,
    adbVerdict: AdbVerdict?,
    adbChecking: Boolean,
    onAdbTap: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "BYDMate",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )

        // Status side yields width to the brand: long verdict texts ellipsize instead of wrapping.
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // The ADB verdict takes the slot of «no vehicle data»: when both apply, only ADB shows.
            if (isServiceRunning && adbChecking) {
                Text(
                    stringResource(R.string.adb_verdict_checking),
                    color = TextSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (isServiceRunning && adbVerdict != null && adbVerdict != AdbVerdict.OK) {
                Text(
                    text = adbVerdictText(adbVerdict),
                    color = adbVerdictColor(adbVerdict),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).clickable { onAdbTap() }
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (isServiceRunning && !vehicleDataConnected) {
                Text(
                    text = stringResource(R.string.dashboard_vehicle_data_offline),
                    color = SocYellow,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(if (isServiceRunning) AccentGreen else TextMuted)
            )
            Text(
                text = if (isServiceRunning) stringResource(R.string.dashboard_status_online) else stringResource(R.string.dashboard_status_offline),
                color = TextSecondary,
                fontSize = 14.sp,
                maxLines = 1
            )
        }
    }
}
