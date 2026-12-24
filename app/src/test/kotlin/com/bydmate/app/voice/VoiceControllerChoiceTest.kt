package com.bydmate.app.voice

import com.bydmate.app.voice.guess.FakeGuesser
import com.bydmate.app.voice.guess.Guess
import com.bydmate.app.voice.guess.NoGuesses
import com.bydmate.app.voice.session.SessionTexts
import io.mockk.coVerify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/**
 * PL/UK Choice through [VoiceController]: an exact ambiguous phrase asks "which", a near miss asks
 * about the one thing it may be or "which". Only the answer executes, and exactly one command.
 */
class VoiceControllerChoiceTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun started(lang: VoiceLanguage): LocalVoiceRig = LocalVoiceRig(lang).also {
        rigs += it
        it.start()
    }

    private val LocalVoiceRig.said: List<String> get() = spoken.map { it.first }

    private val LocalVoiceRig.which: List<String> get() = said.filter { it.startsWith("Które:") || it.startsWith("Котре:") }

    private val LocalVoiceRig.didYouMean: List<String> get() = said.filter { it.endsWith("?") } - which.toSet()

    private fun LocalVoiceRig.assertLocalOnly() = coVerify(exactly = 0) { agent.ask(any(), any(), any()) }

    // --- exact phrase ---

    @Test fun `an exact light phrase asks which light and runs nothing until it is answered`() {
        val r = started(VoiceLanguage.PL)
        r.say("włącz światła")

        assertEquals(listOf("Które: w kabinie, ambientowe czy dzienne?"), r.which)
        assertTrue(r.dispatched.toString(), r.dispatched.isEmpty())
        r.say("ambientowe")
        assertEquals(listOf("氛围灯打开"), r.dispatched)
        r.assertLocalOnly()
    }

    @Test fun `every option of an exact light choice can be answered and runs exactly its own command`() {
        val expected = mapOf("w kabinie" to "打开车内灯", "ambientowe" to "氛围灯打开", "dzienne" to "打开日行灯", "drl" to "打开日行灯")
        for ((answer, command) in expected) {
            val r = started(VoiceLanguage.PL)
            r.say("włącz światła")
            r.say(answer)
            assertEquals(answer, listOf(command), r.dispatched)
        }
    }

    @Test fun `no to the which question runs nothing and the answer is not remembered`() {
        val r = started(VoiceLanguage.PL)
        r.say("włącz światła")
        r.say("nie")

        assertTrue(r.dispatched.isEmpty())
        assertEquals(SessionTexts.declined(VoiceLanguage.PL), r.said.last())
        r.say("ambientowe")
        assertTrue("the dropped question must not be answered later: ${r.dispatched}", r.dispatched.isEmpty())
    }

    @Test fun `an answer naming two options runs nothing`() {
        for (answer in listOf("ambientowe i dzienne", "w kabinie i dzienne", "w kabinie czy ambientowe")) {
            val r = started(VoiceLanguage.PL)
            r.say("włącz światła")
            r.say(answer)

            assertTrue("$answer ran ${r.dispatched}", r.dispatched.isEmpty())
        }
    }

    @Test fun `an exact window choice asks front or rear and the answer runs one window`() {
        val r = started(VoiceLanguage.PL)
        r.say("otwórz lewe okno")

        assertEquals(listOf("Które: przednią czy tylną?"), r.which)
        assertTrue(r.dispatched.isEmpty())
        r.say("tylną")
        assertEquals(listOf("后左打开100"), r.dispatched)
    }

    @Test fun `a Ukrainian exact choice asks in Ukrainian`() {
        val r = started(VoiceLanguage.UK)
        r.say("увімкни світла")

        assertEquals(1, r.which.size)
        assertTrue(r.which.single(), r.which.single().startsWith("Котре:") && " чи " in r.which.single())
        assertTrue(r.dispatched.isEmpty())
    }

    // --- near miss: nothing runs before an answer ---

    @Test fun `a broken light verb asks which light and the answer runs only that one`() {
        val r = started(VoiceLanguage.PL)
        r.say("łącz światła")

        assertEquals(listOf("Które: w kabinie, ambientowe czy dzienne?"), r.said)
        assertTrue(r.dispatched.isEmpty())
        r.say("w kabinie")
        assertEquals(listOf("打开车内灯"), r.dispatched)
        r.assertLocalOnly()
    }

    @Test fun `switching lights off after a near miss turns off only the light that was named`() {
        for ((answer, command) in listOf("ambientowe" to "氛围灯关闭", "dzienne" to "关闭日行灯")) {
            val r = started(VoiceLanguage.PL)
            r.say("wylącz światła")
            assertEquals(1, r.which.size)
            r.say("tak")
            assertTrue("yes names no light: ${r.dispatched}", r.dispatched.isEmpty())
            r.say(answer)
            assertEquals(listOf(command), r.dispatched)
        }
    }

    @Test fun `no to the question about a near miss runs nothing and asks nothing more`() {
        val r = started(VoiceLanguage.PL)
        r.say("łącz klimatyzację")
        assertEquals(VoiceQuestion.Kind.CONFIRM, r.controller.question.value?.kind)
        r.say("nie")

        assertTrue(r.dispatched.isEmpty())
        assertTrue(r.which.isEmpty())
        assertEquals(SessionTexts.declined(VoiceLanguage.PL), r.said.last())
        r.say("tak")
        assertTrue(r.dispatched.toString(), r.dispatched.isEmpty())
    }

    @Test fun `a broken window verb asks which and one answer runs one window`() {
        val r = started(VoiceLanguage.PL)
        r.say("twórz lewą szybę")

        assertEquals(listOf("Które: przednią czy tylną?"), r.which)
        assertTrue(r.dispatched.isEmpty())
        r.say("przednią")
        assertEquals(listOf("主驾打开100"), r.dispatched)
    }

    @Test fun `a second yes after the answer does nothing`() {
        val r = started(VoiceLanguage.PL)
        r.say("twórz lewą szybę")
        r.say("tylną")
        r.say("tak")

        assertEquals(listOf("后左打开100"), r.dispatched)
    }

    // --- an approximate choice right after a question: the open question is asked again ---

    @Test fun `a near choice right after an unanswered question has that question asked again`() {
        val r = started(VoiceLanguage.PL)
        r.say("łącz klimatyzację")
        r.say("zamknij lewe oknoo")

        assertTrue(r.dispatched.isEmpty())
        assertEquals("Powiedz: tak albo nie", r.said.last())
        assertTrue("the question is still open", r.controller.question.value != null)
    }

    @Test fun `the same near choice with no question before it asks which`() {
        val r = started(VoiceLanguage.PL)
        r.say("zamknij lewe oknoo")

        assertEquals(listOf("Które: przednią czy tylną?"), r.which)
        assertTrue(r.dispatched.isEmpty())
        r.say("tylną")
        assertEquals(listOf("后左打开0"), r.dispatched)
    }

    @Test fun `an exact choice right after an unanswered question still asks`() {
        val r = started(VoiceLanguage.PL)
        r.say("łącz światła")
        r.say("otwórz lewe okno")

        assertEquals(listOf("Które: w kabinie, ambientowe czy dzienne?", "Które: przednią czy tylną?"), r.which)
        assertTrue(r.dispatched.isEmpty())
    }

    @Test fun `a near choice right after a which question is not asked either`() {
        val r = started(VoiceLanguage.PL)
        r.say("otwórz lewe okno")
        r.say("zamknij prawe oknoo")

        assertEquals(1, r.which.size)
        assertEquals("Powiedz: przednią, tylną", r.said.last())
        assertTrue(r.dispatched.isEmpty())
    }

    // --- a choice with a typo after an exact verb: unsafe option means no silent run ---

    @Test fun `a typo in the light noun never runs a light`() {
        val r = started(VoiceLanguage.PL)
        r.say("włącz swiatła")

        assertTrue(r.dispatched.toString(), r.dispatched.isEmpty())
    }

    // --- the echo filter and the answer, which is made of words of the question ---

    @Test fun `a one word answer right after the question ended is an answer, not echo`() {
        for ((answer, command) in listOf("dzienne" to "打开日行灯", "ambientowe" to "氛围灯打开")) {
            val r = started(VoiceLanguage.PL)
            r.say("włącz światła")
            r.endPlayback()
            r.say(answer)
            assertEquals(answer, listOf(command), r.dispatched)
        }
        val window = started(VoiceLanguage.PL)
        window.say("otwórz lewe okno")
        window.endPlayback()
        window.say("tylną")
        assertEquals(listOf("后左打开100"), window.dispatched)
    }

    @Test fun `the echo of the whole question runs nothing and asks the agent nothing`() {
        for (echo in listOf("które w kabinie ambientowe czy dzienne", "Które: w kabinie, ambientowe czy dzienne?")) {
            val r = started(VoiceLanguage.PL)
            r.say("włącz światła")
            r.echoOf(echo)
            assertTrue("$echo ran ${r.dispatched}", r.dispatched.isEmpty())
            r.assertLocalOnly()
        }
    }

    @Test fun `an answer recorded before the question was asked runs nothing`() {
        val r = started(VoiceLanguage.PL)
        r.say("włącz światła")
        r.now.addAndGet(1_000L)
        r.say("ambientowe", capturedAtMs = LocalVoiceRig.START_MS - 1, earlier = true)

        assertTrue(r.dispatched.toString(), r.dispatched.isEmpty())
        r.say("ambientowe")
        assertEquals("the question was still open for a later answer", listOf("氛围灯打开"), r.dispatched)
    }

    @Test fun `a command recorded before the question runs, but a doubted one leaves the question waiting`() {
        val heat = "przydałoby się podgrzać kierownicę"
        val seat = FakeGuesser(listOf(Guess("podgrzej fotel", 0.99f)))
        for ((guesser, ran) in listOf(NoGuesses to listOf("方向盘加热"), seat to emptyList<String>())) {
            val r = started(VoiceLanguage.PL)
            r.controller.phraseGuesser = guesser
            r.say("włącz światła")
            val asked = requireNotNull(r.controller.question.value)
            r.now.addAndGet(1_000L)
            r.say(heat, capturedAtMs = LocalVoiceRig.START_MS - 1, earlier = true)

            assertEquals(ran, r.dispatched)
            assertEquals(asked.id.takeIf { ran.isEmpty() }, r.controller.question.value?.id)
            if (ran.isEmpty()) {
                r.say("ambientowe")
                assertEquals("the first question is still answered", listOf("氛围灯打开"), r.dispatched)
            }
        }
    }

    @Test fun `with a did you mean question the echo filter works as before`() {
        val r = started(VoiceLanguage.PL)
        r.say("zamnij okno kierowcy")
        assertEquals(listOf("Zamknąć okno kierowcy?"), r.didYouMean)
        r.echoOf("Zamknąć okno kierowcy?")

        assertTrue(r.dispatched.isEmpty())
        assertEquals(1, r.didYouMean.size)
        r.say("tak")
        assertEquals(listOf("主驾打开0"), r.dispatched)
    }

    // --- a compound with a choice part runs nothing, not even the other half ---

    private val compounds = listOf(
        VoiceLanguage.PL to "włącz klimatyzację i włącz światła",
        VoiceLanguage.PL to "otwórz lewą szybę i włącz klimatyzację",
        VoiceLanguage.UK to "відкрий ліве вікно і увімкни кондиціонер",
    )

    @Test fun `a compound sentence with a choice part is no command for the parser`() {
        for ((language, text) in compounds) {
            assertTrue(text, NluParser.parse(text, language) !is ParseResult.Command)
        }
    }

    @Test fun `a compound sentence with a choice part runs neither half`() {
        for ((language, text) in compounds) {
            val r = started(language)
            r.say(text)
            assertTrue("$text ran ${r.dispatched}", r.dispatched.isEmpty())
        }
    }
}
