package com.bydmate.app.voice.session

import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** The one question that waits for the driver. */
class QuestionDeskTest {

    private var now = 100_000L
    private val desk = QuestionDesk { now }

    private fun ask() = desk.ask(PendingKind.Number(NumberSlot.TEMP),
        QuestionWording("Na ile stopni?", VoiceQuestion.Kind.NUMBER, listOf("21", "22")), VoiceLanguage.PL, VoiceLanguage.PL)

    @Test fun `a voice and a touch at the same moment answer a question once`() {
        repeat(50) {
            val asked = ask()
            val taken = AtomicInteger(0)
            val go = CountDownLatch(1)
            val both = List(2) { thread { go.await(); if (desk.take(asked)) taken.incrementAndGet() } }
            go.countDown()
            both.forEach { it.join() }
            assertEquals(1, taken.get())
            assertNull(desk.question.value)
        }
    }

    @Test fun `an answer to an older question does not take the new one`() {
        val old = ask()
        val new = ask()
        assertFalse(desk.take(old))
        assertEquals(new.question, desk.question.value)
        assertTrue(new.question.id != old.question.id)
    }

    @Test fun `a question waits 30 s from the moment it was last spoken`() {
        val asked = ask()
        now += 30_000
        assertSame(asked, desk.waiting(VoiceLanguage.PL, spokenAtMs = 0L))
        now += 5_000
        assertSame("spoken until 5 s ago", asked, desk.waiting(VoiceLanguage.PL, spokenAtMs = now - 5_000))
        now += 25_001
        assertNull(desk.waiting(VoiceLanguage.PL, spokenAtMs = now - 30_001))
        assertNull("gone from the card too", desk.question.value)
    }

    @Test fun `asked again it keeps its buttons and gets its time once more`() {
        val asked = ask()
        now += 29_000
        val again = desk.askAgain(asked, repeated = true)
        now += 29_000
        assertSame(again, desk.waiting(VoiceLanguage.PL, 0L))
        assertEquals(asked.question, again.question)
        assertTrue(again.repeated)
        assertFalse("the first asking is over", desk.take(asked))
    }

    @Test fun `a change of the settings language drops it`() {
        ask()
        assertNull(desk.waiting(VoiceLanguage.UK, 0L))
        assertNull(desk.current)
    }
}
