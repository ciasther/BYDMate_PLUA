package com.bydmate.app.ui.assist

import com.bydmate.app.voice.CloseReason
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TalkStatusTest {

    private val asking = VoiceUiState.Asking(VoiceQuestion(1, "Otworzyć?", VoiceQuestion.Kind.CONFIRM, listOf("tak", "nie")))
    private val results = mapOf(
        VoiceUiState.Done("zamknij okna") to TalkStatus.DONE,
        VoiceUiState.NoData("ile przejadę", "Brak danych") to TalkStatus.NO_DATA,
        VoiceUiState.Blocked("Jedziesz") to TalkStatus.BLOCKED,
        VoiceUiState.NotUnderstood("hmm") to TalkStatus.NOT_UNDERSTOOD,
        VoiceUiState.AgentAnswer("Zostało 45 procent") to TalkStatus.ANSWER,
    )

    @Test fun `an open conversation follows the microphone`() {
        val expected = mapOf(
            MicPhase.OPENING to TalkStatus.PREPARING,
            MicPhase.OPEN to TalkStatus.LISTENING,
            MicPhase.HEARING to TalkStatus.HEARING,
            MicPhase.BUSY to TalkStatus.RECOGNIZING,
            MicPhase.SPEAKING to TalkStatus.SPEAKING,
        )
        for (state in listOf(VoiceUiState.Idle, VoiceUiState.Listening)) {
            for ((mic, status) in expected) assertEquals("$state $mic", status, talkStatus(state, mic, listening = true))
        }
    }

    @Test fun `a closed microphone is never shown as listening`() {
        for (state in listOf(VoiceUiState.Idle, VoiceUiState.Listening)) {
            assertEquals(TalkStatus.PREPARING, talkStatus(state, MicPhase.CLOSED, listening = true))
            assertEquals(TalkStatus.IDLE, talkStatus(state, MicPhase.CLOSED, listening = false))
        }
    }

    @Test fun `work in progress and the end do not depend on the microphone`() {
        for (mic in MicPhase.entries) {
            assertEquals(TalkStatus.PREPARING, talkStatus(VoiceUiState.Preparing, mic, true))
            assertEquals(TalkStatus.RECOGNIZING, talkStatus(VoiceUiState.Thinking, mic, true))
            assertEquals(TalkStatus.WORKING, talkStatus(VoiceUiState.Working("x"), mic, true))
            assertEquals(TalkStatus.CLOSED, talkStatus(VoiceUiState.Closing(CloseReason.SILENCE), mic, false))
        }
    }

    @Test fun `a question is asked first, then waits for the driver`() {
        assertEquals(TalkStatus.QUESTION, talkStatus(asking, MicPhase.SPEAKING, true))
        assertEquals(TalkStatus.WAITING, talkStatus(asking, MicPhase.OPEN, true))
    }

    @Test fun `a result stays on show until the driver speaks again`() {
        for ((state, status) in results) {
            assertEquals("$state", status, talkStatus(state, MicPhase.OPEN, true))
            assertEquals("$state", status, talkStatus(state, MicPhase.CLOSED, false))
            assertEquals("$state", TalkStatus.HEARING, talkStatus(state, MicPhase.HEARING, true))
        }
        assertEquals(TalkStatus.SPEAKING, talkStatus(VoiceUiState.AgentAnswer("x"), MicPhase.SPEAKING, true))
    }

    @Test fun `green is only for the driver's turn and a success, no two states share a title`() {
        assertEquals(
            setOf(TalkStatus.LISTENING, TalkStatus.HEARING, TalkStatus.DONE),
            TalkStatus.entries.filter { it.tone == TalkTone.YOU }.toSet(),
        )
        assertEquals(TalkStatus.entries.size, TalkStatus.entries.map { it.title }.toSet().size)
    }

    @Test fun `the talk button ends an open conversation and one still warming up, else it starts one`() {
        val states = results.keys + asking + VoiceUiState.Idle + VoiceUiState.Listening + VoiceUiState.Closing(CloseReason.SILENCE)
        for (state in states) {
            assertEquals("$state", true, talkCanEnd(state, listening = true))
            assertEquals("$state", false, talkCanEnd(state, listening = false))
        }
        for (listening in listOf(true, false)) assertEquals(true, talkCanEnd(VoiceUiState.Preparing, listening))
    }

    @Test fun `the microphone level alone emits nothing`() = runTest(UnconfinedTestDispatcher()) {
        val mic = MutableStateFlow(MicStatus(MicPhase.OPEN))
        val seen = mutableListOf<TalkStatus>()
        val job = launch { talkStatusFlow(MutableStateFlow(VoiceUiState.Listening), mic, MutableStateFlow(true)).toList(seen) }
        for (level in 1..10) mic.value = MicStatus(MicPhase.OPEN, level / 10f)
        mic.value = MicStatus(MicPhase.HEARING, 0.5f)
        job.cancel()
        assertEquals(listOf(TalkStatus.LISTENING, TalkStatus.HEARING), seen)
    }
}
