package com.bydmate.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.setup.AndroidSetupPresetRuntime
import com.bydmate.app.voice.ContinuousAsr
import com.bydmate.app.voice.TtsEngine
import com.bydmate.app.voice.TtsGender
import com.bydmate.app.voice.TtsModelManager
import com.bydmate.app.voice.TtsVoiceCatalog
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceModelDownloads
import com.bydmate.app.voice.online.TtsRouter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single owner of a voice-language change: persists the language, applies the agent policy
 * (local-only languages switch the cloud agent off), reconciles voice and TTS source, warms the ASR.
 */
@Singleton
class VoiceLanguageSwitcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val voiceModelDownloads: VoiceModelDownloads,
    private val ttsEngine: TtsEngine,
    private val continuousAsr: ContinuousAsr,
) {
    data class Result(val language: VoiceLanguage, val agentEnabled: Boolean, val ttsVoice: String, val ttsSource: String)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun switch(code: String): Result {
        val target = VoiceLanguage.fromCode(code)
        val prefs = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
        val previous = VoiceLanguage.fromCode(prefs.getString(VoiceLanguage.PREF_KEY, null))
        val wasEnabled = settingsRepository.isAgentEnabled()
        prefs.edit().putString(VoiceLanguage.PREF_KEY, target.code).apply()
        val agentEnabled = agentPolicy(prefs, target, previous, wasEnabled)
        if (agentEnabled != wasEnabled) settingsRepository.setAgentEnabled(agentEnabled)
        if (target.localOnly || target != previous) reconcileVoice(target)
        if (target != previous) scope.launch { runCatching { continuousAsr.warmUp() } }
        val voice = prefs.getString("tts_voice", TtsModelManager.DEFAULT_VOICE_ID) ?: TtsModelManager.DEFAULT_VOICE_ID
        val source = prefs.getString("tts_source", TtsRouter.OFFLINE) ?: TtsRouter.OFFLINE
        return Result(target, agentEnabled, TtsVoiceCatalog.byId(voice).id, source)
    }

    private fun agentPolicy(prefs: SharedPreferences, target: VoiceLanguage, previous: VoiceLanguage, wasEnabled: Boolean): Boolean {
        val turningOn = !target.offline && !wasEnabled
        return when {
            target.localOnly -> false.also { prefs.edit().remove(PREF_AGENT_ON_FOR_LANGUAGE).apply() }
            turningOn -> true.also { prefs.edit().putBoolean(PREF_AGENT_ON_FOR_LANGUAGE, true).apply() }
            target != previous && target.offline && prefs.getBoolean(PREF_AGENT_ON_FOR_LANGUAGE, false) ->
                false.also { prefs.edit().remove(PREF_AGENT_ON_FOR_LANGUAGE).apply() }
            else -> wasEnabled
        }
    }

    private suspend fun reconcileVoice(language: VoiceLanguage) {
        val prefs = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
        val gender = if (prefs.getString("agent_gender", "m") == "f") TtsGender.FEMALE else TtsGender.MALE
        val currentVoice = TtsVoiceCatalog.byId(
            prefs.getString("tts_voice", TtsModelManager.DEFAULT_VOICE_ID) ?: TtsModelManager.DEFAULT_VOICE_ID,
        )
        val currentSource = prefs.getString("tts_source", TtsRouter.OFFLINE) ?: TtsRouter.OFFLINE
        val (nextVoice, nextSource) = AndroidSetupPresetRuntime.resolveVoiceForLanguage(
            target = language,
            gender = gender,
            currentVoice = currentVoice,
            currentSource = currentSource,
            readyVoices = voiceModelDownloads.state.value.ttsReady,
            hasOpenRouterKey = settingsRepository.getString(SettingsRepository.KEY_OPENROUTER_API_KEY, "").isNotBlank(),
        )
        if (nextVoice.id != currentVoice.id) {
            prefs.edit().putString("tts_voice", nextVoice.id).apply()
            ttsEngine.reload()
        }
        if (nextSource != currentSource) prefs.edit().putString("tts_source", nextSource).apply()
    }

    companion object {
        const val PREF_AGENT_ON_FOR_LANGUAGE = "agent_on_for_language"
    }
}
