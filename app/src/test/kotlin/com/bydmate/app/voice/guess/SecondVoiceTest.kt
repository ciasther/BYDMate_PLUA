package com.bydmate.app.voice.guess

import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.free.Understanding
import com.bydmate.app.voice.free.Via
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules made something of free words, the guesser is all but certain of something else: the driver decides. */
class SecondVoiceTest {

    private val rigs = mutableListOf<LocalVoiceRig>()
    private val heat = "方向盘加热"

    private val Wording.freely get() = of("przydałoby się podgrzać kierownicę", "зроби мені тепле кермо")

    private fun started(w: Wording, phrase: String, share: Float, json: String = "[]"): Pair<LocalVoiceRig, VoiceAliasStore> {
        val r = LocalVoiceRig(w.language).also { rigs += it }
        val store = r.withPhrases(json)
        r.controller.phraseGuesser = FakeGuesser(listOf(Guess(phrase, share)))
        r.start()
        return r to store
    }

    private fun via(w: Wording, text: String, after: String? = null): Via? {
        val memory = after?.let { TurnMemory(TestUnderstanding.ran(it, w.language), it) }
        return when (val u = TestUnderstanding.of(text, w.language, memory)) {
            is Understanding.Run -> u.via
            is Understanding.Confirm -> u.via
            else -> null
        }
    }

    private fun objection(w: Wording, said: String, understood: String, guess: String, share: Float = 1f): List<Offer>? {
        val result = TestUnderstanding.ran(understood, w.language)
        return SecondVoice(OfferMaker { FakeGuesser(listOf(Guess(guess, share))) }).objection(said, result, w.language)
    }

    @After fun stop() = rigs.forEach { runCatching { it.stop() } }

    @Test fun `a certain objection offers what the rules understood, then the guess`() {
        for (w in Wording.entries) {
            val both = requireNotNull(objection(w, w.freely, w.wheel, w.seat, 0.9f))
            assertEquals(listOf(w.wheel, w.seat).map { TestUnderstanding.ran(it, w.language) }, both.map { it.result })
            assertEquals("only the guess is worth remembering", listOf(false, true), both.map { it.learnable })
        }
    }

    @Test fun `no objection when less certain, about the strength only, with a number, or to something never offered`() {
        for (w in Wording.entries) {
            assertNull("less certain", objection(w, w.freely, w.wheel, w.seat, 0.89f))
            assertNull("the same", objection(w, w.freely, w.wheel, w.wheel))
            val harder = w.of("podgrzej fotel na 2", "підігрій сидіння на 2")
            assertTrue(TestUnderstanding.ran(harder, w.language) != TestUnderstanding.ran(w.seat, w.language))
            assertNull("another strength", objection(w, w.freely, w.seat, harder))
            for (number in listOf("2", w.of("dwa", "два"))) assertNull(number, objection(w, "${w.freely} $number", w.wheel, w.seat))
            val unlock = w.of("odblokuj auto", "відчини двері")
            assertNull("never offered", objection(w, w.freely, w.wheel, unlock))
        }
    }

    @Test fun `clear glass, hazard lights and closing are never held up by a question`() {
        val urgent = mapOf(
            Wording.POLISH to listOf(
                "odmroź przednią szybę", "nawiew na szybę", "nawiew na nogi i na szybę", "włącz ogrzewanie lusterek", "włącz awaryjne",
                "zamknij okna", "zamknij okno kierowcy", "zamknij okno pasażera", "zamknij tylne okna", "zamknij przednie okna",
                "zamknij szyberdach", "zamknij roletę",
            ),
            Wording.UKRAINIAN to listOf("розморозь лобове скло", "увімкни аварійку", "зачини вікна", "зачини вікно водія", "зачини люк", "зачини шторку"),
        )
        for ((w, phrases) in urgent) for (phrase in phrases) {
            assertEquals(phrase, 1, TestUnderstanding.commands(TestUnderstanding.ran(phrase, w.language)).size)
            assertNull(phrase, objection(w, w.freely, phrase, w.wheel, 0.99f))
        }
        for (w in Wording.entries) assertNotNull("opening may be asked about", objection(w, w.freely, w.window, w.wheel, 0.99f))
    }

    @Test fun `the driver is asked which of the two, nothing moves before the choice`() {
        for (w in Wording.entries) {
            assertEquals(Via.FREE, via(w, w.freely))
            val (r, store) = started(w, w.seat, 0.9f)
            r.say(w.freely)
            assertTrue(r.actions.isEmpty())
            val q = requireNotNull(r.controller.question.value)
            assertEquals(VoiceQuestion.Kind.OFFER, q.kind)
            assertEquals(
                w.of("Podgrzać kierownicę|Podgrzać fotel kierowcy, poziom 1|Żadne", "Підігріти кермо|Підігріти сидіння водія, рівень 1|Жодне"),
                q.options.joinToString("|"),
            )
            r.say(w.of("pierwsze", "перше"))
            assertEquals(listOf(heat), r.dispatched)
            assertTrue("the rules know it already", w.remember !in r.spoken.last().first)
            assertTrue(runBlocking { store.list() }.isEmpty())
        }
    }

    @Test fun `the guess chosen is remembered and done at once the next time`() {
        for (w in Wording.entries) {
            val seat = TestUnderstanding.commands(TestUnderstanding.ran(w.seat, w.language))
            val (r, store) = started(w, w.seat, 0.9f)
            r.say(w.freely)
            r.say(w.of("drugie", "друге"))
            assertEquals(seat, r.dispatched)
            assertTrue(r.spoken.last().first, r.spoken.last().first.endsWith(w.remember))
            assertEquals(listOf(VoiceAliasStore.Alias(w.freely, w.seat, w.language)), runBlocking { store.list() })
            r.say(w.freely)
            assertNull(r.controller.question.value)
            assertEquals(seat + seat, r.dispatched)
        }
    }

    @Test fun `free words are done at once when nothing certain speaks against them`() {
        for (w in Wording.entries) for ((guess, share) in listOf(w.seat to 0.89f, w.wheel to 1f)) {
            val (r, _) = started(w, guess, share)
            r.say(w.freely)
            assertNull("$guess $share", r.controller.question.value)
            assertEquals("$guess $share", listOf(heat), r.dispatched)
        }
    }

    @Test fun `the assistant's own words, context, a taught phrase and a touch meet no objection`() {
        for (w in Wording.entries) {
            assertEquals(Via.EXACT, via(w, w.wheel))
            val (exact, _) = started(w, w.seat, 1f)
            exact.say(w.wheel)
            assertEquals(listOf(heat), exact.dispatched)

            val warmer = w.of("cieplej", "тепліше")
            val more = w.of("jeszcze", "ще")
            assertEquals(Via.CONTEXT, via(w, more, after = warmer))
            val (context, _) = started(w, w.seat, 1f)
            context.say(warmer)
            context.say(more)
            assertNull(context.controller.question.value)
            assertEquals(2, context.dispatched.size)

            val taught = """[{"heard":"${w.freely}","target":"${w.wheel}","lang":"${w.of("pl", "uk")}"}]"""
            val (alias, _) = started(w, w.seat, 1f, taught)
            alias.say(w.freely)
            assertEquals(listOf(heat), alias.dispatched)

            val (touch, _) = started(w, w.seat, 1f)
            touch.turn { touch.controller.runPhrase(w.freely) }
            assertEquals(listOf(heat), touch.dispatched)
        }
    }

    @Test fun `a slip of the ear is asked about the usual way`() {
        val near = mapOf(Wording.POLISH to "zamnij okno kierowcy", Wording.UKRAINIAN to "Встановить температуру на 22 градуси")
        for ((w, said) in near) {
            val (r, _) = started(w, w.seat, 1f)
            r.say(said)
            assertEquals("$said ${r.spoken}", VoiceQuestion.Kind.CONFIRM, r.controller.question.value?.kind)
            assertTrue(r.actions.isEmpty())
        }
    }

    @Test fun `an answer to an open question meets no objection`() {
        for (w in Wording.entries) {
            val r = LocalVoiceRig(w.language).also { rigs += it }
            val guesser = FakeGuesser(w.three)
            r.controller.phraseGuesser = guesser
            r.start()
            r.say(w.unknown)
            assertNotNull(r.controller.question.value)
            guesser.guesses = listOf(Guess(w.seat, 1f))
            r.say(w.freely)
            assertNull(r.controller.question.value)
            assertEquals(listOf(heat), r.dispatched)
        }
    }
}
