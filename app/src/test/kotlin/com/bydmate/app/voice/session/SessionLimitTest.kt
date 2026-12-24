package com.bydmate.app.voice.session

import com.bydmate.app.voice.CloseReason
import com.bydmate.app.voice.GigaAmAsrEngine
import com.bydmate.app.voice.GigaAmModelManager
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.RecognizerHandle
import com.bydmate.app.voice.VadHandle
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.awaitTrue
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The longest a PL/UK session listens is two windows. The real recognizer loop, the phrase ending in the very frame the limit passes in. */
class SessionLimitTest {

    /** Hears speech in every frame until [last], which brings the whole phrase. */
    private class OnePhrase(private val last: Int) : VadHandle {
        private var frames = 0
        private var ready = false
        override fun acceptWaveform(samples: FloatArray) {
            frames++
            ready = frames == last
        }
        override fun isSpeechDetected() = frames < last
        override fun empty() = !ready
        override fun front() = FloatArray(FRAME)
        override fun pop() { ready = false }
        override fun close() = Unit
    }

    private class Hears(private val text: String) : RecognizerHandle {
        override fun decode(samples: FloatArray, hotwords: String): String = text
        override fun close() = Unit
    }

    /** A session that has listened for exactly [LIMIT_S] seconds, the last of which ends a phrase recognized as [text]. */
    private fun atTheLimit(language: VoiceLanguage, text: String): LocalVoiceRig {
        val r = LocalVoiceRig(language)
        val files = mockk<GigaAmModelManager> { every { isReady() } returns true }
        r.listenWith(GigaAmAsrEngine(files, { Hears(text) }, { OnePhrase(LIMIT_S) }))
        r.controller.onPttPressed()
        awaitTrue { r.frames.subscriptionCount.value >= 1 }
        repeat(LIMIT_S) { awaitTrue { r.frames.tryEmit(ShortArray(FRAME)) } }
        return r
    }

    @Test fun `a phrase that ends as the limit passes is still carried out, the conversation goes on`() {
        for ((language, text) in listOf(VoiceLanguage.PL to "zamknij wszystkie okna", VoiceLanguage.UK to "зачини всі вікна")) {
            val r = atTheLimit(language, text)
            awaitTrue { r.spoken.isNotEmpty() || !r.controller.sessionActive() }
            assertEquals("$language", listOf("车窗关闭"), r.dispatched)
            assertTrue("$language: not closed before the phrase, nor by it", r.controller.sessionActive())
            assertTrue(r.statuses.none { it.first is VoiceUiState.Closing })
            r.stop()
        }
    }

    @Test fun `a noise without words that ends as the limit passes closes it at once`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val r = atTheLimit(language, "")
            awaitTrue { !r.controller.sessionActive() }
            assertEquals(VoiceUiState.Closing(CloseReason.SILENCE), r.statuses.last { it.first != VoiceUiState.Idle }.first)
            assertTrue(r.actions.isEmpty())
        }
    }

    private companion object {
        /** One second of sound. */
        const val FRAME = 16_000

        /** Twice the 12 s of the first window. */
        const val LIMIT_S = 24
    }
}
