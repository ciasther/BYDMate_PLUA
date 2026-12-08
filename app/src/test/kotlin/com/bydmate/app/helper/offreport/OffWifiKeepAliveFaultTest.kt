package com.bydmate.app.helper.offreport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Refused input, failing hooks and the status numbers of the Wi-Fi keep-alive. */
class OffWifiKeepAliveFaultTest {

    private val rig = OffWifiRig()
    private val ka get() = rig.ka

    @Test fun `limits outside the list are refused and leave the armed state alone`() {
        assertTrue(ka.arm(OffWifiArm(true, false, 30, 11_800)))
        listOf(-1, 1, 29, 31, 1441, Int.MAX_VALUE, Int.MIN_VALUE).forEach {
            assertFalse("limit $it", ka.arm(OffWifiArm(true, false, it, 11_800)))
        }
        rig.off()
        assertEquals(30, ka.status().remainingMin)
    }

    @Test fun `a refused arm on a fresh instance stays disarmed`() {
        assertFalse(ka.arm(OffWifiArm(true, false, 31, 11_800)))
        rig.wifiOn = { false }
        rig.off()
        assertEquals(0, rig.enables)
        assertEquals(0, rig.acquireCalls)
    }

    @Test fun `every listed limit is accepted`() {
        OffWifiKeepAlive.LIMITS_MIN.forEach { assertTrue("limit $it", ka.arm(OffWifiArm(true, false, it, 11_800))) }
        assertEquals(setOf(0, 30, 60, 120, 240, 480, 1440), OffWifiKeepAlive.LIMITS_MIN)
    }

    @Test fun `no wakelock available, the session still runs`() {
        rig.acquire = { null }
        ka.arm(OffWifiArm(true, false, 0, 11_800))
        rig.wifiOn = { false }
        rig.off()
        rig.advanceMin(2)
        assertTrue(ka.status().active)
        assertEquals(3, rig.enables)
        ka.disarm()
        assertFalse(ka.status().active)
    }

    @Test fun `a wakelock that throws on acquire does not stop the session`() {
        rig.acquire = { error("no power service") }
        ka.arm(OffWifiArm(true, false, 0, 11_800))
        rig.wifiOn = { false }
        rig.off()
        rig.advanceMin(1)
        assertTrue(ka.status().active)
        assertEquals(2, rig.enables)
    }

    @Test fun `a wakelock that throws on close leaves a consistent state and a usable keep-alive`() {
        rig.acquire = { AutoCloseable { rig.released++; error("close failed") } }
        ka.arm(OffWifiArm(true, false, 0, 11_800))
        rig.off()
        rig.on()
        assertFalse(ka.status().active)
        assertEquals("power_on", ka.status().lastStop)
        assertEquals(1, rig.released)
        rig.off()
        assertTrue(ka.status().active)
        assertEquals(2, rig.acquireCalls)
    }

    @Test fun `enableWifi that throws or answers false does not end the session, the next tick tries again`() {
        ka.arm(OffWifiArm(true, false, 0, 11_800))
        rig.wifiOn = { false }
        rig.enable = { error("svc died") }
        rig.off()
        rig.advanceMin(1)
        assertEquals(2, rig.enables)
        rig.enable = { false }
        rig.advanceMin(2)
        assertEquals(4, rig.enables)
        assertTrue(ka.status().active)
        rig.enable = { true }
        rig.advanceMin(1)
        assertEquals(5, rig.enables)
    }

    @Test fun `a Wi-Fi state read that throws keeps the ticks coming`() {
        ka.arm(OffWifiArm(true, false, 0, 11_800))
        var reads = 0
        rig.wifiOn = { reads++; error("settings died") }
        rig.off()
        rig.advanceMin(3)
        assertEquals(4, reads)
        assertTrue(ka.status().active)
    }

    @Test fun `status without a session is inactive with zero minutes and no stop`() {
        assertEquals(OffWifiStatus(false, 0, 0, ""), ka.status())
    }

    @Test fun `status counts the minutes down, rounding up, and never under zero`() {
        ka.arm(OffWifiArm(true, false, 30, 11_800))
        rig.off()
        assertEquals(30, ka.status().remainingMin)
        rig.advanceMin(1)
        assertEquals(29, ka.status().remainingMin)
        rig.advance(30_000)
        assertEquals(29, ka.status().remainingMin)
        rig.advance(29 * OffWifiRig.MIN_MS - 31_000)
        assertEquals(1, ka.status().remainingMin)
    }

    @Test fun `status without a limit shows minus one and keeps the last voltage and stop after the end`() {
        ka.arm(OffWifiArm(true, false, 0, 11_800))
        rig.feed(12_345)
        rig.off()
        assertEquals(OffWifiStatus(true, -1, 12_345, ""), ka.status())
        rig.on()
        assertEquals(OffWifiStatus(false, 0, 12_345, "power_on"), ka.status())
    }
}
