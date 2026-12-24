package com.bydmate.app.ui.setup

import com.bydmate.app.voice.AsrModelSpec
import com.bydmate.app.voice.TtsVoiceCatalog
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceModelDownloads
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Recognition and voice of the local assistant shown as one download. [missingMb]: parts not on disk yet. */
data class LocalDownloadPlan(
    val missingMb: Int,
    val progress: Int,
    val ready: Boolean,
    val running: Boolean,
    val failed: Boolean,
)

private const val BYTES_IN_MB = 1_000_000L

/** PL and UA share one model. */
private val ASR = AsrModelSpec.PARAKEET_V3_FP_PL_UK

/** An install of the previous model counts too: it works, the better one is offered in the settings. */
private fun recognitionReady(state: VoiceModelDownloads.State): Boolean =
    AsrModelSpec.runnableForLanguage(VoiceLanguage.PL) { it.id in state.asrReady }?.id in state.asrReady

internal fun localDownloadPlan(state: VoiceModelDownloads.State, voiceId: String): LocalDownloadPlan {
    val asrReady = recognitionReady(state)
    val ttsReady = voiceId in state.ttsReady
    val asrMb = (ASR.archiveBytes / BYTES_IN_MB).toInt()
    val ttsMb = TtsVoiceCatalog.byId(voiceId).sizeMb
    val asrPct = if (asrReady) 100 else state.asrProgress[ASR.id] ?: 0
    val ttsPct = if (ttsReady) 100 else state.ttsProgress[voiceId] ?: 0
    return LocalDownloadPlan(
        missingMb = (if (asrReady) 0 else asrMb) + (if (ttsReady) 0 else ttsMb),
        progress = (asrPct * asrMb + ttsPct * ttsMb) / (asrMb + ttsMb),
        ready = asrReady && ttsReady,
        running = ASR.id in state.asrProgress || voiceId in state.ttsProgress,
        failed = ASR.id in state.asrFailure || voiceId in state.ttsFailed,
    )
}

/** Starts whatever is missing: at once on Wi-Fi, after a yes on any other network. */
class LocalSetupDownload internal constructor(
    private val downloads: VoiceModelDownloads,
    private val onWifi: () -> Boolean,
) {
    val state: StateFlow<VoiceModelDownloads.State> = downloads.state

    private val _needsConsent = MutableStateFlow(false)
    val needsConsent: StateFlow<Boolean> = _needsConsent.asStateFlow()

    private var agreed = false

    fun start(voiceId: String) {
        val plan = localDownloadPlan(downloads.state.value, voiceId)
        if (plan.ready) return
        _needsConsent.value = !plan.running && !agreed && !onWifi()
        if (_needsConsent.value) return
        if (!recognitionReady(downloads.state.value)) downloads.downloadAsr(ASR)
        if (voiceId !in downloads.state.value.ttsReady) downloads.downloadTts(voiceId)
    }

    fun agree(voiceId: String) {
        agreed = true
        start(voiceId)
    }
}
