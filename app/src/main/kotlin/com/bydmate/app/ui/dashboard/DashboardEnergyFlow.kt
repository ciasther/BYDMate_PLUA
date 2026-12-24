package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.AccentOrange
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextPrimary
import kotlin.math.abs

internal enum class FlowMode { PARKED, EV, FORCED_EV, HEV }

internal enum class BatteryFlow { DRAW, CHARGE, IDLE }

/** Readings of a hybrid as the energy-flow card shows them; a null part is a reading the car did not give. */
internal data class EnergyFlowUi(
    val mode: FlowMode?,
    val engineRunning: Boolean?,
    val batteryFlow: BatteryFlow?,
    val batteryKw: Double?,
)

/** [batteryPowerW]: + draw, - charge. Nothing is derived beyond the three readings. */
internal fun energyFlowUi(workMode: Int?, batteryPowerW: Double?, engineRpm: Int?): EnergyFlowUi {
    val power = batteryPowerW?.takeIf { it.isFinite() }
    return EnergyFlowUi(
        mode = when (workMode) {
            0 -> FlowMode.PARKED
            1 -> FlowMode.EV
            2 -> FlowMode.FORCED_EV
            3 -> FlowMode.HEV
            else -> null
        },
        engineRunning = engineRpm?.let { it > 0 },
        batteryFlow = power?.let {
            when {
                it > 0 -> BatteryFlow.DRAW
                it < 0 -> BatteryFlow.CHARGE
                else -> BatteryFlow.IDLE
            }
        },
        batteryKw = power?.let { abs(it) / 1000.0 },
    )
}

/** DM-i only: engine, battery and drive with arrows by the sign of the battery power. */
@Composable
internal fun EnergyFlowCard(ui: EnergyFlowUi) {
    val dash = "—"
    val engine = when (ui.engineRunning) {
        true -> stringResource(R.string.energy_flow_engine_on)
        false -> stringResource(R.string.energy_flow_engine_off)
        null -> dash
    }
    val drive = when (ui.mode) {
        FlowMode.PARKED -> stringResource(R.string.energy_flow_mode_parked)
        FlowMode.EV -> stringResource(R.string.energy_flow_mode_ev)
        FlowMode.FORCED_EV -> stringResource(R.string.energy_flow_mode_forced_ev)
        FlowMode.HEV -> stringResource(R.string.energy_flow_mode_hev)
        null -> dash
    }
    val battery = ui.batteryKw?.let { stringResource(R.string.energy_flow_kw_value, it) } ?: dash
    val batteryArrow = when (ui.batteryFlow) {
        BatteryFlow.DRAW -> "→"
        BatteryFlow.CHARGE -> "←"
        BatteryFlow.IDLE, null -> "–"
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, AccentOrange.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.energy_flow_title), color = TextMuted, fontSize = 14.sp, maxLines = 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ValueCell(engine, stringResource(R.string.energy_flow_engine), AccentOrange, Modifier.weight(1f))
                Text(if (ui.engineRunning == true) "→" else "–", color = TextMuted, fontSize = 17.sp)
                ValueCell(battery, stringResource(R.string.energy_flow_battery), AccentGreen, Modifier.weight(1f))
                Text(batteryArrow, color = TextMuted, fontSize = 17.sp)
                ValueCell(drive, stringResource(R.string.energy_flow_drive), TextPrimary, Modifier.weight(1f))
            }
        }
    }
}
