package com.bydmate.app.helper.offreport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Session lifecycle of the Wi-Fi keep-alive: who starts it, who ends it, and that nothing leaks a wakelock. */
class OffWifiKeepAliveSessionTest {

    private val rig = OffWifiRig()
    private val ka get() = rig.ka

    private fun armed(limitMin: Int = 0) = rig.also { check(ka.arm(OffWifiArm(true, false, limitMin, 11_800))) }

    @Test fun `never armed, a power-off does nothing`() {
        rig.wifiOn = { false }
        rig.off()
        rig.advanceMin(10)
        assertEquals(0, rig.enables)
        assertEquals(0, rig.acquireCalls)
        assertFalse(ka.status().active)
    }

    @Test fun `armed then disarmed before the power-off does nothing`() {
        armed()
        ka.arm(OffWifiArm(false, false, 0, 11_800))
        rig.wifiOn = { false }
        rig.off()
        rig.advanceMin(10)
        assertEquals(0, rig.enables)
        assertEquals(0, rig.acquireCalls)
    }

    @Test fun `armed power-off takes one wakelock and enables a Wi-Fi that is off, every minute`() {
        armed().wifiOn = { false }
        rig.off()
        assertEquals(1, rig.acquireCalls)
        assertEquals(1, rig.enables)
        rig.advanceMin(5)
        assertEquals(6, rig.enables)
        assertEquals(1, rig.acquireCalls)
        assertEquals(0, rig.released)
        assertTrue(ka.status().active)
    }

    @Test fun `a Wi-Fi that is on is left alone`() {
        armed().wifiOn = { true }
        rig.off()
        rig.advanceMin(10)
        assertEquals(0, rig.enables)
        assertTrue(ka.status().active)
    }

    @Test fun `an unreadable Wi-Fi state counts as off`() {
        armed().wifiOn = { null }
        rig.off()
        assertEquals(1, rig.enables)
    }

    @Test fun `Wi-Fi switched off twenty times in a row is switched on twenty times and the session lasts`() {
        var wifi = false
        armed().wifiOn = { wifi }
        rig.enable = { wifi = true; true }
        rig.off()
        repeat(19) { i ->
            wifi = false
            rig.advance(OffWifiKeepAlive.TICK_MS)
            assertEquals(i + 2, rig.enables)
        }
        assertEquals(20, rig.enables)
        assertTrue(ka.status().active)
        assertEquals(0, rig.released)
    }

    @Test fun `power on ends the session, releases the wakelock and silences the ticks`() {
        armed().wifiOn = { false }
        rig.off()
        rig.on()
        assertEquals(1, rig.released)
        assertFalse(ka.status().active)
        assertEquals("power_on", ka.status().lastStop)
        val before = rig.enables
        rig.advanceMin(30)
        assertEquals(before, rig.enables)
        assertEquals(1, rig.released)
    }

    @Test fun `a zero power value that is not a power-off does not stop the session`() {
        armed()
        rig.off()
        ka.onPower(0, false)
        rig.advance(0)
        assertTrue(ka.status().active)
        assertEquals(0, rig.released)
    }

    @Test fun `power on with no session does nothing`() {
        armed()
        rig.on()
        assertEquals("", ka.status().lastStop)
        assertEquals(0, rig.released)
    }

    @Test fun `off again after power on is a new session and the old ticks do not double it`() {
        armed().wifiOn = { false }
        rig.off()
        rig.advanceMin(2)
        rig.on()
        rig.off()
        assertEquals(2, rig.acquireCalls)
        assertEquals(1, rig.released)
        val before = rig.enables
        rig.advanceMin(10)
        assertEquals(10, rig.enables - before)
        assertTrue(ka.status().active)
    }

    @Test fun `a second power-off during a session keeps one session and one wakelock`() {
        armed().wifiOn = { false }
        rig.off()
        rig.off()
        rig.advanceMin(5)
        assertEquals(1, rig.acquireCalls)
        assertEquals(6, rig.enables)
        rig.on()
        assertEquals(1, rig.released)
    }

    @Test fun `two power-offs queued together start one session`() {
        armed()
        ka.onPower(0, true)
        ka.onPower(0, true)
        rig.advance(0)
        assertEquals(1, rig.acquireCalls)
    }

    @Test fun `a power on that lands before the queued start leaves no session`() {
        armed().wifiOn = { false }
        ka.onPower(0, true)
        ka.onPower(1, false)
        rig.advance(0)
        rig.advanceMin(5)
        assertFalse("the car is on: no session may run", ka.status().active)
        assertEquals(0, rig.enables)
        assertEquals(rig.acquireCalls, rig.released)
    }

    @Test fun `off, on, off queued together end on the last event, a running session`() {
        armed().wifiOn = { false }
        ka.onPower(0, true)
        ka.onPower(1, false)
        ka.onPower(0, true)
        rig.advance(0)
        assertTrue(ka.status().active)
        assertEquals(2, rig.acquireCalls)
        assertEquals(1, rig.released)
    }

    @Test fun `disarm in a session stops it with disarmed and releases the wakelock once`() {
        armed().wifiOn = { false }
        rig.off()
        ka.disarm()
        ka.disarm()
        assertEquals(1, rig.released)
        assertEquals("disarmed", ka.status().lastStop)
        val before = rig.enables
        rig.advanceMin(10)
        assertEquals(before, rig.enables)
    }

    @Test fun `disarm without a session records no stop and does not throw`() {
        armed()
        ka.disarm()
        assertEquals("", ka.status().lastStop)
        assertEquals(0, rig.released)
    }

    @Test fun `arm switched off in a session is a disarm`() {
        armed().wifiOn = { false }
        rig.off()
        assertTrue(ka.arm(OffWifiArm(false, false, 31, 0)))
        assertFalse(ka.status().active)
        assertEquals("disarmed", ka.status().lastStop)
        assertEquals(1, rig.released)
    }

    @Test fun `re-arming with another limit in a session leaves that session on its old limit`() {
        armed(30)
        rig.off()
        assertTrue(ka.arm(OffWifiArm(true, false, 60, 11_800)))
        assertEquals(30, ka.status().remainingMin)
        rig.advanceMin(31)
        assertFalse(ka.status().active)
        rig.off()
        assertEquals(60, ka.status().remainingMin)
    }

    @Test fun `re-armed after a disarm the next power-off starts a session`() {
        armed()
        ka.disarm()
        armed()
        rig.off()
        assertTrue(ka.status().active)
    }
}
