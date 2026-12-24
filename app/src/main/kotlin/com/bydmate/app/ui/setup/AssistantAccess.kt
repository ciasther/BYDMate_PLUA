package com.bydmate.app.ui.setup

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** What the assistant may use right now. */
data class AssistantAccess(val mic: Boolean, val overlay: Boolean) {
    val complete: Boolean get() = mic && overlay
}

internal enum class AccessStep { NONE, ASK_MIC, APP_SETTINGS, ASK_OVERLAY }

/**
 * What the one «allow» button does next. [micBlocked]: the system no longer shows the microphone
 * dialog. [settingsTried]: the last press opened the app settings, so a missing overlay gets its turn.
 */
internal fun nextAccessStep(access: AssistantAccess, micBlocked: Boolean, settingsTried: Boolean): AccessStep = when {
    access.complete -> AccessStep.NONE
    access.mic -> AccessStep.ASK_OVERLAY
    !micBlocked -> AccessStep.ASK_MIC
    settingsTried && !access.overlay -> AccessStep.ASK_OVERLAY
    else -> AccessStep.APP_SETTINGS
}

/** After a refusal: true when asking again would show nothing. */
internal fun micDialogBlocked(granted: Boolean, showsRationale: Boolean): Boolean = !granted && !showsRationale

private fun readAccess(context: Context) = AssistantAccess(
    mic = micGranted(context),
    overlay = Settings.canDrawOverlays(context),
)

/** Both permissions, read again whenever the screen comes back (the overlay one is given in system settings). */
@Composable
fun rememberAssistantAccess(): Pair<AssistantAccess, () -> Unit> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var access by remember { mutableStateOf(readAccess(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) access = readAccess(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return access to { access = readAccess(context) }
}
