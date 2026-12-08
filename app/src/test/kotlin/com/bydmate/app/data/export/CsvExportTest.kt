package com.bydmate.app.data.export

import com.bydmate.app.data.local.entity.ChargeEntity
import com.bydmate.app.data.local.entity.TripEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class CsvExportTest {

    private fun parse(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < csv.length) {
            val c = csv[i]
            when {
                quoted && c == '"' && csv.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ';' -> { row.add(cell.toString()); cell.clear() }
                !quoted && c == '\r' && csv.getOrNull(i + 1) == '\n' -> {
                    row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf(); i++
                }
                else -> cell.append(c)
            }
            i++
        }
        assertFalse("unterminated quote", quoted)
        return rows
    }

    @Test
    fun `empty list gives a header row only`() {
        assertEquals("a;b\r\n", CsvExport.build(listOf("a", "b"), emptyList()))
    }

    @Test
    fun `separator quote and line breaks force quoting`() {
        assertEquals("\"a;b\"", CsvExport.escape("a;b"))
        assertEquals("\"line1\nline2\"", CsvExport.escape("line1\nline2"))
        assertEquals("\"line1\rline2\"", CsvExport.escape("line1\rline2"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExport.escape("say \"hi\""))
        assertEquals("plain, comma", CsvExport.escape("plain, comma"))
        assertEquals("", CsvExport.escape(""))
    }

    @Test
    fun `hostile fields survive a round trip`() {
        val hostile = listOf("a;b", "\"", "\"\"", "x\r\ny", ";\";\n", "", " ", "żółć;日本", "\"start;")
        val csv = CsvExport.build(listOf("h1", "h2", "h3"), listOf(hostile.take(3), hostile.drop(3).take(3), hostile.drop(6).take(3)))
        val parsed = parse(csv)
        assertEquals(4, parsed.size)
        assertEquals(hostile.take(3), parsed[1])
        assertEquals(hostile.drop(3).take(3), parsed[2])
        assertEquals(hostile.drop(6), parsed[3])
    }

    @Test
    fun `a field with a line break does not add a record`() {
        val csv = CsvExport.build(listOf("a"), listOf(listOf("x\ny")))
        assertEquals(2, parse(csv).size)
    }

    @Test
    fun `bytes start with a utf8 bom and keep non ascii text`() {
        val bytes = CsvExport.toBytes(CsvExport.build(listOf("miejsce"), listOf(listOf("Łódź"))))
        assertEquals(listOf(0xEF, 0xBB, 0xBF), bytes.take(3).map { it.toInt() and 0xFF })
        assertEquals("miejsce\r\nŁódź\r\n", bytes.copyOfRange(3, bytes.size).toString(Charsets.UTF_8))
    }

    @Test
    fun `bom is written exactly once even for an empty document`() {
        assertEquals(3, CsvExport.toBytes("").size)
    }

    @Test
    fun `numbers use a dot whatever the device locale`() {
        val old = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            val csv = HistoryCsv.trips(listOf(TripEntity(startTs = 0L, distanceKm = 12.5, kwhConsumed = 1234.567)))
            val row = parse(csv)[1]
            assertEquals("12.50", row[2])
            assertEquals("1234.57", row[3])
            assertFalse(csv.substringAfter("\r\n").contains(","))
        } finally {
            Locale.setDefault(old)
        }
    }

    @Test
    fun `dates are iso 8601 with the zone offset`() {
        val zone = ZoneId.of("Europe/Warsaw")
        val trip = TripEntity(startTs = 1_768_471_200_000L, endTs = 1_768_474_800_000L)
        val row = parse(HistoryCsv.trips(listOf(trip), zone))[1]
        assertEquals("2026-01-15T11:00:00+01:00", row[0])
        assertEquals("2026-01-15T12:00:00+01:00", row[1])
    }

    @Test
    fun `missing values are empty cells and every row has the header width`() {
        val trips = parse(HistoryCsv.trips(listOf(TripEntity(startTs = 0L)), ZoneId.of("UTC")))
        assertEquals(trips[0].size, trips[1].size)
        assertEquals(List(8) { "" }, trips[1].drop(2))
        val charges = parse(HistoryCsv.charges(listOf(ChargeEntity(startTs = 0L)), ZoneId.of("UTC")))
        assertEquals(charges[0].size, charges[1].size)
        assertEquals(List(8) { "" }, charges[1].drop(2))
    }

    @Test
    fun `empty history still yields the header`() {
        assertEquals(1, parse(HistoryCsv.trips(emptyList())).size)
        assertEquals(1, parse(HistoryCsv.charges(emptyList())).size)
    }

    @Test
    fun `charge type with the separator stays in its own cell`() {
        val charge = ChargeEntity(startTs = 0L, type = "A;\"C\"", kwhCharged = 7.0, lat = 53.9, lon = 27.5)
        val row = parse(HistoryCsv.charges(listOf(charge), ZoneId.of("UTC")))[1]
        assertEquals("A;\"C\"", row[2])
        assertEquals("7.00", row[3])
        assertEquals("53.900000", row[8])
        assertEquals("27.500000", row[9])
        assertTrue(row.size == 10)
    }
}
