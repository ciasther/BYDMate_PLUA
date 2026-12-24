package com.bydmate.app.ui.setup

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.bydmate.app.R
import com.bydmate.app.diagnostics.Trace
import com.bydmate.app.diagnostics.TraceArea

internal fun micGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

internal fun showsMicRationale(context: Context): Boolean = (context as? Activity)?.let {
    ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
} ?: false

internal fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, R.string.plua_start_app_settings_failed, Toast.LENGTH_LONG).show()
    }
}

/**
 * Asks for the microphone; the argument tells whether the user pressed something for it. A press
 * opens the app settings when the system no longer shows its dialog. [onResult] also reports a
 * permission given in those settings.
 */
@Composable
internal fun rememberMicRequest(onResult: (Boolean) -> Unit): (byUser: Boolean) -> Unit {
    val context = LocalContext.current
    var blocked by rememberSaveable { mutableStateOf(false) }
    var inSettings by rememberSaveable { mutableStateOf(false) }
    var byUserPress by rememberSaveable { mutableStateOf(false) }
    var rationaleBefore by rememberSaveable { mutableStateOf(false) }
    val openSettings = {
        inSettings = true
        openAppSettings(context)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Trace.event(TraceArea.USER, "setup_mic_perm", "granted" to granted)
        blocked = micDialogBlocked(granted, showsMicRationale(context))
        onResult(granted)
        // A refusal just given in the dialog had a rationale before it; without one no dialog was shown.
        if (blocked && byUserPress && !rationaleBefore) openSettings()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // Also comes right after a silent refusal, before the settings open: wait for the permission.
        if (inSettings && micGranted(context)) {
            inSettings = false
            onResult(true)
        }
    }
    return { byUser ->
        if (byUser && blocked && !micGranted(context)) {
            openSettings()
        } else {
            inSettings = false
            byUserPress = byUser
            rationaleBefore = showsMicRationale(context)
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
