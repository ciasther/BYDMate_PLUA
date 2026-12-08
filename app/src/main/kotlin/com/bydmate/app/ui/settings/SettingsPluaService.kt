package com.bydmate.app.ui.settings

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.cluster.ClusterEntryPoint
import com.bydmate.app.data.dtc.CarAutoType
import com.bydmate.app.data.setup.SetupPresetFiles
import com.bydmate.app.ui.theme.TextPrimary
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Saved presets as rows; a tap goes through the same read, preview and confirm path as the picker. */
@Composable
internal fun SavedPresetRows(state: SettingsUiState, viewModel: SettingsViewModel) {
    var files by remember { mutableStateOf(emptyList<File>()) }
    LaunchedEffect(state.presetApplyEpoch, state.savedPresetFile) {
        files = withContext(Dispatchers.IO) { SetupPresetFiles.listPresetFiles(viewModel.presetDownloadDir) }
    }
    if (files.isEmpty()) {
        SettingHint(text = stringResource(R.string.settings_preset_pick_empty))
    }
    val busy = state.presetInProgress || state.restoreInProgress
    files.forEach { file ->
        Text(
            text = file.name.removePrefix(SetupPresetFiles.FILE_PREFIX).removeSuffix(SetupPresetFiles.FILE_SUFFIX),
            color = TextPrimary,
            fontSize = 14.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !busy) { viewModel.pickPresetFile(file) }
                .padding(vertical = 10.dp),
        )
    }
    if (state.presetCandidates == null) state.presetPickError?.let { SettingHint(text = it) }
}

/** Car model code, firmware build and a fixed note: no list of verified models exists. */
@Composable
internal fun CompatibilityRows() {
    val helper = EntryPointAccessors
        .fromApplication(LocalContext.current.applicationContext, ClusterEntryPoint::class.java)
        .helperClient()
    val model by produceState<Int?>(null) {
        val read = withContext(Dispatchers.IO) { CarAutoType.read(helper) }
        value = read
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.plua_service_compat_title), color = TextPrimary, fontSize = 14.sp)
        SettingHint(
            text = stringResource(
                R.string.plua_service_compat_model,
                model?.toString() ?: stringResource(R.string.plua_service_compat_model_unknown),
            ),
        )
        SettingHint(text = stringResource(R.string.plua_service_compat_build, Build.DISPLAY))
        SettingHint(text = stringResource(R.string.plua_service_compat_unverified))
    }
}
