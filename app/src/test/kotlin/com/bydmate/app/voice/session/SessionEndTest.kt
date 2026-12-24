package com.bydmate.app.voice.session

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.bydmate.app.R
import com.bydmate.app.voice.CloseReason
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.awaitTrue
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.CoroutineContext

/** How a conversation ends: always with a reason on the card, never with a dead one left behind. */
class SessionEndTest {

    /** Runs nothing until [release]: a session thread that is slow to start. */
    private class Held : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        @Volatile private var open = false
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (open) Dispatchers.Default.dispatch(context, block) else waiting += block
        }
        fun release() {
            open = true
            while (true) Dispatchers.Default.dispatch(Dispatchers.Default, waiting.poll() ?: return)
        }
    }

    @Test fun `the reason stays on the card for a moment, then it is idle`() {
        val r = LocalVoiceRig(VoiceLanguage.PL)
        assertEquals(1_600L, r.controller.closingDelayMs)
        r.controller.closingDelayMs = 400L
        r.start()
        r.controller.endByTouch()
        awaitTrue { !r.controller.sessionActive() }
        assertEquals(VoiceUiState.Closing(CloseReason.USER), r.controller.state.value)
        assertEquals(MicPhase.CLOSED, r.controller.mic.value.phase)
        awaitTrue(3_000) { r.controller.state.value == VoiceUiState.Idle }
    }

    @Test fun `the key silences a speaking local assistant and only then ends the conversation`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val r = LocalVoiceRig(language)
            r.start()
            r.audibleNow = true
            r.controller.onPttPressed()
            assertTrue("$language", r.controller.listening.value)
            r.audibleNow = false
            r.controller.onPttPressed()
            awaitTrue { !r.controller.sessionActive() }
        }
    }

    @Test fun `ended before it could start it leaves no dead session, and the next one works`() {
        val r = LocalVoiceRig(VoiceLanguage.PL)
        val held = Held()
        r.controller.sessionDispatcher = held
        r.controller.onPttPressed()
        awaitTrue { r.controller.listening.value }
        r.controller.endByTouch()
        held.release()
        awaitTrue { !r.controller.sessionActive() }
        assertFalse(r.controller.listening.value)

        r.start()
        r.say("zamknij wszystkie okna")
        assertEquals(listOf("车窗关闭"), r.dispatched)
        r.stop()
    }

    @Test fun `without the microphone permission no session opens, the card and the voice say so, and a granted one works`() {
        for ((language, why) in listOf(
            VoiceLanguage.PL to "Nie mam zgody na mikrofon. Włącz ją w aplikacji",
            VoiceLanguage.UK to "Немає дозволу на мікрофон. Увімкніть його в застосунку",
        )) {
            val ctx = mockk<Context>(relaxed = true)
            var granted = PackageManager.PERMISSION_DENIED
            every { ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) } answers { granted }
            every { ctx.getString(R.string.card_close_no_mic) } returns "no microphone"
            val r = LocalVoiceRig(language, ctx = ctx)
            val answers = CopyOnWriteArrayList<String>()
            r.controller.showAnswerHook = { answers += it }

            r.controller.onPttPressed()
            awaitTrue { r.spoken.isNotEmpty() && answers.isNotEmpty() }
            assertEquals(listOf(why), r.spoken.map { it.first })
            assertEquals(listOf("no microphone"), answers.toList())
            assertEquals(VoiceUiState.Closing(CloseReason.NO_MIC), r.statuses.last().first)
            assertEquals(MicPhase.CLOSED, r.controller.mic.value.phase)
            assertFalse(r.controller.sessionActive() || r.controller.listening.value)
            assertEquals("the microphone was not touched", 0, r.eventSubscribers)
            assertEquals("no microphone", r.journal.entries.value.single().reason)

            granted = PackageManager.PERMISSION_GRANTED
            r.start()
            r.say(if (language == VoiceLanguage.PL) "zamknij wszystkie okna" else "зачини всі вікна")
            assertEquals(listOf("车窗关闭"), r.dispatched)
            r.stop()
        }
    }

    @Test fun `without the speech files no session opens and the voice says what is missing`() {
        for ((language, why) in listOf(
            VoiceLanguage.PL to "Brakuje plików mowy. Przygotuj asystenta w aplikacji",
            VoiceLanguage.UK to "Бракує файлів мовлення. Підготуйте асистента в застосунку",
        )) {
            val r = LocalVoiceRig(language)
            r.asrReady = false
            r.controller.onPttPressed()
            awaitTrue { r.spoken.isNotEmpty() }
            assertEquals(listOf(why), r.spoken.map { it.first })
            assertTrue((r.controller.state.value as VoiceUiState.Blocked).needsSetup)
            assertFalse(r.controller.sessionActive())

            r.asrReady = true
            r.start()
            r.stop()
        }
    }

    @Test fun `ended by words it says goodbye with a reason`() {
        for ((language, end) in listOf(VoiceLanguage.PL to "koniec", VoiceLanguage.UK to "кінець")) {
            val r = LocalVoiceRig(language)
            r.start()
            r.say(end)
            awaitTrue { !r.controller.sessionActive() }
            assertTrue("$language", r.statuses.any { it.first == VoiceUiState.Closing(CloseReason.DONE) })
            assertTrue(r.actions.isEmpty())
        }
    }
}
