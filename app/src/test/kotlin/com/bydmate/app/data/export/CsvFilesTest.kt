package com.bydmate.app.data.export

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class CsvFilesTest {

    @get:Rule val tmp = TemporaryFolder()

    private val day = LocalDate.of(2026, 3, 10)

    @Test
    fun `file is named by kind and date and holds the bytes`() {
        val file = CsvFiles.write(tmp.root, "trips", day, byteArrayOf(1, 2, 3))
        assertEquals("bydmate_trips_2026-03-10.csv", file.name)
        assertArrayEquals(byteArrayOf(1, 2, 3), file.readBytes())
    }

    @Test
    fun `a taken name is never overwritten`() {
        File(tmp.root, "bydmate_trips_2026-03-10.csv").writeText("old")
        val second = CsvFiles.write(tmp.root, "trips", day, byteArrayOf(9))
        val third = CsvFiles.write(tmp.root, "trips", day, byteArrayOf(8))
        assertEquals("bydmate_trips_2026-03-10_2.csv", second.name)
        assertEquals("bydmate_trips_2026-03-10_3.csv", third.name)
        assertEquals("old", File(tmp.root, "bydmate_trips_2026-03-10.csv").readText())
    }

    @Test
    fun `a gap in numbering is reused only after the first free name`() {
        File(tmp.root, "bydmate_charges_2026-03-10.csv").writeText("a")
        File(tmp.root, "bydmate_charges_2026-03-10_3.csv").writeText("c")
        assertEquals("bydmate_charges_2026-03-10_2.csv", CsvFiles.write(tmp.root, "charges", day, byteArrayOf()).name)
    }

    @Test
    fun `missing directory is created`() {
        val dir = File(tmp.root, "a/b")
        assertTrue(CsvFiles.write(dir, "trips", day, byteArrayOf(1)).exists())
    }

    @Test
    fun `no temp file is left after success`() {
        CsvFiles.write(tmp.root, "trips", day, byteArrayOf(1))
        assertEquals(listOf("bydmate_trips_2026-03-10.csv"), tmp.root.list()!!.toList())
    }

    @Test
    fun `empty content writes an empty file`() {
        assertEquals(0L, CsvFiles.write(tmp.root, "trips", day, byteArrayOf()).length())
    }

    @Test
    fun `a directory that cannot exist fails and leaves nothing behind`() {
        val blocker = tmp.newFile("blocker")
        try {
            CsvFiles.write(File(blocker, "sub"), "trips", day, byteArrayOf(1))
            fail("write into an impossible directory must throw")
        } catch (_: java.io.IOException) {
        }
        assertEquals(listOf("blocker"), tmp.root.list()!!.toList())
    }

    @Test
    fun `different kinds on one day do not collide`() {
        val a = CsvFiles.write(tmp.root, "trips", day, byteArrayOf(1))
        val b = CsvFiles.write(tmp.root, "charges", day, byteArrayOf(2))
        assertTrue(a.name != b.name)
        assertEquals(2, tmp.root.list()!!.size)
    }
}
