package com.bydmate.app.voice

import com.bydmate.app.data.local.dao.ChargeDao
import com.bydmate.app.data.local.dao.ChargeSummary
import com.bydmate.app.data.local.dao.TripDao
import com.bydmate.app.data.local.dao.TripSummary
import com.bydmate.app.data.local.entity.ChargeEntity
import com.bydmate.app.data.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class VoiceHistoryTest {

    private val warsaw = ZoneId.of("Europe/Warsaw")
    private val now = ZonedDateTime.of(2026, 12, 9, 15, 0, 0, 0, warsaw).toInstant().toEpochMilli() // Wednesday
    private fun at(y: Int, m: Int, d: Int, h: Int = 0) = ZonedDateTime.of(y, m, d, h, 0, 0, 0, warsaw).toInstant().toEpochMilli()

    private val trips = mockk<TripDao>()
    private val charges = mockk<ChargeDao>()
    private val settings = mockk<SettingsRepository> {
        coEvery { getCurrency() } returns SettingsRepository.Currency("PLN", "zł")
    }
    private val history = VoiceHistory(trips, charges, settings).also {
        it.clock = { now }
        it.zone = { warsaw }
    }

    private fun answer(q: VehicleQuestion, lang: VoiceLanguage = VoiceLanguage.PL) = runBlocking { history.answer(q, lang) }

    @Test fun `distance today asks the dao from local midnight to now`() {
        coEvery { trips.getPeriodSummary(any(), any()) } returns TripSummary(42.0, 7.0, 2, 5.0)
        val text = answer(VehicleQuestion.DISTANCE_TODAY)
        assertTrue(text, text.startsWith("Dziś przejechałeś 42 kilometry"))
        coVerify(exactly = 1) { trips.getPeriodSummary(at(2026, 12, 9), now) }
    }

    @Test fun `week and month use Monday and the first of the month`() {
        coEvery { trips.getPeriodSummary(any(), any()) } returns TripSummary(10.0, 1.0, 1, 1.0)
        answer(VehicleQuestion.DISTANCE_WEEK)
        answer(VehicleQuestion.DISTANCE_MONTH)
        coVerify { trips.getPeriodSummary(at(2026, 12, 7), now) }
        coVerify { trips.getPeriodSummary(at(2026, 12, 1), now) }
    }

    @Test fun `the day border follows the configured zone`() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        history.zone = { tokyo }
        coEvery { trips.getPeriodSummary(any(), any()) } returns TripSummary(10.0, 1.0, 1, 1.0)
        answer(VehicleQuestion.DISTANCE_TODAY)
        coVerify { trips.getPeriodSummary(java.time.LocalDate.of(2026, 12, 9).atStartOfDay(tokyo).toInstant().toEpochMilli(), now) }
    }

    @Test fun `no trips is no data in both languages`() {
        coEvery { trips.getPeriodSummary(any(), any()) } returns TripSummary(0.0, 0.0, 0, 0.0)
        assertEquals("Nie mam danych.", answer(VehicleQuestion.DISTANCE_TODAY))
        assertEquals("Немає даних.", answer(VehicleQuestion.DISTANCE_MONTH, VoiceLanguage.UK))
    }

    @Test fun `trip cost uses the configured currency symbol`() {
        coEvery { trips.getPeriodSummary(any(), any()) } returns TripSummary(100.0, 15.0, 3, 12.5)
        assertEquals("W tym miesiącu przejazdy kosztowały 12,50 zł.", answer(VehicleQuestion.TRIP_COST_MONTH))
    }

    private fun charge(startTs: Long, kwh: Double?, cost: Double?, status: String = "COMPLETED") =
        ChargeEntity(startTs = startTs, kwhCharged = kwh, cost = cost, status = status)

    @Test fun `the newest completed charge is used and an unfinished newer one is skipped`() {
        every { charges.getByDateRange(0L, now) } returns flowOf(
            listOf(charge(at(2026, 12, 9, 10), 5.0, 99.0, status = "IN_PROGRESS"), charge(at(2026, 12, 8, 10), 30.0, 18.4)),
        )
        assertEquals("Ostatnie ładowanie kosztowało 18,40 zł.", answer(VehicleQuestion.LAST_CHARGE_COST))
        assertEquals("Ostatnio ładowałeś wczoraj.", answer(VehicleQuestion.LAST_CHARGE_WHEN))
    }

    @Test fun `no charges and only unfinished charges are no data`() {
        every { charges.getByDateRange(0L, now) } returns flowOf(emptyList())
        assertEquals("Nie mam danych.", answer(VehicleQuestion.LAST_CHARGE_WHEN))
        every { charges.getByDateRange(0L, now) } returns flowOf(listOf(charge(now - 1000, 5.0, 1.0, status = "IN_PROGRESS")))
        assertEquals("Nie mam danych.", answer(VehicleQuestion.LAST_CHARGE_KWH))
    }

    @Test fun `a charge with null cost and energy is no data, not zero`() {
        every { charges.getByDateRange(0L, now) } returns flowOf(listOf(charge(now - 1000, null, null)))
        assertEquals("Nie mam danych.", answer(VehicleQuestion.LAST_CHARGE_COST))
        assertEquals("Немає даних.", answer(VehicleQuestion.LAST_CHARGE_KWH, VoiceLanguage.UK))
    }

    @Test fun `charge cost of the month reads the month summary`() {
        coEvery { charges.getPeriodSummary(any(), any()) } returns ChargeSummary(3, 90.0, 55.5)
        assertEquals("W tym miesiącu na ładowanie wydałeś 55,50 zł.", answer(VehicleQuestion.CHARGE_COST_MONTH))
        coVerify { charges.getPeriodSummary(at(2026, 12, 1), now) }
    }

    @Test fun `a failing dao is no data, never a crash`() {
        coEvery { trips.getPeriodSummary(any(), any()) } throws IllegalStateException("db closed")
        every { charges.getByDateRange(any(), any()) } throws IllegalStateException("db closed")
        assertEquals("Nie mam danych.", answer(VehicleQuestion.DISTANCE_TODAY))
        assertEquals("Немає даних.", answer(VehicleQuestion.LAST_CHARGE_COST, VoiceLanguage.UK))
    }

    @Test fun `a failing settings read is no data`() {
        coEvery { settings.getCurrency() } throws IllegalStateException("x")
        assertEquals("Nie mam danych.", answer(VehicleQuestion.DISTANCE_TODAY))
    }

    @Test fun `cancellation is not swallowed`() {
        coEvery { trips.getPeriodSummary(any(), any()) } throws CancellationException("stop")
        try {
            answer(VehicleQuestion.DISTANCE_TODAY)
            fail("cancellation must propagate")
        } catch (_: CancellationException) {
        }
    }
}
