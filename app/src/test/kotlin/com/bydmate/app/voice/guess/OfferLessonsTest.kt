package com.bydmate.app.voice.guess

import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.awaitTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the assistant learns from a choice: once chosen, the phrase works; taken back, it is forgotten. */
class OfferLessonsTest {

    private class Talk(val w: Wording, val r: LocalVoiceRig, private val store: VoiceAliasStore) {
        val phrases: List<VoiceAliasStore.Alias> get() = runBlocking { store.list() }
        val lastSaid: String get() = r.spoken.last().first

        fun choose(heard: String = w.unknown) {
            r.say(heard)
            assertNotNull("$heard ${r.spoken}", r.controller.question.value)
            r.say(w.yes)
        }
    }

    private val rigs = mutableListOf<LocalVoiceRig>()
    private val closed = diParsData(speed = 0, acTemp = 22, windowFL = 0, windowFR = 0, windowRL = 0, windowRR = 0)
    private val open = "主驾打开100"
    private val shut = "主驾打开0"

    /** The only guess for anything unknown is the driver's window, unless [guess] says otherwise. */
    private fun talk(w: Wording, json: String = "[]", guess: String = w.window): Talk {
        val r = LocalVoiceRig(w.language, snapshot = closed).also { rigs += it }
        val store = r.withPhrases(json)
        r.controller.phraseGuesser = FakeGuesser(listOf(Guess(guess, 0.5f)))
        r.start()
        return Talk(w, r, store)
    }

    @After fun stop() = rigs.forEach { runCatching { it.stop() } }

    @Test fun `a chosen phrase is remembered, said so, and works at once in the next conversation`() {
        for (w in Wording.entries) {
            val t = talk(w)
            t.choose()
            assertEquals(listOf(open), t.r.dispatched)
            assertTrue(t.lastSaid, t.lastSaid.endsWith(w.remember))
            assertEquals(listOf(VoiceAliasStore.Alias(w.unknown, w.window, w.language)), t.phrases)

            t.r.stop()
            t.r.start()
            t.r.say(w.unknown)
            assertNull(t.r.controller.question.value)
            assertEquals(listOf(open, open), t.r.dispatched)
            assertFalse("only a new phrase is announced", w.remember in t.lastSaid)
        }
    }

    @Test fun `a remembered phrase still meets every gate`() {
        val t = talk(Wording.POLISH)
        t.choose()
        t.r.answerTo = { _, _ -> DispatchResult(false, "auto jedzie") }
        t.r.say(t.w.unknown)
        assertTrue("${t.r.controller.state.value}", t.r.controller.state.value is VoiceUiState.Blocked)
        assertEquals("sent through the dispatcher", 2, t.r.dispatched.size)
    }

    @Test fun `a phrase that cannot be saved is carried out without a word about it`() {
        val w = Wording.POLISH
        val long = (1..VoiceAliasStore.MAX_HEARD_WORDS + 1).joinToString(" ") { "zufus" }
        val cases = listOf(
            talk(w) to long,
            talk(w) to "nie zufus brzdęk",
            talk(w, fullStore()) to w.unknown,
            talk(w, guess = "otwórz okna") to w.unknown,
        )
        for ((t, heard) in cases) {
            val before = t.phrases
            t.choose(heard)
            assertEquals(heard, 1, t.r.dispatched.size)
            assertFalse(t.lastSaid, w.remember in t.lastSaid)
            assertEquals(before, t.phrases)
        }
    }

    @Test fun `an undo right after takes back the window and the phrase, by voice and by touch`() {
        for (w in Wording.entries) for (touch in listOf(false, true)) {
            val t = talk(w)
            t.choose()
            assertTrue((t.r.controller.state.value as VoiceUiState.Done).canUndo)
            if (touch) t.r.turn { t.r.controller.undoByTouch() } else t.r.say(w.undo)
            assertEquals("touch=$touch", listOf(open, shut), t.r.dispatched)
            assertTrue(t.phrases.isEmpty())
            t.r.controller.phraseGuesser = FakeGuesser()
            t.r.say(w.unknown)
            assertEquals("the phrase means nothing again", 2, t.r.dispatched.size)
        }
    }

    @Test fun `the card can still take it back when the conversation is over`() {
        val t = talk(Wording.POLISH)
        t.choose()
        t.r.stop()
        t.r.controller.undoByTouch()
        awaitTrue { t.r.dispatched.size == 2 && t.phrases.isEmpty() }
        assertEquals(shut, t.r.dispatched.last())
    }

    @Test fun `the phrase can be taken back for five minutes`() {
        val minutes = 5 * 60_000L
        for ((after, kept) in listOf(minutes to false, minutes + 1 to true)) {
            val t = talk(Wording.POLISH)
            t.choose()
            t.r.now.addAndGet(after)
            t.r.turn { t.r.controller.undoByTouch() }
            assertEquals("after $after ms", kept, t.phrases.isNotEmpty())
            assertEquals(if (kept) 1 else 2, t.r.dispatched.size)
        }
    }

    @Test fun `after something else was done an undo leaves the phrase alone`() {
        for (w in Wording.entries) {
            val t = talk(w)
            t.choose()
            t.r.say(w.closeWindows)
            t.r.say(w.undo)
            assertEquals(1, t.phrases.size)
        }
    }

    @Test fun `when the choice did nothing an undo only forgets the phrase`() {
        for (w in Wording.entries) {
            val t = talk(w)
            t.r.say(w.wheel)
            t.r.dispatchResult = DispatchResult(false, "nie")
            t.r.controller.phraseGuesser = FakeGuesser(listOf(Guess(w.window, 0.9f)))
            t.choose()
            val sent = t.r.dispatched.size
            assertEquals(1, t.phrases.size)
            t.r.say(w.undo)
            assertTrue(t.phrases.isEmpty())
            assertEquals("the earlier thing stays done", sent, t.r.dispatched.size)
            assertEquals(OfferTexts.forgotten(w.language), t.lastSaid)
        }
    }

    @Test fun `a refused offer teaches nothing`() {
        val t = talk(Wording.POLISH)
        t.r.say(t.w.unknown)
        t.r.say("nie")
        assertTrue(t.r.actions.isEmpty() && t.phrases.isEmpty())
    }
}
