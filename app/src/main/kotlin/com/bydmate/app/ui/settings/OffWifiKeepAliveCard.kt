package com.bydmate.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bydmate.app.R
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.vehicle.HelperClient
import com.bydmate.app.helper.offreport.OffWifiStatus
import com.bydmate.app.ui.theme.CardSurfaceElevated
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STATUS_REFRESH_MS = 15_000L
private const val MINUTES_PER_HOUR = 60
private const val MILLI = 1000.0

/** Minutes the keep-alive may run; 0 = no limit. Must match the daemon's accepted set. */
private val OFF_WIFI_LIMITS = listOf(30, 60, 120, 240, 480, 1440, 0)

@HiltViewModel
class OffWifiKeepAliveViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val helper: HelperClient,
) : ViewModel() {

    val enabled: StateFlow<Boolean> = settings.observeString(SettingsRepository.KEY_OFF_WIFI_ENABLED)
        .map { it == "true" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val usbEnabled: StateFlow<Boolean> = settings.observeString(SettingsRepository.KEY_OFF_USB_ENABLED)
        .map { it == "true" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val limitMin: StateFlow<Int> = settings.observeString(SettingsRepository.KEY_OFF_WIFI_LIMIT_MIN)
        .map { it?.toIntOrNull() ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    private val _status = MutableStateFlow<OffWifiStatus?>(null)
    val status: StateFlow<OffWifiStatus?> = _status

    fun setEnabled(on: Boolean) {
        viewModelScope.launch { settings.setString(SettingsRepository.KEY_OFF_WIFI_ENABLED, on.toString()) }
    }

    fun setUsbEnabled(on: Boolean) {
        viewModelScope.launch { settings.setString(SettingsRepository.KEY_OFF_USB_ENABLED, on.toString()) }
    }

    fun setLimit(minutes: Int) {
        viewModelScope.launch { settings.setString(SettingsRepository.KEY_OFF_WIFI_LIMIT_MIN, minutes.toString()) }
    }

    suspend fun refreshStatus() {
        _status.value = helper.offWifiStatus()
    }
}

/** Experimental, unconfirmed in the car: the daemon keeps Wi-Fi on and/or the screen computer awake after the power-off (see OffWifiKeepAlive). */
@Composable
internal fun OffWifiKeepAliveCard(viewModel: OffWifiKeepAliveViewModel = hiltViewModel()) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val usbEnabled by viewModel.usbEnabled.collectAsStateWithLifecycle()
    val anyEnabled = enabled || usbEnabled
    val limit by viewModel.limitMin.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    LaunchedEffect(anyEnabled) {
        while (anyEnabled) {
            viewModel.refreshStatus()
            delay(STATUS_REFRESH_MS)
        }
    }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurfaceElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            SettingToggleRow(
                title = stringResource(R.string.settings_off_wifi_title),
                traceId = "off_wifi_keepalive",
                description = stringResource(R.string.settings_off_wifi_desc),
                checked = enabled,
                onCheckedChange = viewModel::setEnabled,
            )
            SettingToggleRow(
                title = stringResource(R.string.settings_off_usb_title),
                traceId = "off_usb_keepalive",
                description = stringResource(R.string.settings_off_usb_desc),
                checked = usbEnabled,
                onCheckedChange = viewModel::setUsbEnabled,
            )
            if (anyEnabled) {
                SettingChipRow(
                    title = stringResource(R.string.settings_off_wifi_limit_title),
                    options = OFF_WIFI_LIMITS.map { limitLabel(it) },
                    selectedIndex = OFF_WIFI_LIMITS.indexOf(limit).takeIf { it >= 0 } ?: OFF_WIFI_LIMITS.lastIndex,
                    onSelect = { viewModel.setLimit(OFF_WIFI_LIMITS[it]) },
                )
                status?.let { SettingHint(text = statusText(it)) }
            }
        }
    }
}

@Composable
private fun limitLabel(minutes: Int): String = when {
    minutes == 0 -> stringResource(R.string.settings_off_wifi_limit_none)
    minutes % MINUTES_PER_HOUR == 0 -> stringResource(R.string.settings_off_wifi_limit_hours, minutes / MINUTES_PER_HOUR)
    else -> stringResource(R.string.settings_off_wifi_limit_minutes, minutes)
}

@Composable
private fun statusText(status: OffWifiStatus): String {
    val parts = mutableListOf<String>()
    parts += when {
        !status.active -> stringResource(R.string.settings_off_wifi_status_idle)
        status.remainingMin < 0 -> stringResource(R.string.settings_off_wifi_status_active_nolimit)
        else -> stringResource(R.string.settings_off_wifi_status_active_limit, status.remainingMin)
    }
    if (status.lastVoltageMilli > 0) {
        parts += stringResource(R.string.settings_off_wifi_status_voltage, status.lastVoltageMilli / MILLI)
    }
    val stop = when (status.lastStop) {
        "power_on" -> R.string.settings_off_wifi_stop_power_on
        "limit" -> R.string.settings_off_wifi_stop_limit
        "low_voltage" -> R.string.settings_off_wifi_stop_low_voltage
        "disarmed" -> R.string.settings_off_wifi_stop_disarmed
        else -> null
    }
    if (stop != null && !status.active) parts += stringResource(R.string.settings_off_wifi_last_stop, stringResource(stop))
    return parts.joinToString(" · ")
}
