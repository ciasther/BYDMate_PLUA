package com.bydmate.app.ui.setup

import com.bydmate.app.voice.AsrModelSpec
import com.bydmate.app.voice.VoiceModelDownloads
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Recognition (671 MB) and voice (145 MB) of the PL/UA assistant as the driver sees them: one download. */
class LocalSetupDownloadTest {

    private val new = AsrModelSpec.PARAKEET_V3_FP_PL_UK
    private val old = AsrModelSpec.PARAKEET_V3_PL_UK
    private val voice = "mark"

    private fun plan(state: VoiceModelDownloads.State) = localDownloadPlan(state, voice)

    @Test fun `with nothing on disk both parts are missing`() {
        assertEquals(
            LocalDownloadPlan(missingMb = 671 + 145, progress = 0, ready = false, running = false, failed = false),
            plan(VoiceModelDownloads.State()),
        )
    }

    @Test fun `an install of the old or the new model needs no recognition download`() {
        for (spec in listOf(old, new)) {
            val asrOnly = plan(VoiceModelDownloads.State(asrReady = setOf(spec.id)))
            assertEquals(spec.id, 145, asrOnly.missingMb)
            assertFalse(spec.id, asrOnly.ready)

            val both = plan(VoiceModelDownloads.State(asrReady = setOf(spec.id), ttsReady = setOf(voice)))
            assertEquals(spec.id, LocalDownloadPlan(0, 100, ready = true, running = false, failed = false), both)
        }
    }

    @Test fun `a Russian model does not count as Polish and Ukrainian recognition`() {
        val state = VoiceModelDownloads.State(
            asrReady = setOf(AsrModelSpec.GIGAAM_V3_RU.id, AsrModelSpec.GIGAAM_V4_RU_EN.id), ttsReady = setOf(voice),
        )
        assertFalse(plan(state).ready)
        assertEquals(671, plan(state).missingMb)
    }

    @Test fun `progress weighs both parts by size`() {
        val half = plan(VoiceModelDownloads.State(asrProgress = mapOf(new.id to 50), ttsProgress = mapOf(voice to 0)))
        assertEquals(50 * 671 / 816, half.progress)
        assertTrue(half.running)
        val voiceLeft = plan(VoiceModelDownloads.State(asrReady = setOf(new.id), ttsProgress = mapOf(voice to 0)))
        assertEquals(100 * 671 / 816, voiceLeft.progress)
    }

    @Test fun `a failure of either part is shown`() {
        assertTrue(plan(VoiceModelDownloads.State(asrFailure = mapOf(new.id to RuntimeException()))).failed)
        assertTrue(plan(VoiceModelDownloads.State(ttsFailed = setOf(voice))).failed)
    }

    private fun downloads(state: VoiceModelDownloads.State = VoiceModelDownloads.State()) =
        mockk<VoiceModelDownloads>(relaxed = true) { every { this@mockk.state } returns MutableStateFlow(state) }

    private fun verifyStarted(downloads: VoiceModelDownloads, asr: Int, tts: Int) {
        verify(exactly = asr) { downloads.downloadAsr(new) }
        verify(exactly = tts) { downloads.downloadTts(voice) }
        verify(exactly = 0) { downloads.downloadAsr(old) }
    }

    @Test fun `on wifi both parts start at once`() {
        val downloads = downloads()
        val setup = LocalSetupDownload(downloads, onWifi = { true })
        setup.start(voice)
        assertFalse(setup.needsConsent.value)
        verifyStarted(downloads, asr = 1, tts = 1)
    }

    @Test fun `off wifi nothing starts before a yes, and the yes is asked for once`() {
        val downloads = downloads()
        val setup = LocalSetupDownload(downloads, onWifi = { false })
        setup.start(voice)
        assertTrue(setup.needsConsent.value)
        verifyStarted(downloads, asr = 0, tts = 0)

        setup.agree(voice)
        assertFalse(setup.needsConsent.value)
        verifyStarted(downloads, asr = 1, tts = 1)

        setup.start(voice)
        assertFalse(setup.needsConsent.value)
    }

    @Test fun `with the old model working only the voice is fetched, and nothing when both work`() {
        val oldOnly = downloads(VoiceModelDownloads.State(asrReady = setOf(old.id)))
        LocalSetupDownload(oldOnly, onWifi = { true }).start(voice)
        verifyStarted(oldOnly, asr = 0, tts = 1)

        val both = downloads(VoiceModelDownloads.State(asrReady = setOf(old.id), ttsReady = setOf(voice)))
        val setup = LocalSetupDownload(both, onWifi = { false })
        setup.start(voice)
        assertFalse("nothing to ask about", setup.needsConsent.value)
        verifyStarted(both, asr = 0, tts = 0)
    }

    @Test fun `the bilingual assistant is stored in the app language, elsewhere a Ukrainian choice stays`() {
        for (current in listOf("ru", "pl", "uk")) {
            assertEquals("pl", bilingualCode(appLanguage = "pl", current = current))
            assertEquals("uk", bilingualCode(appLanguage = "uk", current = current))
        }
        assertEquals("uk", bilingualCode(appLanguage = "en", current = "uk"))
        assertEquals("pl", bilingualCode(appLanguage = "en", current = "pl"))
        assertEquals("pl", bilingualCode(appLanguage = "ru", current = "ru"))
    }
}
