package com.bydmate.app.ui.setup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.bydmate.app.agent.LlmConnectionResolver
import com.bydmate.app.ui.settings.SettingsUiState
import com.bydmate.app.voice.AsrModelSpec
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.online.TtsRouter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Narrow settings contract used by [AssistantSetupViewModel] so it stays decoupled from [SettingsViewModel]. */
interface AssistantSettingsPort {
    val settings: StateFlow<SettingsUiState>
    fun setAgentEnabled(enabled: Boolean)
    fun setVoiceEnabled(enabled: Boolean)
    fun setTtsEnabled(enabled: Boolean)
    fun selectPrimaryConn(id: String)
    fun setVoiceLanguage(code: String)
    fun reloadConnections()
}

/** Checks whether the app currently holds the microphone permission required for voice commands. */
fun interface MicPermission {
    fun granted(): Boolean
}

@Singleton
class AndroidMicPermission @Inject constructor(
    @ApplicationContext private val context: Context,
) : MicPermission {
    override fun granted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
}

/** Operating mode picked on the mode wizard step. */
enum class SetupMode { OFFLINE, SMART }

/** Steps of the full-screen assistant setup wizard; ACCESS and DOWNLOAD belong to the short local-only flow. */
enum class SetupStep { LANGUAGE, ACCESS, DOWNLOAD, MODE, CONNECTION, KEY, VOICE, RECOGNITION, BUTTON, TEST }

data class SetupUiState(
    val language: String = VoiceLanguage.RU.code,
    val mode: SetupMode = SetupMode.SMART,
    val connection: String = LlmConnectionResolver.ID_OPENROUTER,
    val steps: List<SetupStep> = stepsFor(SetupMode.SMART),
    val step: SetupStep = SetupStep.LANGUAGE,
    val canAdvance: Boolean = true,
    val finished: Boolean = false,
    val micNeeded: Boolean = false,
    val testHeard: String? = null,
    val testAnswer: String? = null,
    val testOk: Boolean? = null,
    val testReason: String? = null,
) {
    val isOnlineOnlyLanguage: Boolean get() = !VoiceLanguage.fromCode(language).offline
    val isLocalOnlyLanguage: Boolean get() = VoiceLanguage.fromCode(language).localOnly
}

private val LOCAL_STEPS = listOf(SetupStep.LANGUAGE, SetupStep.ACCESS, SetupStep.DOWNLOAD, SetupStep.TEST)

internal fun stepsFor(mode: SetupMode, localOnly: Boolean = false): List<SetupStep> = when {
    localOnly -> LOCAL_STEPS
    mode == SetupMode.SMART -> listOf(
        SetupStep.LANGUAGE,
        SetupStep.MODE,
        SetupStep.CONNECTION,
        SetupStep.KEY,
        SetupStep.VOICE,
        SetupStep.RECOGNITION,
        SetupStep.BUTTON,
        SetupStep.TEST,
    )
    else -> listOf(
        SetupStep.LANGUAGE,
        SetupStep.MODE,
        SetupStep.VOICE,
        SetupStep.RECOGNITION,
        SetupStep.BUTTON,
        SetupStep.TEST,
    )
}

internal fun isConnectionFilled(connection: String, settings: SettingsUiState?): Boolean {
    if (settings == null) return false
    return when (connection) {
        LlmConnectionResolver.ID_GOOGLE -> settings.googleApiKey.isNotBlank()
        LlmConnectionResolver.ID_CUSTOM ->
            settings.customBaseUrl.isNotBlank() &&
                settings.customApiKey.isNotBlank() &&
                settings.customModel.isNotBlank()
        else -> settings.openRouterApiKey.isNotBlank() && settings.openRouterModel.isNotBlank()
    }
}

internal fun canAdvanceFor(
    step: SetupStep,
    mode: SetupMode,
    connection: String,
    settings: SettingsUiState?,
): Boolean = when (step) {
    SetupStep.KEY -> isConnectionFilled(connection, settings)
    SetupStep.VOICE -> mode != SetupMode.OFFLINE || settings?.ttsSource == TtsRouter.OFFLINE
    else -> true
}

/** How the step list marks a step. NUMBER: not reached yet, or its download still runs. */
internal enum class StepMark { NUMBER, DONE, SKIPPED }

/** The mark of a step already passed: done only when what it asks for is really there. */
internal fun passedStepMark(
    step: SetupStep,
    state: SetupUiState,
    settings: SettingsUiState,
    access: AssistantAccess,
    localPlan: LocalDownloadPlan,
): StepMark {
    val (ready, running) = when (step) {
        SetupStep.ACCESS -> access.complete to false
        SetupStep.DOWNLOAD -> localPlan.ready to localPlan.running
        SetupStep.KEY -> isConnectionFilled(state.connection, settings) to false
        SetupStep.VOICE ->
            (settings.ttsSource != TtsRouter.OFFLINE || settings.ttsVoice in settings.ttsReadyVoices) to
                (settings.ttsVoice in settings.ttsDownloadProgress)
        SetupStep.RECOGNITION -> recognitionState(VoiceLanguage.fromCode(state.language), settings)
        SetupStep.BUTTON -> !state.micNeeded to false
        else -> true to false
    }
    return when {
        ready -> StepMark.DONE
        running -> StepMark.NUMBER
        else -> StepMark.SKIPPED
    }
}

/** Ready and running, for the same model [LanguageRecognitionPanel] offers. */
private fun recognitionState(language: VoiceLanguage, settings: SettingsUiState): Pair<Boolean, Boolean> {
    val spec = AsrModelSpec.runnableForLanguage(language) { it.id in settings.asrReady }
        ?: return settings.vadReady to (settings.vadDownloadProgress >= 0)
    return (spec.id in settings.asrReady) to (spec.id in settings.asrDownloadProgress)
}

internal fun initialSetupState(
    cur: SetupUiState,
    settings: SettingsUiState,
    validConnections: Set<String>,
): SetupUiState {
    val lang = VoiceLanguage.fromCode(settings.voiceLanguage)
    val mode = when {
        lang.localOnly -> SetupMode.OFFLINE
        !lang.offline -> SetupMode.SMART
        settings.agentEnabled -> SetupMode.SMART
        settings.voiceEnabled -> SetupMode.OFFLINE
        else -> SetupMode.SMART
    }
    val connection = if (!lang.offline) {
        LlmConnectionResolver.ID_OPENROUTER
    } else {
        settings.primaryConn.takeIf { it in validConnections }
            ?: LlmConnectionResolver.ID_OPENROUTER
    }
    // Polish and Ukrainian are already chosen with the app language: nothing to ask on the first step.
    val step = if (lang.localOnly) SetupStep.ACCESS else cur.step
    return cur.copy(
        step = step,
        language = lang.code,
        mode = mode,
        connection = connection,
        steps = stepsFor(mode, lang.localOnly),
        canAdvance = canAdvanceFor(step, mode, connection, settings),
    )
}

/** [ask] requests the next missing access; [asking] while the answer is awaited. */
internal class AccessRequest(val asking: Boolean, val ask: () -> Unit)
