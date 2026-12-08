package com.bydmate.app.data.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seat massage (dev 1023 carve-out), ambient brightness levels and passenger temperature. */
class WriteAllowlistMassageAmbientTest {

    private val levelFids = listOf(1276190736, 1276190739)
    private val modeFids = listOf(1276190752, 1276190756)
    private val ambientFid = 1069547536

    private fun entry(fid: Int, value: Int, dev: Int = 1023, min: Int = value, max: Int = value) =
        WriteEntry("t", dev, fid, null, min, max, "seats", false, "test")

    @Test fun `massage fids are carved out of banned dev 1023 and the rest of the device stays banned`() {
        for (fid in levelFids + modeFids) {
            assertFalse("fid $fid", WriteAllowlist.isBanned(1023, fid))
            assertTrue((1023 to fid) in WriteAllowlist.BANNED_DEV_FID_EXCEPTIONS)
        }
        for (neighbour in listOf(1276190735, 1276190737, 1276190738, 1276190740, 1276190751, 1276190753, 1276190757)) {
            assertTrue("fid $neighbour must stay banned", WriteAllowlist.isBanned(1023, neighbour))
        }
        assertFalse("the carve-out is per device", (1000 to 1276190736) in WriteAllowlist.BANNED_DEV_FID_EXCEPTIONS)
    }

    @Test fun `massage level accepts 1 to 3 only`() {
        for (fid in levelFids) {
            for (v in 1..3) assertTrue("fid $fid v=$v", WriteAllowlist.valuesAllowed(entry(fid, v)))
            for (v in listOf(0, 4, -1, 100)) assertFalse("fid $fid v=$v", WriteAllowlist.valuesAllowed(entry(fid, v)))
            assertFalse("range", WriteAllowlist.valuesAllowed(entry(fid, 1, min = 1, max = 3)))
        }
    }

    @Test fun `massage mode accepts 1 to 6 only`() {
        for (fid in modeFids) {
            for (v in 1..6) assertTrue("fid $fid v=$v", WriteAllowlist.valuesAllowed(entry(fid, v)))
            for (v in listOf(0, 7, -1, 255)) assertFalse("fid $fid v=$v", WriteAllowlist.valuesAllowed(entry(fid, v)))
            assertFalse("range", WriteAllowlist.valuesAllowed(entry(fid, 1, min = 1, max = 6)))
        }
    }

    @Test fun `loadProduction drops competitor massage values outside the restriction`() {
        val fixture = """
            {
              "lvl_zero":  { "featureId": 1276190736, "deviceType": 1023, "value": 0 },
              "lvl_four":  { "featureId": 1276190739, "deviceType": 1023, "value": 4 },
              "mode_zero": { "featureId": 1276190752, "deviceType": 1023, "value": 0 },
              "mode_seven":{ "featureId": 1276190756, "deviceType": 1023, "value": 7 },
              "lvl_range": { "featureId": 1276190736, "deviceType": 1023 }
            }
        """.trimIndent()
        val al = WriteAllowlist.loadProduction { fixture }
        for (name in listOf("lvl_zero", "lvl_four", "mode_zero", "mode_seven", "lvl_range")) {
            assertNull(name, al.find(name))
        }
    }

    @Test fun `ambient brightness levels are raw 2 3 4 and raw 0 and 6 are refused`() {
        val al = WriteAllowlist.loadProduction { "{}" }
        for ((lvl, raw) in listOf(1 to 2, 2 to 3, 3 to 4)) {
            val e = al.find("ambient_light_lvl$lvl") ?: error("missing ambient_light_lvl$lvl")
            assertEquals(1023, e.dev)
            assertEquals(ambientFid, e.writeFid)
            assertEquals(raw, e.valueMin)
            assertEquals(raw, e.valueMax)
            assertFalse(e.validated)
        }
        for (bad in listOf(0, 6)) {
            val fixture = """{"amb_$bad": { "featureId": $ambientFid, "deviceType": 1023, "value": $bad }}"""
            assertNull("raw $bad", WriteAllowlist.loadProduction { fixture }.find("amb_$bad"))
        }
    }

    @Test fun `passenger temperature is dev 1000 fid 501219376 range 16 to 33 unvalidated`() {
        val e = WriteAllowlist.loadProduction { "{}" }.find("ac_temp_deputy")
        assertNotNull(e)
        e!!
        assertEquals(1000, e.dev)
        assertEquals(501219376, e.writeFid)
        assertEquals(16, e.valueMin)
        assertEquals(33, e.valueMax)
        assertFalse(e.validated)
    }
}
