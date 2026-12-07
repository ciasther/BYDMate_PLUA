package com.bydmate.app.voice

import com.bydmate.app.data.local.entity.TripEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Last-trip answers, Polish and Ukrainian: only real fields, a missing one skipped, nothing made up. */
class VehicleQuestionTripTest {

    private val pl = VoiceLanguage.PL
    private val uk = VoiceLanguage.UK

    private fun trip(km: Double? = null, kwh: Double? = null, per100: Double? = null, fuel: Double? = null) =
        TripEntity(startTs = 1L, endTs = 2L, distanceKm = km, kwhConsumed = kwh, kwhPer100km = per100, fuelLiters = fuel)

    private fun say(q: VehicleQuestion, t: TripEntity?, l: VoiceLanguage) = q.answer(null, null, l, t)

    private val distance = VehicleQuestion.LAST_TRIP_DISTANCE
    private val consumption = VehicleQuestion.LAST_TRIP_CONSUMPTION
    private val summary = VehicleQuestion.LAST_TRIP_SUMMARY

    @Test fun `distance answers in Polish and Ukrainian`() {
        assertEquals("Ostatnia podróż: 22 kilometry.", say(distance, trip(km = 22.0), pl))
        assertEquals("Остання поїздка: 22 кілометри.", say(distance, trip(km = 22.0), uk))
    }

    @Test fun `distance plural forms at the boundaries`() {
        for ((km, word) in listOf(1 to "kilometr", 2 to "kilometry", 5 to "kilometrów", 12 to "kilometrów", 22 to "kilometry", 101 to "kilometrów", 112 to "kilometrów")) {
            assertEquals("km=$km", "Ostatnia podróż: $km $word.", say(distance, trip(km = km.toDouble()), pl))
        }
        for ((km, word) in listOf(1 to "кілометр", 2 to "кілометри", 5 to "кілометрів", 12 to "кілометрів", 22 to "кілометри", 101 to "кілометр", 112 to "кілометрів")) {
            assertEquals("km=$km", "Остання поїздка: $km $word.", say(distance, trip(km = km.toDouble()), uk))
        }
    }

    @Test fun `a fractional distance is rounded to whole kilometres`() {
        assertEquals("Ostatnia podróż: 2 kilometry.", say(distance, trip(km = 1.5), pl))
        assertEquals("Ostatnia podróż: 12 kilometrów.", say(distance, trip(km = 12.4), pl))
        assertEquals("Остання поїздка: 13 кілометрів.", say(distance, trip(km = 12.5), uk))
    }

    @Test fun `a distance under half a kilometre is a fraction with the genitive, under 0,05 it is skipped`() {
        assertNull(say(distance, trip(km = 0.04), pl))
        assertNull(say(distance, trip(km = 0.04), uk))
        assertEquals("Ostatnia podróż: 0,1 kilometra.", say(distance, trip(km = 0.05), pl))
        assertEquals("Ostatnia podróż: 0,4 kilometra.", say(distance, trip(km = 0.4), pl))
        assertEquals("Остання поїздка: 0,4 кілометра.", say(distance, trip(km = 0.4), uk))
        assertEquals("Ostatnia podróż: 0,5 kilometra.", say(distance, trip(km = 0.49), pl))
        assertEquals("Ostatnia podróż: 1 kilometr.", say(distance, trip(km = 0.5), pl))
        assertEquals("Остання поїздка: 1 кілометр.", say(distance, trip(km = 1.0), uk))
    }

    @Test fun `a distance below 0,05 is skipped in the summary and the rest stays`() {
        assertEquals("Ostatnia podróż: zużyto 0,3 kilowatogodziny.", say(summary, trip(km = 0.04, kwh = 0.3), pl))
        assertNull(say(summary, trip(km = 0.04), pl))
    }

    @Test fun `consumption lists the fields the trip has, in order`() {
        val t = trip(kwh = 7.46, per100 = 15.34, fuel = 1.25)
        assertEquals(
            "Ostatnia podróż: zużycie 15,3 kilowatogodziny na 100 kilometrów, zużyto 7,5 kilowatogodziny, spalono 1,3 litra paliwa.",
            say(consumption, t, pl),
        )
        assertEquals(
            "Остання поїздка: витрата 15,3 кіловат-години на 100 кілометрів, витрачено 7,5 кіловат-години, спалено 1,3 літра пального.",
            say(consumption, t, uk),
        )
    }

    @Test fun `a missing field is skipped and never replaced by zero`() {
        assertEquals("Ostatnia podróż: zużyto 7,5 kilowatogodziny.", say(consumption, trip(kwh = 7.46), pl))
        assertEquals("Остання поїздка: витрата 15,3 кіловат-години на 100 кілометрів.", say(consumption, trip(per100 = 15.34), uk))
        val text = say(consumption, trip(km = 30.0, kwh = 5.0), pl)!!
        assertFalse(text, text.contains("100 kilometrów"))
        assertFalse(text, text.contains("paliwa"))
    }

    @Test fun `summary joins the distance and the consumption and works with the distance alone`() {
        assertEquals(
            "Ostatnia podróż: 22 kilometry, zużycie 15,3 kilowatogodziny na 100 kilometrów, zużyto 7,5 kilowatogodziny.",
            say(summary, trip(km = 22.0, kwh = 7.46, per100 = 15.34), pl),
        )
        assertEquals("Остання поїздка: 5 кілометрів.", say(summary, trip(km = 5.0), uk))
        assertEquals("Ostatnia podróż: zużyto 7,5 kilowatogodziny.", say(summary, trip(kwh = 7.46), pl))
    }

    @Test fun `a question whose own fields are missing has no answer even if others are present`() {
        assertNull(say(distance, trip(kwh = 7.0, per100 = 15.0, fuel = 1.0), pl))
        assertNull(say(consumption, trip(km = 30.0), pl))
        assertNull(say(consumption, trip(km = 30.0), uk))
    }

    @Test fun `no trip, no fields, zero, negative and non finite values are no data`() {
        for (l in listOf(pl, uk)) for (q in listOf(distance, consumption, summary)) {
            assertNull("$q $l no trip", say(q, null, l))
            assertNull("$q $l empty", say(q, trip(), l))
            for (bad in listOf(0.0, -3.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
                assertNull("$q $l $bad", say(q, trip(km = bad, kwh = bad, per100 = bad, fuel = bad), l))
            }
        }
    }

    @Test fun `the other languages have no trip answer at all`() {
        val full = trip(km = 22.0, kwh = 7.0, per100 = 15.0, fuel = 1.0)
        for (l in listOf(VoiceLanguage.RU, VoiceLanguage.EN, VoiceLanguage.ES)) for (q in listOf(distance, consumption, summary)) {
            assertNull("$q $l", say(q, full, l))
        }
    }

    @Test fun `the trip answer does not need the vehicle snapshot`() {
        assertEquals("Ostatnia podróż: 1 kilometr.", distance.answer(null, null, pl, trip(km = 1.0)))
    }
}
