package com.bydmate.app.ui.setup

import android.Manifest
import android.content.Context
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bydmate.app.R
import com.bydmate.app.camera.BlindSpotOverlayAccess
import com.bydmate.app.cluster.ClusterEntryPoint
import com.bydmate.app.diagnostics.Trace
import com.bydmate.app.diagnostics.TraceArea
import com.bydmate.app.ui.openOverlayPermissionOrToast
import com.bydmate.app.ui.settings.SpaceShortfall
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.NavyMid
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch

private suspend fun requestOverlay(context: Context, entryPoint: ClusterEntryPoint) {
    if (Settings.canDrawOverlays(context)) return
    val helperAvailable = entryPoint.helperBootstrap().ensureRunning()
    if (helperAvailable) BlindSpotOverlayAccess.ensureViaHelper(context, entryPoint.helperClient())
    if (!Settings.canDrawOverlays(context)) context.openOverlayPermissionOrToast()
}

/** Asks for whatever of [access] is missing, one step per call. Does nothing while an answer is awaited. */
@Composable
internal fun rememberAccessRequest(
    access: AssistantAccess,
    onChanged: () -> Unit,
    onMicPermission: (Boolean) -> Unit,
): AccessRequest {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entryPoint = remember {
        EntryPointAccessors.fromApplication(context.applicationContext, ClusterEntryPoint::class.java)
    }
    var asking by remember { mutableStateOf(false) }
    var micBlocked by rememberSaveable { mutableStateOf(false) }
    var settingsTried by rememberSaveable { mutableStateOf(false) }
    val askOverlay: () -> Unit = {
        scope.launch {
            asking = true
            requestOverlay(context, entryPoint)
            asking = false
            onChanged()
        }
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Trace.event(TraceArea.USER, "setup_mic_perm", "granted" to granted)
        micBlocked = micDialogBlocked(granted, showsMicRationale(context))
        onMicPermission(granted)
        onChanged()
        if (!access.overlay) askOverlay()
    }

    // Granted in the app settings: no dialog result arrives, only the refreshed state.
    LaunchedEffect(access.mic) {
        if (access.mic) onMicPermission(true)
    }

    return AccessRequest(asking) {
        if (!asking) {
            val step = nextAccessStep(access, micBlocked, settingsTried)
            Trace.event(TraceArea.USER, "setup_access_allow", "step" to step.name)
            settingsTried = step == AccessStep.APP_SETTINGS
            when (step) {
                AccessStep.ASK_MIC -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                AccessStep.APP_SETTINGS -> openAppSettings(context)
                AccessStep.ASK_OVERLAY -> askOverlay()
                AccessStep.NONE -> Unit
            }
        }
    }
}

/** One button for the microphone and the overlay window. */
@Composable
fun AccessPanel(
    access: AssistantAccess,
    onChanged: () -> Unit,
    onMicPermission: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val request = rememberAccessRequest(access, onChanged, onMicPermission)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AccessRow(stringResource(R.string.plua_start_access_mic), access.mic)
        AccessRow(stringResource(R.string.plua_start_access_overlay), access.overlay)
        if (!access.complete) {
            SetupPrimaryButton(
                text = stringResource(R.string.setup_btn_mic_allow),
                enabled = !request.asking,
                onClick = request.ask,
            )
        }
    }
}

@Composable
private fun AccessRow(title: String, granted: Boolean) {
    SetupStatusBanner(
        icon = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
        title = title,
        subtitle = stringResource(if (granted) R.string.plua_start_access_granted else R.string.plua_start_access_missing),
        tone = if (granted) SetupBannerTone.Positive else SetupBannerTone.Warning,
    )
}

/** Recognition and voice as one download: size, progress, the mobile-data question and a retry. */
@Composable
fun LocalDownloadPanel(
    download: LocalSetupDownload,
    voiceId: String,
    spaceShortfall: SpaceShortfall?,
    modifier: Modifier = Modifier,
) {
    val state by download.state.collectAsStateWithLifecycle()
    val needsConsent by download.needsConsent.collectAsStateWithLifecycle()
    val plan = localDownloadPlan(state, voiceId)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!plan.ready) {
            Text(
                text = stringResource(R.string.plua_start_download_size, plan.missingMb),
                color = TextPrimary,
                fontSize = 17.sp,
            )
        }
        when {
            plan.ready -> SetupStatusBanner(
                icon = Icons.Outlined.CheckCircle,
                title = stringResource(R.string.plua_start_download_ready),
            )
            plan.running -> {
                LinearProgressIndicator(
                    progress = { plan.progress / 100f },
                    color = AccentGreen,
                    trackColor = NavyMid,
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
                )
                Text("${plan.progress}%", color = TextSecondary, fontSize = 16.sp)
                SetupStatusBanner(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.setup_asr_background_hint),
                    tone = SetupBannerTone.Neutral,
                )
            }
            needsConsent -> SetupStatusBanner(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.plua_start_download_mobile),
                tone = SetupBannerTone.Warning,
                trailing = { DownloadButton(R.string.plua_start_download_now) { download.agree(voiceId) } },
            )
            plan.failed -> SetupStatusBanner(
                icon = Icons.Outlined.ErrorOutline,
                title = spaceShortfall?.let {
                    stringResource(R.string.settings_asr_gigaam_no_space, it.requiredMb, it.availableMb)
                } ?: stringResource(R.string.plua_start_download_failed),
                tone = SetupBannerTone.Error,
                trailing = { DownloadButton(R.string.setup_asr_retry) { download.start(voiceId) } },
            )
            else -> DownloadButton(R.string.plua_start_download_now) { download.start(voiceId) }
        }
    }
}

@Composable
private fun DownloadButton(textRes: Int, onClick: () -> Unit) {
    SetupPrimaryButton(
        text = stringResource(textRes),
        onClick = {
            Trace.event(TraceArea.USER, "setup_local_download")
            onClick()
        },
    )
}

/** Why the trial cannot start yet: the models are still coming or were skipped. */
@Composable
internal fun LocalTrialNotice(plan: LocalDownloadPlan) {
    if (plan.ready) return
    SetupStatusBanner(
        icon = Icons.Outlined.Info,
        title = if (plan.running) {
            stringResource(R.string.plua_start_test_downloading, plan.progress)
        } else {
            stringResource(R.string.plua_start_test_no_models)
        },
        tone = SetupBannerTone.Warning,
    )
}
