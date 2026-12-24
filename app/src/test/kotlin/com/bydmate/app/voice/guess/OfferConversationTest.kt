package com.bydmate.app.voice.guess

import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceUiState
import io.mockk.coVerify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A phrase the rules do not know: when something is offered, how it looks and how the driver answers. */
class OfferConversationTest {

    private val rigs = mutableListOf<LocalVoiceRig>()
    private val heat = "方向盘加热"
    private val climate = "自动空调"
    private val seat = "主驾座椅加热1档"

    private fun started(language: VoiceLanguage, guesser: PhraseGuesser?) =
        LocalVoiceRig(language, snapshot = diParsData(speed = 0, acTemp = 22, soc = 55)).also { r ->
            rigs += r
            guesser?.let { r.controller.phraseGuesser = it }
            r.start()
        }

    /** A conversation in which the unknown phrase has just been answered with three offers. */
    private fun offered(w: Wording) = started(w.language, FakeGuesser(w.three)).also { r ->
        r.say(w.unknown)
        assertEquals("${r.spoken}", 4, r.question?.options?.size)
        assertTrue("nothing moves before the choice", r.actions.isEmpty())
    }

    @After fun neverTheCloud() {
        for (r in rigs) {
            runCatching { r.stop() }
            if (r.language.localOnly) coVerify(exactly = 0) { r.agent.ask(any(), any(), any()) }
        }
    }

    private val LocalVoiceRig.lastSaid get() = spoken.last().first
    private val LocalVoiceRig.question get() = controller.question.value

    // --- when ---

    @Test fun `without a guess everything is as if there were no guesser`() {
        fun told(w: Wording, guesser: PhraseGuesser?): List<Any> = started(w.language, guesser).let { r ->
            r.say(w.unknown)
            r.say(w.otherUnknown)
            assertNull(r.question)
            listOf(r.spoken.toList(), r.statuses.toList(), r.journal.entries.value.map { it.outcome to it.refusal }, r.actions.toList())
        }
        for (w in Wording.entries) {
            val plain = told(w, null)
            assertEquals(plain, told(w, FakeGuesser()))
            assertEquals(plain, told(w, FakeGuesser(failure = IllegalStateException("weights"))))
        }
    }

    @Test fun `fillers and another language never meet the guesser`() {
        for ((language, text) in listOf(VoiceLanguage.PL to "no dobra", VoiceLanguage.UK to "ну добре", VoiceLanguage.RU to "абракадабра зуфус")) {
            val guesser = FakeGuesser(listOf(Guess(Wording.POLISH.wheel, 1f)))
            val r = started(language, guesser)
            r.say(text)
            assertTrue("$language", guesser.asked.isEmpty())
            assertNull(r.question)
            if (language == VoiceLanguage.RU) r.assertAskedAgent(text)
        }
    }

    @Test fun `a sure guess or the only one is asked about with yes and no`() {
        for (w in Wording.entries) for (guesses in listOf(listOf(Guess(w.wheel, 0.8f), Guess(w.seat, 0.1f)), listOf(Guess(w.wheel, 0.1f)))) {
            val r = started(w.language, FakeGuesser(guesses))
            r.say(w.unknown)
            assertEquals(VoiceQuestion.Kind.CONFIRM, r.question?.kind)
            assertEquals(w.of("Podgrzać kierownicę?", "Підігріти кермо?"), r.question?.text)
            assertTrue(r.actions.isEmpty())
            r.say(w.yes)
            assertEquals(listOf(heat), r.dispatched)
        }
    }

    @Test fun `just below sure all of them are offered`() {
        val w = Wording.POLISH
        val r = started(w.language, FakeGuesser(listOf(Guess(w.wheel, 0.79f), Guess(w.seat, 0.1f))))
        r.say(w.unknown)
        assertEquals(VoiceQuestion.Kind.OFFER, r.question?.kind)
        assertEquals(3, r.question?.options?.size)
    }

    @Test fun `a likely question about the car is answered at once, a less likely one is offered`() {
        for (w in Wording.entries) {
            val likely = started(w.language, FakeGuesser(listOf(Guess(w.battery, 0.6f), Guess(w.wheel, 0.3f))))
            likely.say(w.unknown)
            assertNull(likely.question)
            assertTrue(likely.lastSaid, "55" in likely.lastSaid)

            val less = started(w.language, FakeGuesser(listOf(Guess(w.battery, 0.59f), Guess(w.wheel, 0.3f))))
            less.say(w.unknown)
            assertEquals(3, less.question?.options?.size)
            assertTrue(less.spoken.none { "55" in it.first })
        }
    }

    @Test fun `talk after a command gets an offer only when the guess is sure`() {
        for (w in Wording.entries) for ((share, asks) in listOf(0.79f to false, 0.8f to true)) {
            val r = started(w.language, FakeGuesser(listOf(Guess(w.wheel, share))))
            r.say(w.closeWindows)
            val said = r.spoken.size
            r.say(w.unknown)
            assertEquals("$share", asks, r.question != null)
            assertEquals("silent unless it asks", if (asks) said + 1 else said, r.spoken.size)
            assertEquals(listOf("车窗关闭"), r.dispatched)
        }
        val w = Wording.POLISH
        val battery = started(w.language, FakeGuesser(listOf(Guess(w.battery, 0.79f))))
        battery.say(w.closeWindows)
        battery.say(w.unknown)
        assertTrue("an answer nobody asked for", battery.spoken.none { "55" in it.first })
    }

    // --- how it looks ---

    @Test fun `the card asks shortly and lists the offers, the voice reads them all`() {
        val expected = mapOf(
            Wording.POLISH to Triple(
                "Co zrobić?", listOf("Podgrzać kierownicę", "Włączyć klimatyzację", "Podgrzać fotel kierowcy, poziom 1", "Żadne"),
                "Co zrobić: podgrzać kierownicę, włączyć klimatyzację czy podgrzać fotel kierowcy, poziom 1?",
            ),
            Wording.UKRAINIAN to Triple(
                "Що зробити?", listOf("Підігріти кермо", "Увімкнути клімат-контроль", "Підігріти сидіння водія, рівень 1", "Жодне"),
                "Що зробити: підігріти кермо, увімкнути клімат-контроль чи підігріти сидіння водія, рівень 1?",
            ),
        )
        for ((w, look) in expected) {
            val r = offered(w)
            val q = requireNotNull(r.question)
            assertEquals(look, Triple(q.text, q.options, r.lastSaid))
            assertEquals(q, (r.controller.state.value as VoiceUiState.Asking).question)
            assertEquals(VoiceJournalEntry.Outcome.NOT_UNDERSTOOD, r.journal.entries.value.single().outcome)
        }
    }

    // --- answers ---

    @Test fun `a name, a part of it, a place or the full command chooses`() {
        val answers = mapOf(
            Wording.POLISH to listOf(
                "podgrzać kierownicę" to heat, "kierownicę" to heat, "drugie" to climate,
                "ostatnie" to seat, "podgrzej fotel" to seat, "fotel" to seat,
            ),
            Wording.UKRAINIAN to listOf(
                "підігріти кермо" to heat, "кермо" to heat, "друге" to climate,
                "останнє" to seat, "підігрій сидіння" to seat, "сидіння" to seat,
            ),
        )
        for ((w, cases) in answers) for ((answer, command) in cases) {
            val r = offered(w)
            r.say(answer)
            assertEquals("$answer ${r.spoken}", listOf(command), r.dispatched)
            assertNull(r.question)
        }
    }

    @Test fun `a button chooses its offer, the last one refuses them all`() {
        for (w in Wording.entries) {
            val r = offered(w)
            r.turn { r.controller.answerByTouch(requireNotNull(r.question).id, 1) }
            assertEquals(listOf(climate), r.dispatched)

            val none = offered(w)
            none.turn { none.controller.answerByTouch(requireNotNull(none.question).id, 3) }
            assertEquals(w.declined, none.lastSaid)
            assertTrue(none.actions.isEmpty())
        }
    }

    @Test fun `yes to several chooses none, the question stays and tells how to answer`() {
        for (w in Wording.entries) {
            val r = offered(w)
            r.say(w.yes)
            assertTrue(r.actions.isEmpty())
            assertNotNull(r.question)
            assertEquals(w.of("Powiedz: pierwsze, drugie, trzecie albo żadne", "Скажіть: перше, друге, третє або жодне"), r.lastSaid)
            r.say(w.of("pierwsze", "перше"))
            assertEquals(listOf(heat), r.dispatched)
        }
    }

    @Test fun `another command runs instead and the question is gone`() {
        for (w in Wording.entries) {
            val r = offered(w)
            r.say(w.closeWindows)
            assertEquals(listOf("车窗关闭"), r.dispatched)
            assertNull(r.question)
        }
    }

    @Test fun `the assistant hearing its own list chooses nothing`() {
        for (w in Wording.entries) {
            val r = offered(w)
            r.echoOf(r.lastSaid)
            assertTrue("$w ran ${r.dispatched}", r.actions.isEmpty())
        }
    }

    // --- refusing ---

    @Test fun `after a refusal it listens on, and the next miss brings no second list`() {
        for (w in Wording.entries) for (no in listOf(w.of("żadne", "жодне"), w.of("nic z tego", "нічого з цього"), w.of("nie", "ні"))) {
            val r = offered(w)
            r.say(no)
            assertEquals("$no ${r.spoken}", w.declined, r.lastSaid)
            assertNull(r.question)
            assertTrue(r.controller.sessionActive())

            r.say(w.otherUnknown)
            assertTrue(r.lastSaid, r.lastSaid.startsWith(w.still))
            assertNull(r.question)
            r.say(w.wheel)
            assertEquals("still in the conversation", listOf(heat), r.dispatched)
        }
    }

    @Test fun `two answers nobody understands end the question without a second list`() {
        for (w in Wording.entries) {
            val r = offered(w)
            r.say(w.otherUnknown)
            assertNotNull("asked again once", r.question)
            r.say(w.otherUnknown)
            assertNull(r.question)
            assertTrue(r.lastSaid, r.lastSaid.startsWith(w.still))
            assertTrue(r.actions.isEmpty())
        }
    }
}
