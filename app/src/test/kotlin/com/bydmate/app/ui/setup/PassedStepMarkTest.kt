package com.bydmate.app.ui.setup

import com.bydmate.app.ui.settings.SettingsUiState
import com.bydmate.app.voice.AsrModelSpec
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.online.TtsRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The tick in the wizard's step list belongs only to a step that is really done. */
class PassedStepMarkTest {

    private val nothing = LocalDownloadPlan(missingMb = 816, progress = 0, ready = false, running = false, failed = false)
    private val offline = SettingsUiState(ttsSource = TtsRouter.OFFLINE, ttsVoice = "mark")

    private fun mark(
        step: SetupStep,
        settings: SettingsUiState = offline,
        micNeeded: Boolean = false,
        access: AssistantAccess = AssistantAccess(mic = false, overlay = false),
        plan: LocalDownloadPlan = nothing,
    ) = passedStepMark(step, SetupUiState(language = "ru", micNeeded = micNeeded), settings, access, plan)

    @Test fun `permissions are done only when both are given`() {
        fun access(mic: Boolean, overlay: Boolean) = mark(SetupStep.ACCESS, access = AssistantAccess(mic, overlay))
        assertEquals(StepMark.DONE, access(mic = true, overlay = true))
        assertEquals(StepMark.SKIPPED, access(mic = true, overlay = false))
        assertEquals(StepMark.SKIPPED, access(mic = false, overlay = true))
    }

    @Test fun `the download is done when on disk, keeps its number while it runs`() {
        assertEquals(StepMark.DONE, mark(SetupStep.DOWNLOAD, plan = nothing.copy(ready = true)))
        assertEquals(StepMark.NUMBER, mark(SetupStep.DOWNLOAD, plan = nothing.copy(running = true, progress = 40)))
        assertEquals(StepMark.SKIPPED, mark(SetupStep.DOWNLOAD))
        assertEquals(StepMark.SKIPPED, mark(SetupStep.DOWNLOAD, plan = nothing.copy(failed = true)))
    }

    @Test fun `the voice is done when the chosen one is on disk or it is an online one`() {
        assertEquals(StepMark.DONE, mark(SetupStep.VOICE, offline.copy(ttsReadyVoices = setOf("mark"))))
        assertEquals(StepMark.NUMBER, mark(SetupStep.VOICE, offline.copy(ttsDownloadProgress = mapOf("mark" to 10))))
        assertEquals(StepMark.SKIPPED, mark(SetupStep.VOICE))
        assertEquals("another voice", StepMark.SKIPPED, mark(SetupStep.VOICE, offline.copy(ttsReadyVoices = setOf("other"))))
        assertEquals(StepMark.DONE, mark(SetupStep.VOICE, offline.copy(ttsSource = "online")))
    }

    @Test fun `recognition is done when its model is on disk`() {
        val model = AsrModelSpec.forLanguage(VoiceLanguage.RU)!!.id
        assertEquals(StepMark.DONE, mark(SetupStep.RECOGNITION, offline.copy(asrReady = setOf(model))))
        assertEquals(StepMark.NUMBER, mark(SetupStep.RECOGNITION, offline.copy(asrDownloadProgress = mapOf(model to 1))))
        assertEquals(StepMark.SKIPPED, mark(SetupStep.RECOGNITION))
    }

    @Test fun `the button is done only with the microphone allowed`() {
        assertEquals(StepMark.DONE, mark(SetupStep.BUTTON, micNeeded = false))
        assertEquals(StepMark.SKIPPED, mark(SetupStep.BUTTON, micNeeded = true))
    }

    @Test fun `with nothing given or downloaded only the plain choices are ticked`() {
        val choices = setOf(SetupStep.LANGUAGE, SetupStep.MODE, SetupStep.CONNECTION, SetupStep.TEST)
        for (step in SetupStep.entries - choices) assertNotEquals("$step", StepMark.DONE, mark(step, micNeeded = true))
        for (step in choices) assertEquals("$step", StepMark.DONE, mark(step, micNeeded = true))
    }
}
