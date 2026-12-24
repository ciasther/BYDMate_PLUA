package com.bydmate.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocaleBootstrapTest {

    @Test
    fun `an old install that updates keeps Russian on any system`() {
        for (system in listOf("ru", "uk", "pl", "zh", "en", "")) {
            assertEquals(system, "ru", decideLanguage(setupCompleted = true, systemLanguage = system))
        }
    }

    @Test
    fun `a fresh install is Ukrainian on a Ukrainian system and Polish on any other`() {
        assertEquals("uk", decideLanguage(setupCompleted = false, systemLanguage = "uk"))
        for (system in listOf("pl", "zh", "en", "ru", "")) {
            assertEquals(system, "pl", decideLanguage(setupCompleted = false, systemLanguage = system))
        }
    }

    @Test
    fun `Polish and Ukrainian apps get their own assistant when none was chosen`() {
        assertEquals("pl", voiceLanguageToStore(storedVoiceLanguage = null, appLanguage = "pl"))
        assertEquals("uk", voiceLanguageToStore(storedVoiceLanguage = null, appLanguage = "uk"))
    }

    @Test
    fun `a chosen assistant language and other app languages are left alone`() {
        for (stored in listOf("ru", "en", "pl", "uk", "de")) {
            assertNull(stored, voiceLanguageToStore(storedVoiceLanguage = stored, appLanguage = "pl"))
        }
        for (app in listOf("ru", "en", "zh", "be", "es", "pt")) {
            assertNull(app, voiceLanguageToStore(storedVoiceLanguage = null, appLanguage = app))
        }
    }
}
