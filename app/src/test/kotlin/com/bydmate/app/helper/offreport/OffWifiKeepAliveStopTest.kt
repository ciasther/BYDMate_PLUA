package com.bydmate.app.helper.offreport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The limit, the fuse and the 12 V guard of the Wi-Fi keep-alive: every stop releases the wakelock, none fires early. */
class OffWifiKeepAliveStopTest {

    private val rig = OffWifiRig()
    private val ka get() = rig.ka
    private val minute = OffWifiRig.MIN_MS

    private fun session(limitMin: Int = 0, minMv: Int = 11_800) {
        check(ka.arm(OffWifiArm(true, false, limitMin, minMv)))
        rig.wifiOn = { false }
        rig.off()
    }

    @Test fun `limit 30 stops at 30 minutes, releases once, and late ticks do nothing`() {
        session(30)
        rig.advanceMin(29)
        assertTrue(ka.status().active)
        rig.advanceMin(1)
        assertFalse(ka.status().active)
        assertEquals("limit", ka.status().lastStop)
        assertEquals(1, rig.released)
        val enables = rig.enables
        rig.advanceMin(180)
        assertEquals(enables, rig.enables)
        assertEquals(1, rig.released)
    }

    @Test fun `every limit stops exactly at its minute`() {
        listOf(30, 60, 120, 240, 480, 1440).forEach { limit ->
            val r = OffWifiRig()
            check(r.ka.arm(OffWifiArm(true, false, limit, 11_800)))
            r.wifiOn = { false }
            r.off()
            r.advance(limit * 60_000L - 1)
            assertTrue("limit $limit stopped early", r.ka.status().active)
            r.advance(1)
            assertFalse("limit $limit did not stop", r.ka.status().active)
            assertEquals(1, r.released)
        }
    }

    @Test fun `limit 0 is still running after 48 hours`() {
        session(0)
        rig.advanceMin(48 * 60L)
        assertTrue(ka.status().active)
        assertEquals(-1, ka.status().remainingMin)
        assertEquals(0, rig.released)
    }

    @Test fun `a frozen clock cannot hold the session past the fuse`() {
        rig.clockFn = { 0L }
        session(30)
        rig.advance(30 * minute + OffWifiKeepAlive.FUSE_EXTRA_MS - 1)
        assertTrue(ka.status().active)
        rig.advance(1)
        assertFalse(ka.status().active)
        assertEquals("limit", ka.status().lastStop)
        assertEquals(1, rig.released)
    }

    @Test fun `a clock that jumps back cannot hold the session past the fuse`() {
        session(30)
        rig.clockFn = { 1_000_000_000L - rig.now }
        rig.advance(30 * minute + OffWifiKeepAlive.FUSE_EXTRA_MS)
        assertFalse(ka.status().active)
        assertEquals(1, rig.released)
    }

    @Test fun `one low reading does not stop`() {
        rig.feed(11_000)
        session()
        rig.advanceMin(10)
        assertTrue(ka.status().active)
        assertEquals(0, rig.released)
    }

    @Test fun `low, high, low, high never stops`() {
        rig.feed(11_000, 12_000, 11_000, 12_000, 11_000, 12_000)
        session()
        rig.advanceMin(10)
        assertTrue(ka.status().active)
    }

    @Test fun `two low readings in a row stop with low_voltage and release the wakelock`() {
        rig.feed(11_000, 11_100)
        session()
        rig.advance(OffWifiKeepAlive.TICK_MS)
        assertFalse(ka.status().active)
        assertEquals("low_voltage", ka.status().lastStop)
        assertEquals(11_100, ka.status().lastVoltageMilli)
        assertEquals(1, rig.released)
        val enables = rig.enables
        rig.advanceMin(10)
        assertEquals(enables, rig.enables)
    }

    @Test fun `a missing reading between two low ones does not reset the count`() {
        rig.feed(11_000, null, 11_000)
        session()
        rig.advanceMin(1)
        assertTrue(ka.status().active)
        rig.advanceMin(1)
        assertFalse(ka.status().active)
        assertEquals("low_voltage", ka.status().lastStop)
    }

    @Test fun `a good reading between two low ones resets the count`() {
        rig.feed(11_000, 12_000, 11_000, 12_000)
        session()
        rig.advanceMin(3)
        assertTrue(ka.status().active)
    }

    @Test fun `exactly the threshold is not low, one under it is`() {
        rig.feed(11_800, 11_800, 11_800, 11_800)
        session(minMv = 11_800)
        rig.advanceMin(5)
        assertTrue(ka.status().active)

        val r = OffWifiRig()
        check(r.ka.arm(OffWifiArm(true, false, 0, 11_800)))
        r.feed(11_799, 11_799)
        r.off()
        r.advance(OffWifiKeepAlive.TICK_MS)
        assertFalse(r.ka.status().active)
    }

    @Test fun `no voltage at all never ends the session`() {
        rig.voltage = { null }
        session()
        rig.advanceMin(600)
        assertTrue(ka.status().active)
        assertEquals(0, ka.status().lastVoltageMilli)
        assertEquals(0, rig.released)
    }

    @Test fun `a voltage read that throws neither ends the session nor blocks switching Wi-Fi on`() {
        rig.voltage = { error("sensor") }
        session()
        rig.advanceMin(3)
        assertTrue(ka.status().active)
        assertEquals(4, rig.enables)
    }

    @Test fun `a threshold under the band is clamped up to 11500 and one over it down to 12600`() {
        val low = OffWifiRig()
        check(low.ka.arm(OffWifiArm(true, false, 0, 5_000)))
        low.feed(11_499, 11_499)
        low.off()
        low.advance(OffWifiKeepAlive.TICK_MS)
        assertFalse(low.ka.status().active)

        val ok = OffWifiRig()
        check(ok.ka.arm(OffWifiArm(true, false, 0, 5_000)))
        ok.feed(11_500, 11_500, 11_500)
        ok.off()
        ok.advanceMin(2)
        assertTrue(ok.ka.status().active)

        val high = OffWifiRig()
        check(high.ka.arm(OffWifiArm(true, false, 0, Int.MAX_VALUE)))
        high.feed(12_599, 12_599)
        high.off()
        high.advance(OffWifiKeepAlive.TICK_MS)
        assertFalse(high.ka.status().active)

        val edge = OffWifiRig()
        check(edge.ka.arm(OffWifiArm(true, false, 0, Int.MAX_VALUE)))
        edge.feed(12_600, 12_600, 12_600)
        edge.off()
        edge.advanceMin(2)
        assertTrue(edge.ka.status().active)
    }
}
