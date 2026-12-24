package com.bydmate.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.ui.components.AppAlertDialog
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.voice.AsrModelSpec
import com.bydmate.app.voice.GigaAmModelManager
import com.bydmate.app.voice.VoiceLanguage

@Composable
internal fun AssistantMorePage(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onNavigateToVoiceJournal: () -> Unit,
    onNavigateToAgentChat: () -> Unit,
) {
    AssistantBackRow(onBack = onBack)
    SectionHeader(text = stringResource(R.string.settings_assistant_more_title))

    val language = VoiceLanguage.fromCode(state.voiceLanguage)
    val asrSpec = AsrModelSpec.runnableForLanguage(language) {
        it.id in state.asrReady
    }
    if (asrSpec != null) {
        SectionHeader(text = stringResource(R.string.settings_asr_gigaam_title))
        GigaAmModelCard(spec = asrSpec, state = state, viewModel = viewModel)
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurfaceElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            SettingActionRow(
                title = stringResource(R.string.settings_voice_journal_entry_title),
                description = stringResource(R.string.settings_voice_journal_entry_description),
                buttonLabel = stringResource(R.string.settings_voice_journal_entry_title),
                onClick = onNavigateToVoiceJournal,
                style = SettingButtonStyle.Secondary,
            )
            if (!language.localOnly) AgentDebugRows(state, viewModel, onNavigateToAgentChat)
        }
    }

    SectionHeader(text = stringResource(R.string.settings_voice_native_assistant_header))
    NativeAssistantCard(state = state, viewModel = viewModel)
}

@Composable
private fun AgentDebugRows(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onNavigateToAgentChat: () -> Unit,
) {
    SettingDivider()
    SettingActionRow(
        title = stringResource(R.string.settings_agent_debug_row_title),
        description = stringResource(R.string.settings_agent_debug_row_desc),
        buttonLabel = if (state.modelTestRunning)
            stringResource(R.string.agent_test_model_running)
        else
            stringResource(R.string.agent_test_model_button),
        onClick = { viewModel.testAgentModel() },
        enabled = state.agentConnConfigured && !state.modelTestRunning,
        secondButtonLabel = stringResource(R.string.agent_chat_open),
        onSecondClick = onNavigateToAgentChat,
        secondButtonEnabled = state.agentEnabled,
    )
    state.modelTestResult?.let {
        Text(it, color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
    }
    SettingDivider()
    SettingHint(stringResource(R.string.agent_model_shared_caption))
}

@Composable
private fun GigaAmModelCard(spec: AsrModelSpec, state: SettingsUiState, viewModel: SettingsViewModel) {
    val ready = spec.id in state.asrReady
    val title = when (spec) {
        AsrModelSpec.GIGAAM_V3_RU -> "GigaAM v3"
        AsrModelSpec.CANARY_ES -> "Canary 180M"
        AsrModelSpec.PARAKEET_V3_PL_UK, AsrModelSpec.PARAKEET_V3_FP_PL_UK -> "Parakeet TDT v3 INT8"
        else -> "GigaAM v4"
    }
    // The working model has a better successor, not fetched on its own over a network with a data limit.
    val language = VoiceLanguage.fromCode(state.voiceLanguage)
    val better = AsrModelSpec.forLanguage(language)?.takeIf { language.localOnly && ready && it != spec }
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurfaceElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            if (spec.id in state.asrDownloadProgress) {
                AsrDownloadProgress(spec, state)
            } else {
                SettingStatusRow(
                    title = title,
                    ok = ready,
                )
                SettingDivider()
                if (ready) {
                    SettingActionRow(
                        title = stringResource(R.string.settings_asr_gigaam_ready),
                        buttonLabel = stringResource(R.string.settings_asr_gigaam_delete),
                        onClick = { viewModel.deleteLanguageAsrModel() },
                        style = SettingButtonStyle.Warning,
                    )
                } else {
                    AsrDownloadRow(spec, title, null, state, viewModel)
                }
            }
            if (better != null) {
                SettingDivider()
                if (better.id in state.asrDownloadProgress) {
                    Text(
                        stringResource(R.string.asr_better_model_title),
                        color = TextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    SettingHint(stringResource(R.string.asr_better_model_desc))
                    AsrDownloadProgress(better, state)
                } else {
                    AsrDownloadRow(
                        spec = better,
                        title = stringResource(R.string.asr_better_model_title),
                        description = stringResource(R.string.asr_better_model_desc),
                        state = state,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }
}

@Composable
private fun AsrDownloadProgress(spec: AsrModelSpec, state: SettingsUiState) {
    val phaseLabel = when (state.asrDownloadPhase[spec.id]) {
        GigaAmModelManager.Phase.UNPACK -> R.string.settings_voice_model_unpacking
        else -> R.string.settings_voice_model_downloading
    }
    Text(
        stringResource(phaseLabel, state.asrDownloadProgress[spec.id] ?: 0),
        color = TextSecondary,
        fontSize = 12.sp,
        modifier = Modifier.padding(vertical = 8.dp),
    )
    CircularProgressIndicator(
        modifier = Modifier.size(20.dp),
        color = AccentGreen,
    )
}

/** The download button of [spec], under why its last download failed. */
@Composable
private fun AsrDownloadRow(
    spec: AsrModelSpec,
    title: String,
    description: String?,
    state: SettingsUiState,
    viewModel: SettingsViewModel,
) {
    if (spec.id in state.asrDownloadFailed) {
        Text(
            state.asrSpaceShortfall[spec.id]?.let {
                stringResource(R.string.settings_asr_gigaam_no_space, it.requiredMb, it.availableMb)
            } ?: stringResource(R.string.settings_asr_gigaam_download_failed),
            color = SocRed,
            fontSize = 12.sp,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    }
    val sizeLabel = stringResource(R.string.settings_asr_size_mb, spec.sizeMb)
    SettingActionRow(
        title = title,
        description = description,
        buttonLabel = stringResource(R.string.settings_asr_gigaam_download, sizeLabel),
        onClick = { viewModel.downloadLanguageAsrModel() },
        style = SettingButtonStyle.Primary,
    )
}

@Composable
private fun NativeAssistantCard(state: SettingsUiState, viewModel: SettingsViewModel) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurfaceElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            SettingToggleRow(
                title = stringResource(R.string.settings_voice_disable_native_label),
                traceId = "voice_disable_native",
                description = stringResource(R.string.settings_voice_disable_native_description),
                checked = state.disableNativeAssistant,
                onCheckedChange = { viewModel.toggleDisableNativeAssistant(it) },
            )
            SettingHint(stringResource(R.string.settings_voice_native_assistant_reboot_note))
        }
    }
    if (state.showDisableNativeAssistantDialog) {
        AppAlertDialog(
            onDismissRequest = { viewModel.dismissDisableNativeAssistantDialog() },
            containerColor = CardSurface,
            title = {
                Text(stringResource(R.string.settings_voice_disable_native_confirm_title), color = TextPrimary)
            },
            text = {
                Text(
                    stringResource(R.string.settings_voice_disable_native_confirm_body),
                    color = TextSecondary,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmDisableNativeAssistant() }) {
                    Text(stringResource(R.string.settings_voice_disable_native_confirm_button), color = AccentGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissDisableNativeAssistantDialog() }) {
                    Text(stringResource(R.string.settings_cancel_button), color = TextSecondary)
                }
            },
        )
    }
}
