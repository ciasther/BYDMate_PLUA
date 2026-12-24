package com.bydmate.app.ui.setup

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.voice.VoiceLanguage

/**
 * Live voice test panel on the final step of the setup wizard. The talk button with the suggested phrase,
 * below them what the assistant heard and whether the reply succeeded.
 */
@Composable
fun TestPanel(
    samplePhrase: String,
    heard: String?,
    answer: String?,
    ok: Boolean?,
    reason: String?,
    talkEnabled: Boolean,
    modifier: Modifier = Modifier,
    onAskMic: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Top alignment and a fixed width keep the circle in place whatever the texts around it say.
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            TalkButton(
                onNotReady = { Toast.makeText(context, R.string.plua_start_test_no_models, Toast.LENGTH_LONG).show() },
                modifier = Modifier.width(200.dp),
                enabled = talkEnabled,
                onAskMic = onAskMic,
            )
            Column(
                modifier = Modifier.weight(1f).padding(top = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SetupSectionCaption(stringResource(R.string.setup_test_say_heading))
                Text(
                    text = stringResource(R.string.setup_test_answer_quoted, samplePhrase.ifBlank { VoiceLanguage.RU.testPhrase }),
                    color = TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 31.sp,
                )
            }
        }

        if (!heard.isNullOrBlank()) {
            SetupSectionCaption(stringResource(R.string.setup_test_heard_heading))
            Text(
                text = heard,
                color = TextPrimary,
                fontSize = 18.sp,
                lineHeight = 25.sp,
            )
        }

        when (ok) {
            true -> SetupStatusBanner(
                icon = Icons.Outlined.CheckCircle,
                title = stringResource(R.string.setup_test_ok),
                subtitle = answer?.takeIf { it.isNotBlank() }?.let {
                    stringResource(R.string.setup_test_answer_quoted, it)
                },
                tone = SetupBannerTone.Positive,
            )
            false -> SetupStatusBanner(
                icon = Icons.Outlined.ErrorOutline,
                title = reason?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.setup_test_failed_generic),
                tone = SetupBannerTone.Error,
            )
            null -> Unit
        }
    }
}
