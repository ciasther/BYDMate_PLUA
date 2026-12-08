package com.bydmate.app.ui.trips

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CustomRangeTest {

    private fun utcMs(y: Int, m: Int, d: Int) =
        LocalDate.of(y, m, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun startOf(zone: ZoneId, y: Int, m: Int, d: Int) =
        LocalDate.of(y, m, d).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun `the whole end day is included`() {
        val zone = ZoneId.of("Europe/Warsaw")
        val (from, to) = customRangeMillis(utcMs(2026, 3, 10), utcMs(2026, 3, 12), zone)
        assertEquals(startOf(zone, 2026, 3, 10), from)
        assertEquals(startOf(zone, 2026, 3, 13) - 1, to)
        val lateEvening = startOf(zone, 2026, 3, 12) + 23 * 3_600_000L + 59 * 60_000L
        assertTrue(lateEvening in from..to)
        assertTrue(startOf(zone, 2026, 3, 13) !in from..to)
        assertTrue(startOf(zone, 2026, 3, 10) - 1 !in from..to)
    }

    @Test
    fun `reversed dates give the same range`() {
        val zone = ZoneId.of("UTC")
        assertEquals(
            customRangeMillis(utcMs(2026, 3, 10), utcMs(2026, 3, 12), zone),
            customRangeMillis(utcMs(2026, 3, 12), utcMs(2026, 3, 10), zone),
        )
    }

    @Test
    fun `one day range covers exactly that day`() {
        val zone = ZoneId.of("UTC")
        val (from, to) = customRangeMillis(utcMs(2026, 6, 1), utcMs(2026, 6, 1), zone)
        assertEquals(86_400_000L - 1, to - from)
    }

    @Test
    fun `a day with a clock change ends at the next local midnight`() {
        val zone = ZoneId.of("Europe/Warsaw")
        val (from, to) = customRangeMillis(utcMs(2026, 3, 29), utcMs(2026, 3, 29), zone)
        assertEquals(23 * 3_600_000L - 1, to - from)
        val (f2, t2) = customRangeMillis(utcMs(2026, 10, 25), utcMs(2026, 10, 25), zone)
        assertEquals(25 * 3_600_000L - 1, t2 - f2)
    }

    @Test
    fun `picker day is not shifted by a far east or far west zone`() {
        for (id in listOf("Pacific/Kiritimati", "Pacific/Pago_Pago")) {
            val zone = ZoneId.of(id)
            val (from, to) = customRangeMillis(utcMs(2026, 3, 10), utcMs(2026, 3, 10), zone)
            assertEquals(id, startOf(zone, 2026, 3, 10), from)
            assertEquals(id, startOf(zone, 2026, 3, 11) - 1, to)
        }
    }

    @Test
    fun `label needs both ends`() {
        assertNull(customRangeLabel(null, 1L))
        assertNull(customRangeLabel(1L, null))
        assertNull(customRangeLabel(null, null))
    }

    @Test
    fun `label shows both dates`() {
        val label = customRangeLabel(utcMs(2026, 3, 10) + 43_200_000L, utcMs(2026, 3, 20) + 43_200_000L)
        assertNotNull(label)
        assertTrue(label, label!!.contains(" – "))
        assertTrue(label, label.substringBefore(" – ") != label.substringAfter(" – "))
    }
}
