package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class VehicleQuestionHistoryTest {

    private val warsaw = ZoneId.of("Europe/Warsaw")
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val pl = VoiceLanguage.PL
    private val uk = VoiceLanguage.UK

    private fun ms(zone: ZoneId, y: Int, m: Int, d: Int, time: LocalTime): Long =
        ZonedDateTime.of(LocalDate.of(y, m, d), time, zone).toInstant().toEpochMilli()

    private fun ms(zone: ZoneId, y: Int, m: Int, d: Int, h: Int = 0): Long = ms(zone, y, m, d, LocalTime.of(h, 0))

    // 2026-12-09 is a Wednesday.
    @Test fun `day starts at local midnight and one ms earlier is the previous day`() {
        val start = ms(warsaw, 2026, 12, 9)
        assertEquals(start, VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_TODAY, start, warsaw))
        assertEquals(start, VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_TODAY, start + 86_399_999, warsaw))
        assertEquals(ms(warsaw, 2026, 12, 8), VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_TODAY, start - 1, warsaw))
    }

    @Test fun `week starts on Monday, also when today is Monday or Sunday`() {
        val monday = ms(warsaw, 2026, 12, 7)
        assertEquals(monday, VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_WEEK, ms(warsaw, 2026, 12, 9, 12), warsaw))
        assertEquals(monday, VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_WEEK, ms(warsaw, 2026, 12, 7, LocalTime.of(0, 1)), warsaw))
        assertEquals(monday, VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_WEEK, ms(warsaw, 2026, 12, 13, LocalTime.of(23, 59)), warsaw))
        assertEquals(ms(warsaw, 2026, 12, 7), VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_WEEK, ms(warsaw, 2026, 12, 14) - 1, warsaw))
    }

    @Test fun `week can start in the previous month and year`() {
        assertEquals(ms(warsaw, 2026, 12, 28), VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_WEEK, ms(warsaw, 2027, 1, 1, 10), warsaw))
    }

    @Test fun `month starts on the first for every month question`() {
        val now = ms(warsaw, 2026, 12, 31, LocalTime.of(23, 59))
        val first = ms(warsaw, 2026, 12, 1)
        for (q in listOf(VehicleQuestion.DISTANCE_MONTH, VehicleQuestion.TRIP_COST_MONTH, VehicleQuestion.CHARGE_COST_MONTH)) {
            assertEquals(q.name, first, VehicleQuestionHistory.periodStart(q, now, warsaw))
        }
        assertEquals(ms(warsaw, 2026, 12, 1), VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_MONTH, first, warsaw))
        assertEquals(ms(warsaw, 2026, 11, 1), VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_MONTH, first - 1, warsaw))
    }

    @Test fun `the same instant is another day in another zone`() {
        val instant = ms(warsaw, 2026, 12, 9, LocalTime.of(0, 30))
        assertEquals(ms(warsaw, 2026, 12, 9), VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_TODAY, instant, warsaw))
        assertEquals(ms(tokyo, 2026, 12, 9), VehicleQuestionHistory.periodStart(VehicleQuestion.DISTANCE_TODAY, instant, tokyo))
    }

    @Test fun `no trips, zero or broken distance is no data, never zero kilometres`() {
        for (t in listOf(
            TripTotals(0.0, 0.0, 0.0, 0), TripTotals(50.0, 9.0, 3.0, 0), TripTotals(0.0, 1.0, 1.0, 3),
            TripTotals(-5.0, 1.0, 1.0, 3), TripTotals(Double.NaN, 1.0, 1.0, 3), TripTotals(Double.POSITIVE_INFINITY, 1.0, 1.0, 3),
        )) {
            assertEquals("$t", "Nie mam danych.", VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_TODAY, t, "zł", pl))
            assertEquals("$t", "Немає даних.", VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_WEEK, t, "zł", uk))
        }
    }

    @Test fun `distance answer names the period and the rounded kilometres`() {
        val t = TripTotals(123.4, 20.0, 15.0, 4)
        val today = VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_TODAY, t, "zł", pl)
        assertTrue(today, today.startsWith("Dziś przejechałeś 123 kilometry"))
        assertTrue(VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_WEEK, t, "zł", pl).startsWith("W tym tygodniu"))
        assertTrue(VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_MONTH, t, "zł", pl).startsWith("W tym miesiącu"))
        val ukText = VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_TODAY, t, "грн", uk)
        assertTrue(ukText, ukText.startsWith("Сьогодні ви проїхали 123 кілометри"))
    }

    @Test fun `consumption is left out when energy is zero or broken`() {
        for (kwh in listOf(0.0, -1.0, Double.NaN)) {
            val a = VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_TODAY, TripTotals(100.0, kwh, 0.0, 1), "zł", pl)
            assertTrue(a, !a.contains("zużycie") && a.endsWith("."))
        }
        val ok = VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_TODAY, TripTotals(100.0, 15.0, 0.0, 1), "zł", pl)
        assertTrue(ok, ok.contains("zużycie"))
    }

    @Test fun `a trip shorter than half a kilometre is not said as zero kilometres`() {
        val a = VehicleQuestionHistory.tripAnswer(VehicleQuestion.DISTANCE_TODAY, TripTotals(0.3, 0.1, 0.0, 1), "zł", pl)
        assertTrue(a, !a.contains(" 0 kilometr") && a.contains("kilometra"))
    }

    @Test fun `trip cost needs a positive finite cost and uses a comma and the currency`() {
        val a = VehicleQuestionHistory.tripAnswer(VehicleQuestion.TRIP_COST_MONTH, TripTotals(100.0, 15.0, 12.5, 2), "zł", pl)
        assertEquals("W tym miesiącu przejazdy kosztowały 12,50 zł.", a)
        assertEquals("Цього місяця поїздки коштували 12,50 грн.",
            VehicleQuestionHistory.tripAnswer(VehicleQuestion.TRIP_COST_MONTH, TripTotals(100.0, 15.0, 12.5, 2), "грн", uk))
        for (cost in listOf(0.0, -3.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertEquals("$cost", "Nie mam danych.",
                VehicleQuestionHistory.tripAnswer(VehicleQuestion.TRIP_COST_MONTH, TripTotals(100.0, 15.0, cost, 2), "zł", pl))
        }
    }

    private val now = ms(warsaw, 2026, 12, 9, 15)

    @Test fun `no charge at all is no data for every last-charge question`() {
        for (q in listOf(VehicleQuestion.LAST_CHARGE_COST, VehicleQuestion.LAST_CHARGE_KWH, VehicleQuestion.LAST_CHARGE_WHEN)) {
            assertEquals(q.name, "Nie mam danych.", VehicleQuestionHistory.chargeAnswer(q, null, Money(0.0, "zł"), null, pl))
            assertEquals(q.name, "Немає даних.", VehicleQuestionHistory.chargeAnswer(q, null, Money(0.0, "zł"), null, uk))
        }
    }

    @Test fun `null cost or energy of the last charge is no data, not zero`() {
        val last = ChargeFacts(now - 1000, null, null)
        assertEquals("Nie mam danych.", VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_COST, last, Money(0.0, "zł"), null, pl))
        assertEquals("Nie mam danych.", VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_KWH, last, Money(0.0, "zł"), null, pl))
        assertTrue(VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_WHEN, last, Money(0.0, "zł"), 0L, pl).startsWith("Ostatnio"))
        val zero = ChargeFacts(now, 0.0, 0.0)
        assertEquals("Nie mam danych.", VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_COST, zero, Money(0.0, "zł"), null, pl))
        assertEquals("Nie mam danych.", VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_KWH, zero, Money(0.0, "zł"), null, pl))
    }

    @Test fun `charge cost and month cost are said with currency`() {
        val last = ChargeFacts(now, 30.0, 18.4)
        assertEquals("Ostatnie ładowanie kosztowało 18,40 zł.",
            VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_COST, last, Money(0.0, "zł"), null, pl))
        assertEquals("W tym miesiącu na ładowanie wydałeś 99,99 zł.",
            VehicleQuestionHistory.chargeAnswer(VehicleQuestion.CHARGE_COST_MONTH, null, Money(99.99, "zł"), null, pl))
        assertEquals("Немає даних.",
            VehicleQuestionHistory.chargeAnswer(VehicleQuestion.CHARGE_COST_MONTH, null, Money(0.0, "грн"), null, uk))
    }

    @Test fun `last charge date speaks the given number of days`() {
        fun whenAnswer(days: Long?, lang: VoiceLanguage = pl) =
            VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_WHEN, ChargeFacts(now, 1.0, 1.0), Money(0.0, "zł"), days, lang)
        assertEquals("Ostatnio ładowałeś dzisiaj.", whenAnswer(0L))
        assertEquals("Ostatnio ładowałeś wczoraj.", whenAnswer(1L))
        assertEquals("Ostatnio ładowałeś 2 dni temu.", whenAnswer(2L))
        assertEquals("Ostatnio ładowałeś 40 dni temu.", whenAnswer(40L))
        assertEquals("Востаннє ви заряджалися сьогодні.", whenAnswer(0L, uk))
        assertTrue(whenAnswer(2L, uk).contains("2 дні тому"))
        assertEquals("Nie mam danych.", whenAnswer(null))
    }

    @Test fun `a negative day count is no data`() {
        val future = ChargeFacts(ms(warsaw, 2026, 12, 12), 1.0, 1.0)
        assertEquals("Nie mam danych.", VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_WHEN, future, Money(0.0, "zł"), -3L, pl))
        assertEquals("Немає даних.", VehicleQuestionHistory.chargeAnswer(VehicleQuestion.LAST_CHARGE_WHEN, future, Money(0.0, "zł"), -1L, uk))
    }

    @Test fun `daysBetween counts calendar days around local midnight`() {
        fun d(start: Long) = VehicleQuestionHistory.daysBetween(start, now, warsaw)
        assertEquals(0L, d(ms(warsaw, 2026, 12, 9, LocalTime.of(0, 0))))
        assertEquals(1L, d(ms(warsaw, 2026, 12, 9) - 1))
        assertEquals(1L, d(ms(warsaw, 2026, 12, 8)))
        assertEquals(2L, d(ms(warsaw, 2026, 12, 8) - 1))
        assertEquals(40L, d(ms(warsaw, 2026, 10, 30, 8)))
        assertEquals(-3L, d(ms(warsaw, 2026, 12, 12)))
    }

    @Test fun `daysBetween follows the zone, not the elapsed hours`() {
        val start = ms(warsaw, 2026, 12, 8, LocalTime.of(23, 50))
        val nowMs = ms(warsaw, 2026, 12, 9, LocalTime.of(0, 10))
        assertEquals(1L, VehicleQuestionHistory.daysBetween(start, nowMs, warsaw))
        assertEquals(0L, VehicleQuestionHistory.daysBetween(start, nowMs, tokyo))
    }

    @Test fun `a question of another kind gets no data instead of a wrong answer`() {
        assertEquals("Nie mam danych.", VehicleQuestionHistory.chargeAnswer(VehicleQuestion.DISTANCE_TODAY, ChargeFacts(now, 1.0, 1.0), Money(5.0, "zł"), 0L, pl))
    }
}
