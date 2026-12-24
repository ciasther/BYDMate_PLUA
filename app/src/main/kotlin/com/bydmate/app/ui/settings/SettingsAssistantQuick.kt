package com.bydmate.app.ui.settings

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.ui.setup.SetupSectionCaption
import com.bydmate.app.ui.setup.TalkButton
import com.bydmate.app.ui.setup.trialPhrase
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.voice.VoiceLanguage

// How long the session keeps listening after a command (voice session timing).
private const val LOCAL_LISTEN_SECONDS = 10
private const val LISTEN_SECONDS = 30

/** The two switches used most, right under the main one. */
@Composable
internal fun AssistantQuickToggles(state: SettingsUiState, viewModel: SettingsViewModel) {
    val seconds = if (VoiceLanguage.fromCode(state.voiceLanguage).localOnly) LOCAL_LISTEN_SECONDS else LISTEN_SECONDS
    SettingToggleRow(
        title = stringResource(R.string.settings_tts_toggle),
        traceId = "tts_toggle",
        description = stringResource(R.string.settings_tts_subtitle),
        checked = state.ttsEnabled,
        onCheckedChange = { viewModel.setTtsEnabled(it) },
    )
    SettingDivider()
    SettingToggleRow(
        title = stringResource(R.string.settings_voice_close_after_command_label),
        traceId = "close_after_command",
        description = if (state.closeAfterCommand) {
            stringResource(R.string.plua_start_close_on)
        } else {
            stringResource(R.string.plua_start_close_off, seconds)
        },
        checked = state.closeAfterCommand,
        onCheckedChange = { viewModel.setCloseAfterCommand(it) },
    )
}

/** Trial of the local assistant and the list of what it understands. */
@Composable
internal fun AssistantTrialCard(state: SettingsUiState, onNavigateToVoiceHelp: () -> Unit, onOpenAssistantSetup: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurfaceElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SetupSectionCaption(stringResource(R.string.plua_start_try_title))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                TalkButton(onNotReady = onOpenAssistantSetup, enabled = state.voiceEnabled)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SetupSectionCaption(stringResource(R.string.setup_test_say_heading))
                    Text(
                        text = stringResource(
                            R.string.setup_test_answer_quoted,
                            trialPhrase(VoiceLanguage.fromCode(state.voiceLanguage)),
                        ),
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            SettingDivider()
            SettingActionRow(
                title = stringResource(R.string.voice_help_entry_title),
                description = stringResource(R.string.voice_help_entry_description),
                buttonLabel = stringResource(R.string.voice_help_entry_title),
                onClick = onNavigateToVoiceHelp,
                style = SettingButtonStyle.Secondary,
            )
        }
    }
}
