package com.bydmate.app.voice

import com.bydmate.app.data.local.entity.TripEntity
import io.mockk.coVerify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** The last-trip question through [VoiceController]: spoken from the gate's trip, never dispatched, never sent to the agent. */
class VoiceControllerTripQuestionTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun started(lang: VoiceLanguage, trip: TripEntity?, failure: Throwable? = null): LocalVoiceRig =
        LocalVoiceRig(lang).also {
            it.lastTrip = trip
            it.lastTripFailure = failure
            rigs += it
            it.start()
        }

    private fun LocalVoiceRig.refusals(): List<String?> = journal.entries.value.map { it.refusal }

    private val trip = TripEntity(startTs = 1L, endTs = 2L, distanceKm = 22.0, kwhConsumed = 7.46, kwhPer100km = 15.34)

    private fun LocalVoiceRig.assertLocalOnly() {
        assertTrue(dispatched.toString(), actions.isEmpty())
        coVerify(exactly = 0) { agent.ask(any(), any(), any()) }
    }

    @Test fun `Polish distance question is spoken from the trip`() {
        val r = started(VoiceLanguage.PL, trip)
        r.say("ile przejechałem w ostatniej podróży")

        assertEquals("Ostatnia podróż: 22 kilometry." to VoiceLanguage.PL, r.spoken.last())
        r.assertLocalOnly()
    }

    @Test fun `Ukrainian summary is spoken from the trip`() {
        val r = started(VoiceLanguage.UK, trip)
        r.say("підсумуй останню поїздку")

        assertEquals(
            "Остання поїздка: 22 кілометри, витрата 15,3 кіловат-години на 100 кілометрів, витрачено 7,5 кіловат-години." to VoiceLanguage.UK,
            r.spoken.last(),
        )
        r.assertLocalOnly()
    }

    @Test fun `the answer does not depend on the live snapshot`() {
        val r = started(VoiceLanguage.PL, trip)
        r.snapshot = null
        r.say("podsumuj ostatnią trasę")

        assertTrue(r.spoken.toString(), r.spoken.last().first.startsWith("Ostatnia podróż: 22 kilometry"))
    }

    @Test fun `no trip says there is no data and invents nothing`() {
        for ((lang, phrase, noData) in listOf(
            Triple(VoiceLanguage.PL, "jakie było zużycie w ostatniej podróży", "Nie mam aktualnych danych z samochodu"),
            Triple(VoiceLanguage.UK, "яка була витрата в останній поїздці", "Немає актуальних даних автомобіля"),
        )) {
            val r = started(lang, null)
            r.say(phrase)

            assertEquals(phrase, noData to lang, r.spoken.last())
            assertEquals(VoiceUiState.NoData(phrase, noData), r.controller.state.value)
            r.assertLocalOnly()
            r.stop()
        }
    }

    @Test fun `a trip without the asked fields says there is no data`() {
        val r = started(VoiceLanguage.PL, TripEntity(startTs = 1L, endTs = 2L, distanceKm = 5.0))
        r.say("ile zużyłem w ostatniej trasie")

        assertEquals("Nie mam aktualnych danych z samochodu", r.spoken.last().first)
        r.assertLocalOnly()
    }

    @Test fun `a failing trip read says there is no data and the session goes on`() {
        val r = started(VoiceLanguage.PL, null, IllegalStateException("db closed"))
        r.say("ile przejechałem w ostatniej podróży")

        assertEquals("Nie mam aktualnych danych z samochodu", r.spoken.last().first)
        assertTrue("no data, not not-understood", r.refusals().contains(VoiceRefusal.VALUE_UNKNOWN))
        assertTrue(r.refusals().none { it == VoiceRefusal.UNRECOGNIZED })
        assertTrue(r.controller.sessionActive())
        r.assertLocalOnly()

        r.lastTripFailure = null
        r.lastTrip = trip
        r.say("ile przejechałem w ostatniej podróży")
        assertEquals("Ostatnia podróż: 22 kilometry.", r.spoken.last().first)
    }
}
