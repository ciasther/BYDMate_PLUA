package com.bydmate.app.ui.overlay

import com.bydmate.app.voice.VoiceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayStatusTest {

    private val labels = OverlayLabels(
        listening = "L-listen", listeningHint = "L-listen-hint", noSpeech = "L-nospeech", noSpeechHint = "L-nospeech-hint",
        recognizing = "L-recog", working = "L-work", done = "L-done", notUnderstood = "L-notund", failed = "L-fail", answer = "L-answer",
    )
    private val hint = "try: open the trunk"

    private fun status(state: VoiceUiState, h: String? = hint) = overlayStatus(state, h, labels)

    @Test fun `every driver-visible state has its own kind and title`() {
        val states = listOf(
            VoiceUiState.Listening, VoiceUiState.NotUnderstood(""), VoiceUiState.NotUnderstood("abc"), VoiceUiState.Working("abc"),
            VoiceUiState.Thinking, VoiceUiState.Blocked("why"), VoiceUiState.Done("abc"), VoiceUiState.AgentAnswer("hi"),
        )
        val statuses = states.map { status(it) }
        assertEquals(statuses.toString(), states.size, statuses.map { it.kind }.toSet().size)
        assertEquals(statuses.toString(), states.size, statuses.map { it.title }.toSet().size)
    }

    @Test fun `kinds and titles match the state`() {
        assertEquals(OverlayKind.LISTENING to "L-listen", status(VoiceUiState.Listening).let { it.kind to it.title })
        assertEquals(OverlayKind.NO_SPEECH to "L-nospeech", status(VoiceUiState.NotUnderstood("")).let { it.kind to it.title })
        assertEquals(OverlayKind.NOT_UNDERSTOOD to "L-notund", status(VoiceUiState.NotUnderstood("abc")).let { it.kind to it.title })
        assertEquals(OverlayKind.WORKING to "L-work", status(VoiceUiState.Working("abc")).let { it.kind to it.title })
        assertEquals(OverlayKind.RECOGNIZING to "L-recog", status(VoiceUiState.Thinking).let { it.kind to it.title })
        assertEquals(OverlayKind.FAILED to "L-fail", status(VoiceUiState.Blocked("x")).let { it.kind to it.title })
        assertEquals(OverlayKind.DONE to "L-done", status(VoiceUiState.Done("abc")).let { it.kind to it.title })
        assertEquals(OverlayKind.ANSWER to "L-answer", status(VoiceUiState.AgentAnswer("x")).let { it.kind to it.title })
    }

    @Test fun `idle looks like listening`() {
        assertEquals(status(VoiceUiState.Listening), status(VoiceUiState.Idle))
        assertEquals("L-listen-hint", status(VoiceUiState.Listening).detail)
    }

    @Test fun `no-speech shows its own hint and not the command hint`() {
        val s = status(VoiceUiState.NotUnderstood(""))
        assertEquals("L-nospeech-hint", s.detail)
        assertNull(s.heard)
        assertEquals(s, status(VoiceUiState.NotUnderstood("   \n"), h = null))
    }

    @Test fun `not understood quotes the phrase and carries the hint only when one is given`() {
        assertEquals(hint, status(VoiceUiState.NotUnderstood("abc")).detail)
        assertEquals("“abc”", status(VoiceUiState.NotUnderstood("  abc ")).heard)
        assertNull(status(VoiceUiState.NotUnderstood("abc"), h = null).detail)
    }

    @Test fun `working and done quote the phrase, blank phrase quotes nothing`() {
        assertEquals("“otwórz bagażnik”", status(VoiceUiState.Working("otwórz bagażnik")).heard)
        assertEquals("“otwórz bagażnik”", status(VoiceUiState.Done("otwórz bagażnik")).heard)
        assertNull(status(VoiceUiState.Working("")).heard)
        assertNull(status(VoiceUiState.Done("  ")).heard)
        assertNull(status(VoiceUiState.Working("abc")).detail)
    }

    @Test fun `a reason and an answer are shown in full, however long or empty`() {
        val long = "x".repeat(5_000)
        assertEquals(long, status(VoiceUiState.Blocked(long)).detail)
        assertEquals(long, status(VoiceUiState.AgentAnswer(long)).detail)
        assertEquals("", status(VoiceUiState.Blocked("")).detail)
    }

    @Test fun `a very long transcript is kept whole in the status`() {
        val long = "a".repeat(10_000)
        assertEquals("“$long”", status(VoiceUiState.NotUnderstood(long)).heard)
    }

    @Test fun `states that stay on the card never revert on their own`() {
        for (s in listOf(VoiceUiState.Listening, VoiceUiState.Idle, VoiceUiState.Thinking, VoiceUiState.Working("abc"))) {
            assertNull(s.toString(), revertDelayMs(status(s)))
        }
    }

    @Test fun `finished states revert after a delay inside 2_5 to 12 seconds`() {
        val finished = listOf(
            VoiceUiState.Done(""), VoiceUiState.Done("abc"), VoiceUiState.NotUnderstood(""), VoiceUiState.NotUnderstood("abc"),
            VoiceUiState.Blocked(""), VoiceUiState.Blocked("y".repeat(100_000)), VoiceUiState.AgentAnswer("z".repeat(100_000)),
        )
        for (s in finished) {
            val d = revertDelayMs(status(s))
            assertTrue("$s -> $d", d != null && d in 2_500L..12_000L)
        }
    }

    @Test fun `the delay grows with the text and stops at the cap`() {
        fun delay(text: String) = revertDelayMs(status(VoiceUiState.AgentAnswer(text)))!!
        assertEquals(2_500L, delay(""))
        assertTrue(delay("a".repeat(10)) < delay("a".repeat(50)))
        assertTrue(delay("a".repeat(50)) < delay("a".repeat(100)))
        assertEquals(12_000L, delay("a".repeat(100_000)))
        assertEquals(delay("a".repeat(100_000)), delay("a".repeat(200_000)))
    }

    @Test fun `the delay counts the quoted phrase and the second line together`() {
        val onlyHeard = revertDelayMs(status(VoiceUiState.Done("a".repeat(40))))!!
        val both = revertDelayMs(status(VoiceUiState.NotUnderstood("a".repeat(40)), h = "h".repeat(40)))!!
        assertTrue(both > onlyHeard)
    }
}
