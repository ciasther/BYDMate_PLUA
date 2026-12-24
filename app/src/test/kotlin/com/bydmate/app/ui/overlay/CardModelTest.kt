package com.bydmate.app.ui.overlay

import com.bydmate.app.ui.assist.TalkTone
import com.bydmate.app.voice.CloseReason
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The card as the driver reads it: whose turn it is, what the microphone does, what can be touched. */
class CardModelTest {

    /** Every text is its own name, the ones with a phrase in them keep the placeholder. */
    private val texts = CardTexts(CardText.entries.associateWith { if (it == CardText.YOU || it == CardText.EXAMPLE) "${it.name}:%1\$s" else it.name })

    private val confirm = VoiceQuestion(7, "Zamknąć okno?", VoiceQuestion.Kind.CONFIRM, listOf("Tak", "Nie"))
    private val states = listOf(
        VoiceUiState.Idle, VoiceUiState.Preparing, VoiceUiState.Listening, VoiceUiState.Thinking, VoiceUiState.Working("abc"),
        VoiceUiState.Asking(confirm), VoiceUiState.Done("abc", "Zamykam okno", canUndo = true), VoiceUiState.NoData("abc", "nie wiem"),
        VoiceUiState.Blocked("auto jedzie", "abc"), VoiceUiState.NotUnderstood("abc"), VoiceUiState.AgentAnswer("tekst"),
    ) + CloseReason.entries.map { VoiceUiState.Closing(it) }

    private fun card(state: VoiceUiState, phase: MicPhase = MicPhase.OPEN, hint: String? = null, elapsed: Boolean = false) =
        cardModel(CardInput(state, MicStatus(phase), hint, heard = "abc", answer = "odpowiedź", elapsed = elapsed), texts)

    // --- whose turn it is ---

    @Test fun `the card invites to speak exactly when the microphone is open`() {
        val driversTurn = setOf(CardText.LISTENING.name, CardText.HEARING.name)
        val open = setOf(MicPhase.OPEN, MicPhase.HEARING)
        for (state in states) for (phase in MicPhase.entries) {
            val model = card(state, phase)
            val mic = requireNotNull(model.mic)
            val case = "$state $phase -> ${model.title}, ${mic.label}"
            assertTrue(case, model.title.isNotEmpty() && mic.label.isNotEmpty())
            assertEquals(case, phase in open && state !is VoiceUiState.Closing, mic.kind == MicBarKind.OPEN)
            if (model.title in driversTurn) assertTrue(case, mic.kind == MicBarKind.OPEN)
            if (state == VoiceUiState.Listening && phase in open) assertTrue(case, model.title in driversTurn)
        }
    }

    @Test fun `while listening the title follows the microphone`() {
        val titles = MicPhase.entries.associateWith { card(VoiceUiState.Listening, it).title }
        assertEquals(
            mapOf(
                MicPhase.CLOSED to "PREPARING", MicPhase.OPENING to "PREPARING", MicPhase.OPEN to "LISTENING",
                MicPhase.HEARING to "HEARING", MicPhase.BUSY to "THINKING", MicPhase.SPEAKING to "SPEAKING",
            ),
            titles,
        )
    }

    @Test fun `a question waits for the answer once the assistant has stopped speaking`() {
        val asking = VoiceUiState.Asking(confirm)
        assertEquals("QUESTION" to "MIC_SOON", card(asking, MicPhase.SPEAKING).let { it.title to it.mic?.label })
        assertEquals("WAITING" to "MIC_ANSWER", card(asking, MicPhase.OPEN).let { it.title to it.mic?.label })
        assertEquals("Zamknąć okno?", card(asking, MicPhase.HEARING).body)
    }

    @Test fun `every outcome has a title and an icon of its own`() {
        val outcomes = states.filter { isResult(it) }.map { card(it) }
        assertEquals(5, outcomes.size)
        assertEquals(5, outcomes.map { it.title }.toSet().size)
        assertEquals(5, outcomes.map { it.icon }.toSet().size)
        assertEquals(TalkTone.FAILED, card(VoiceUiState.Blocked("x")).tone)
    }

    @Test fun `a finished conversation says why, with the microphone off and nothing to touch`() {
        val expected = mapOf(
            CloseReason.SILENCE to "CLOSE_SILENCE", CloseReason.NO_ANSWER to "CLOSE_NO_ANSWER", CloseReason.CALL to "CLOSE_CALL",
            CloseReason.PROJECTION to "CLOSE_PROJECTION", CloseReason.ERROR to "CLOSE_ERROR", CloseReason.DONE to null, CloseReason.USER to null,
        )
        for ((reason, why) in expected) {
            val model = card(VoiceUiState.Closing(reason), MicPhase.OPEN)
            assertEquals("CLOSED" to why, model.title to model.body)
            assertEquals(MicBarKind.OFF, model.mic?.kind)
            assertTrue(model.buttonRows.isEmpty())
        }
    }

    // --- what was said and what came of it ---

    @Test fun `the phrase is quoted and the outcome told in full, a blank phrase quotes nothing`() {
        val done = card(VoiceUiState.Done("  zamknij okno ", "Zamykam okno"))
        assertEquals("YOU:zamknij okno" to "Zamykam okno", done.heard to done.body)
        assertNull(card(VoiceUiState.Done(" ")).heard)
        val long = "x".repeat(5_000)
        assertEquals(long, card(VoiceUiState.Blocked(long)).body)
    }

    @Test fun `not understood tells how to say it, in general words without a hint`() {
        assertEquals("powiedz: otwórz okno", card(VoiceUiState.NotUnderstood("abc"), hint = "powiedz: otwórz okno").body)
        assertEquals("SAY_DIFFERENTLY", card(VoiceUiState.NotUnderstood("abc")).body)
    }

    @Test fun `an example comes only after a while of silence`() {
        assertNull(card(VoiceUiState.Listening, hint = "trochę cieplej").body)
        assertEquals("EXAMPLE:trochę cieplej", card(VoiceUiState.Listening, hint = "trochę cieplej", elapsed = true).body)
    }

    @Test fun `an outcome leaves the card when the driver speaks or has read it, a question never does`() {
        val done = VoiceUiState.Done("abc")
        assertEquals("DONE", card(done).title)
        assertEquals("LISTENING", card(done, elapsed = true).title)
        assertEquals("HEARING", card(done, MicPhase.HEARING).title)
        assertEquals("still being told", "DONE", card(done, MicPhase.SPEAKING, elapsed = true).title)
        assertEquals("WAITING", card(VoiceUiState.Asking(confirm), elapsed = true).title)
    }

    @Test fun `the reading time grows with the text between its limits and only outcomes have one`() {
        fun wait(text: String) = requireNotNull(cardWaitMs(VoiceUiState.AgentAnswer(text), null))
        assertEquals(2_500L, wait(""))
        assertEquals(2_500L + 45L * 40, wait("a".repeat(40)))
        assertEquals(12_000L, wait("a".repeat(100_000)))
        assertEquals(2_500L + 45L * 9, cardWaitMs(VoiceUiState.NotUnderstood("abc"), "podaj1"))
        assertEquals(3_000L, cardWaitMs(VoiceUiState.Listening, null))
        for (state in states.filterNot { isResult(it) || it == VoiceUiState.Listening }) assertNull("$state", cardWaitMs(state, null))
    }

    @Test fun `an automation message has no microphone and no buttons but the end`() {
        val model = cardModel(CardInput(VoiceUiState.Listening, announcement = "Zostaw kluczyki"), texts)
        assertEquals("MESSAGE" to "Zostaw kluczyki", model.title to model.body)
        assertNull(model.mic)
        assertTrue(model.buttonRows.isEmpty())
        assertEquals("BUTTON_CLOSE", model.endLabel)
    }

    @Test fun `what only the setup can help with leads there, in general words`() {
        val expected = mapOf(
            VoiceUiState.Closing(CloseReason.NO_MIC) to "CLOSE_NO_MIC",
            VoiceUiState.Blocked("model file missing", needsSetup = true) to "NO_SPEECH",
        )
        for ((state, why) in expected) {
            val model = card(state, MicPhase.CLOSED)
            assertEquals(why to "BUTTON_CLOSE", model.body to model.endLabel)
            assertEquals(listOf(listOf(CardButton("BUTTON_SETUP", CardAction.Setup, ButtonTone.GO))), model.buttonRows)
        }
    }

    @Test fun `the card is closed when the conversation is over and ended while it lasts`() {
        for (state in states) {
            val expected = if (state is VoiceUiState.Closing) "BUTTON_CLOSE" else "BUTTON_END"
            assertEquals("$state", expected, card(state).endLabel)
        }
    }

    @Test fun `the open microphone says what to do next`() {
        assertEquals("MIC_AGAIN", card(VoiceUiState.NotUnderstood("abc")).mic?.label)
        assertEquals("MIC_MORE", card(VoiceUiState.Done("abc")).mic?.label)
        assertEquals("MIC_ON", card(VoiceUiState.Listening).mic?.label)
        // The title already says that the driver is heard; the strip does not repeat it.
        assertEquals("HEARING" to "MIC_ON", card(VoiceUiState.Listening, MicPhase.HEARING).let { it.title to it.mic?.label })
    }

    // --- the buttons ---

    @Test fun `undo and interrupt keep their halves`() {
        val undoable = VoiceUiState.Done("abc", "Zamykam okno", canUndo = true)
        fun actions(state: VoiceUiState, phase: MicPhase) = card(state, phase).buttonRows.map { row -> row.map { it?.action } }
        assertEquals(listOf(listOf(CardAction.Undo, null)), actions(undoable, MicPhase.OPEN))
        assertEquals(listOf(listOf(CardAction.Undo, CardAction.Interrupt)), actions(undoable, MicPhase.SPEAKING))
        assertEquals(listOf(listOf(null, CardAction.Interrupt)), actions(VoiceUiState.Done("abc"), MicPhase.SPEAKING))
        assertTrue(actions(VoiceUiState.Done("abc"), MicPhase.OPEN).isEmpty())
    }

    @Test fun `the answers of a question carry its id and their place`() {
        val rows = card(VoiceUiState.Asking(confirm)).buttonRows
        assertEquals(listOf(listOf(CardAction.Answer(7, 0), CardAction.Answer(7, 1))), rows.map { row -> row.map { it?.action } })
        assertEquals(listOf(ButtonTone.GO, ButtonTone.NEUTRAL), rows.single().map { it?.tone })

        val temps = VoiceQuestion(8, "Na ile?", VoiceQuestion.Kind.NUMBER, (1..7).map(Int::toString))
        val numbers = card(VoiceUiState.Asking(temps)).buttonRows
        assertEquals(listOf((0..6).map { CardAction.Answer(8, it) }), numbers.map { row -> row.map { it?.action } })

        val longer = card(VoiceUiState.Asking(temps.copy(options = (1..7).map { "$it st" }))).buttonRows
        assertEquals("longer labels keep six in a row", listOf(6, 6), longer.map { it.size })
    }

    @Test fun `offers look like a choice, none of them is a neutral button of its own`() {
        val names = listOf("Podgrzać kierownicę", "Włączyć klimatyzację", "Podgrzać fotel", "Żadne")
        val model = card(VoiceUiState.Asking(VoiceQuestion(9, "Co zrobić?", VoiceQuestion.Kind.OFFER, names)))
        val buttons = model.buttonRows.flatten().filterNotNull()
        assertEquals("Co zrobić?" to names, model.body to buttons.map { it.label })
        assertEquals((0..3).map { CardAction.Answer(9, it) }, buttons.map { it.action })
        assertEquals(List(3) { ButtonTone.OPTION } + ButtonTone.NEUTRAL, buttons.map { it.tone })
    }

    // --- touches ---

    @Test fun `a button that has just appeared ignores a touch for 400 ms, the end works at once`() {
        var now = 1_000L
        val gate = CardTapGate { now }
        val yes = CardAction.Answer(1, 0)
        gate.shown(listOf(yes))
        now += 399
        assertFalse(gate.accept(yes))
        assertTrue(gate.accept(CardAction.End))
        gate.shown(listOf(yes)) // redrawn: it has been there all the time
        now += 1
        assertTrue(gate.accept(yes))
        assertFalse("not on the card", gate.accept(CardAction.Undo))
    }

    @Test fun `one question takes one touch within 600 ms, on whichever answer`() {
        var now = 1_000L
        val gate = CardTapGate { now }
        val answers = listOf(CardAction.Answer(1, 0), CardAction.Answer(1, 1))
        gate.shown(answers)
        now += 1_000
        assertTrue(gate.accept(answers[0]))
        now += 599
        assertFalse(gate.accept(answers[1]))
        now += 1
        assertTrue(gate.accept(answers[1]))
    }

    @Test fun `the answers of a new question start their own wait`() {
        var now = 1_000L
        val gate = CardTapGate { now }
        gate.shown(listOf(CardAction.Answer(1, 0)))
        now += 5_000
        gate.shown(listOf(CardAction.Answer(2, 0)))
        assertFalse(gate.accept(CardAction.Answer(2, 0)))
        assertFalse(gate.accept(CardAction.Answer(1, 0)))
    }

    @Test fun `the countdown is shown only on the open microphone`() {
        val open = micBar(VoiceUiState.Listening, MicStatus(MicPhase.OPEN, 0.5f, closesAtMs = 99L, windowMs = 12_000L), texts)
        assertEquals(99L to 12_000L, open.closesAtMs to open.windowMs)
        assertNotNull(open.label)
        assertNull(micBar(VoiceUiState.Listening, MicStatus(MicPhase.HEARING, closesAtMs = 99L), texts).closesAtMs)
    }
}
