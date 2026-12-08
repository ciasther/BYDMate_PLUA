package com.bydmate.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bydmate.app.R
import com.bydmate.app.ui.components.MultiAppPickerDialog
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.widget.WidgetPreferences

@Composable
internal fun PhoneProjectionSection(prefs: WidgetPreferences) {
    var compat by remember { mutableStateOf(prefs.isPhoneCompatEnabled()) }
    var yieldKey by remember { mutableStateOf(prefs.isYieldVoiceKey()) }
    var apps by remember { mutableStateOf(prefs.getProjectionApps()) }
    var showPicker by remember { mutableStateOf(false) }

    SectionHeader(text = stringResource(R.string.plua_projection_section_header))
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurfaceElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SettingToggleRow(
                title = stringResource(R.string.plua_projection_compat_label),
                traceId = "phone_projection_compat",
                description = stringResource(R.string.plua_projection_compat_description),
                checked = compat,
                onCheckedChange = { compat = it; prefs.setPhoneCompatEnabled(it) },
            )
            SettingToggleRow(
                title = stringResource(R.string.plua_projection_yield_key_label),
                traceId = "phone_projection_yield_key",
                description = stringResource(R.string.plua_projection_yield_key_description),
                checked = yieldKey,
                onCheckedChange = { yieldKey = it; prefs.setYieldVoiceKey(it) },
                enabled = compat,
            )
            SettingValueRow(
                title = stringResource(R.string.plua_projection_apps_label),
                description = stringResource(R.string.plua_projection_apps_description),
                value = if (apps.isEmpty()) {
                    stringResource(R.string.settings_widget_hide_apps_none)
                } else {
                    stringResource(R.string.settings_widget_hide_apps_count, apps.size)
                },
                onClick = { showPicker = true },
                enabled = compat,
            )
            SettingHint(text = stringResource(R.string.plua_projection_unverified_hint))
        }
    }

    if (showPicker) {
        MultiAppPickerDialog(
            title = stringResource(R.string.plua_projection_apps_label),
            selectedPackages = apps,
            onDismiss = { showPicker = false },
            onConfirm = { picked ->
                apps = picked
                prefs.setProjectionApps(picked)
                showPicker = false
            },
        )
    }
}
