package com.bydmate.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bydmate.app.R
import com.bydmate.app.ui.components.dialogCardWidth
import com.bydmate.app.ui.theme.*
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data object UpToDate : UpdateState()
    data class Available(val version: String, val notes: String) : UpdateState()
    data class Downloading(val version: String, val progress: String) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

@Composable
fun UpdateDialog(
    currentVersion: String,
    state: UpdateState,
    onCheck: () -> Unit,
    onDismiss: () -> Unit,
    onBackup: (() -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ScaledDialogContent {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                val windowWidth = maxWidth
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    modifier = Modifier
                        .dialogCardWidth(windowWidth, fullScreenFraction = 0.5f)
                        .padding(vertical = 16.dp)
                        .heightIn(max = 560.dp)
                        .clickable { /* absorb */ }
                ) {
                    // Only the texts that may be long scroll; the buttons below them are always in sight.
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(stringResource(R.string.settings_update_dialog_title), color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.settings_update_current_version, currentVersion), color = TextSecondary, fontSize = 14.sp)
                        UpdateBody(state)
                        if (state is UpdateState.Available && onBackup != null) {
                            Text(stringResource(R.string.plua_service_update_backup_hint), color = TextSecondary, fontSize = 14.sp)
                        }
                        UpdateButtons(state, onCheck, onDismiss, onBackup)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.UpdateBody(state: UpdateState) {
    when (state) {
        is UpdateState.Idle -> Unit
        is UpdateState.Checking -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(color = AccentBlue, modifier = Modifier.padding(8.dp))
            Text(stringResource(R.string.settings_update_checking), color = TextSecondary, fontSize = 14.sp)
        }
        is UpdateState.UpToDate ->
            Text(stringResource(R.string.settings_update_up_to_date), color = AccentGreen, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        is UpdateState.Available -> {
            Text(stringResource(R.string.settings_update_available_version, state.version), color = AccentGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (state.notes.isNotBlank()) {
                Text(stringResource(R.string.settings_update_whats_new_label), color = TextSecondary, fontSize = 14.sp)
                ScrollingText(remember(state.notes) { releaseNotesText(state.notes) }, TextPrimary)
            }
        }
        is UpdateState.Downloading -> {
            Text(
                stringResource(R.string.settings_update_downloading, state.version),
                color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium
            )
            Text(state.progress, color = AccentBlue, fontSize = 14.sp)
            val percent = progressPercent(state.progress)
            if (percent == null) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = AccentBlue,
                    trackColor = CardSurfaceElevated
                )
            } else {
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = AccentBlue,
                    trackColor = CardSurfaceElevated
                )
            }
        }
        is UpdateState.Error ->
            ScrollingText(AnnotatedString(stringResource(R.string.settings_update_error, state.message)), SocRed)
    }
}

/** Takes the height the rest of the dialog leaves. */
@Composable
private fun ColumnScope.ScrollingText(text: AnnotatedString, color: Color) {
    Text(text, color = color, fontSize = 14.sp, modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
}

@Composable
private fun UpdateButtons(state: UpdateState, onCheck: () -> Unit, onDismiss: () -> Unit, onBackup: (() -> Unit)?) {
    val mainLabel = when (state) {
        is UpdateState.Idle -> R.string.settings_update_check_now_button
        is UpdateState.Available -> R.string.settings_update_install_button
        is UpdateState.Error -> R.string.settings_update_retry_button
        else -> null
    }
    if (mainLabel != null) {
        Button(
            onClick = onCheck,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
        ) {
            Text(stringResource(mainLabel), color = NavyDark, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state is UpdateState.Available && onBackup != null) {
            QuietButton(R.string.plua_service_update_backup_button, TextPrimary, Modifier.weight(1f), onBackup)
        }
        QuietButton(R.string.settings_update_close_button, TextSecondary, Modifier.weight(1f), onDismiss)
    }
}

@Composable
private fun QuietButton(@StringRes label: Int, color: Color, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(stringResource(label), color = color, textAlign = TextAlign.Center)
    }
}

private val PERCENT = Regex("""(\d{1,3})\s?%""")

/** The percent shown in the progress text; null when the text has none (paused, installing). */
internal fun progressPercent(progress: String): Int? =
    PERCENT.find(progress)?.groupValues?.get(1)?.toInt()?.coerceAtMost(100)

/** Text for a failed check or download: no internet, or [other] for any other cause. The details go to the log only. */
@StringRes
internal fun updateErrorRes(error: Throwable, @StringRes other: Int): Int {
    val offline = generateSequence(error) { it.cause }.take(5)
        .any { it is UnknownHostException || it is ConnectException || it is SocketTimeoutException }
    return if (offline) R.string.plua_service_update_no_internet else other
}

private val HEADING = Regex("""^\s{0,3}#{1,6}\s+""")

/** The release notes from GitHub as they are, only the "###" headings are shown bold instead of with the marks. */
internal fun releaseNotesText(notes: String): AnnotatedString = buildAnnotatedString {
    notes.trim().lines().forEachIndexed { i, line ->
        if (i > 0) append('\n')
        val heading = HEADING.find(line)
        if (heading == null) {
            append(line)
        } else {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.substring(heading.range.last + 1)) }
        }
    }
}
