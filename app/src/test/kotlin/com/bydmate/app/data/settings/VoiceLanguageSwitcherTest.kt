package com.bydmate.app.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.local.dao.FakeSettingsDao
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.voice.ContinuousAsr
import com.bydmate.app.voice.RuStressMarker
import com.bydmate.app.voice.TtsEngine
import com.bydmate.app.voice.TtsVoiceCatalog
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceModelDownloads
import com.bydmate.app.voice.online.TtsRouter
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VoiceLanguageSwitcherTest {
    private lateinit var ctx: Context
    private lateinit var dao: FakeSettingsDao
    private lateinit var repo: SettingsRepository
    private val tts = mockk<TtsEngine>(relaxed = true)
    private val asr = mockk<ContinuousAsr>(relaxed = true)

    private val prefs get() = ctx.getSharedPreferences("voice", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        prefs.edit().clear().commit()
        dao = FakeSettingsDao()
        repo = SettingsRepository(dao, mockk<LocalePreferences>(relaxed = true))
    }

    private fun switcher(): VoiceLanguageSwitcher {
        val downloads = VoiceModelDownloads(
            tts = mockk(relaxed = true),
            gigaAm = mockk(relaxed = true),
            ruStressMarker = RuStressMarker { null },
            continuousAsr = asr,
            scope = CoroutineScope(SupervisorJob()),
        )
        return VoiceLanguageSwitcher(ctx, repo, downloads, tts, asr)
    }

    private fun seedRussianWithAgent(source: String = TtsRouter.OFFLINE) {
        prefs.edit().putString(VoiceLanguage.PREF_KEY, "ru").putString("agent_gender", "m")
            .putString("tts_voice", "dmitri").putString("tts_source", source)
            .putBoolean(VoiceLanguageSwitcher.PREF_AGENT_ON_FOR_LANGUAGE, true).commit()
        dao.map[SettingsRepository.KEY_AGENT_ENABLED] = "true"
    }

    @Test
    fun `RU to PL turns the agent off and drops the agent-on-for-language mark`() = runTest {
        seedRussianWithAgent()

        val result = switcher().switch("pl")

        assertEquals(VoiceLanguage.PL, result.language)
        assertFalse(result.agentEnabled)
        assertEquals("false", dao.map[SettingsRepository.KEY_AGENT_ENABLED])
        assertFalse(prefs.contains(VoiceLanguageSwitcher.PREF_AGENT_ON_FOR_LANGUAGE))
        assertEquals("pl", prefs.getString(VoiceLanguage.PREF_KEY, null))
    }

    @Test
    fun `RU to PL picks a Polish-speaking voice and the offline source`() = runTest {
        seedRussianWithAgent(source = "gemini")

        val result = switcher().switch("pl")

        assertTrue(TtsVoiceCatalog.byId(result.ttsVoice).speaks(VoiceLanguage.PL))
        assertEquals(TtsRouter.OFFLINE, result.ttsSource)
        assertEquals(result.ttsVoice, prefs.getString("tts_voice", null))
        assertEquals(TtsRouter.OFFLINE, prefs.getString("tts_source", null))
        verify { tts.reload() }
    }

    @Test
    fun `PL to PL still forces the offline source and keeps the agent off`() = runTest {
        prefs.edit().putString(VoiceLanguage.PREF_KEY, "pl").putString("tts_source", "gemini").commit()
        dao.map[SettingsRepository.KEY_AGENT_ENABLED] = "true"

        val result = switcher().switch("pl")

        assertFalse(result.agentEnabled)
        assertEquals(TtsRouter.OFFLINE, prefs.getString("tts_source", null))
    }

    @Test
    fun `PL to RU leaves the agent off and gives a Russian-speaking voice`() = runTest {
        prefs.edit().putString(VoiceLanguage.PREF_KEY, "pl").putString("agent_gender", "m")
            .putString("tts_voice", TtsVoiceCatalog.byGender(com.bydmate.app.voice.TtsGender.MALE, VoiceLanguage.PL).first().id)
            .commit()
        dao.map[SettingsRepository.KEY_AGENT_ENABLED] = "false"

        val result = switcher().switch("ru")

        assertEquals(VoiceLanguage.RU, result.language)
        assertFalse(result.agentEnabled)
        assertEquals("false", dao.map[SettingsRepository.KEY_AGENT_ENABLED])
        assertTrue(TtsVoiceCatalog.byId(result.ttsVoice).speaks(VoiceLanguage.RU))
    }

    @Test
    fun `a user-enabled agent survives a switch between offline languages`() = runTest {
        prefs.edit().putString(VoiceLanguage.PREF_KEY, "ru").commit()
        dao.map[SettingsRepository.KEY_AGENT_ENABLED] = "true"

        val result = switcher().switch("en")

        assertTrue(result.agentEnabled)
        assertEquals("true", dao.map[SettingsRepository.KEY_AGENT_ENABLED])
    }

    @Test
    fun `online-only language turns the agent on and back to offline turns it off again`() = runTest {
        prefs.edit().putString(VoiceLanguage.PREF_KEY, "ru").commit()
        val s = switcher()

        assertTrue(s.switch("de").agentEnabled)
        assertTrue(prefs.getBoolean(VoiceLanguageSwitcher.PREF_AGENT_ON_FOR_LANGUAGE, false))
        assertFalse(s.switch("en").agentEnabled)
        assertFalse(prefs.contains(VoiceLanguageSwitcher.PREF_AGENT_ON_FOR_LANGUAGE))
    }

    @Test
    fun `an unknown code falls back to Russian`() = runTest {
        prefs.edit().putString(VoiceLanguage.PREF_KEY, "pl").commit()

        val result = switcher().switch("xx")

        assertEquals(VoiceLanguage.RU, result.language)
        assertEquals("ru", prefs.getString(VoiceLanguage.PREF_KEY, null))
    }
}
