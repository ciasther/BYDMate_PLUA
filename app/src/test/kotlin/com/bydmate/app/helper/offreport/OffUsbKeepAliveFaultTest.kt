package com.bydmate.app.helper.offreport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The USB half under failure and re-arming: throwing hooks, off-on-off, mode switches, refused limits. */
class OffUsbKeepAliveFaultTest {

    private val rig = OffWifiRig()
    private val ka get() = rig.ka

    @Test fun `a wake-up that throws leaves the chain, the session and the wifi going`() {
        rig.wakeUp = { error("power service gone") }
        rig.armBoth(wifi = true, usb = true)
        rig.wifiOn = { false }
        rig.off()
        rig.advance(480_000)
        assertEquals(2, rig.wakeUps)
        assertEquals(47, rig.activities)
        assertEquals(9, rig.enables)
        assertTrue(ka.status().active)
    }

    @Test fun `a user activity that throws leaves the chain, the session and the wifi going`() {
        rig.userActivity = { throw SecurityException("denied") }
        rig.armBoth(wifi = true, usb = true)
        rig.wifiOn = { false }
        rig.off()
        rig.advanceMin(2)
        assertEquals(12, rig.activities)
        assertEquals(3, rig.enables)
        assertTrue(ka.status().active)
        ka.disarm()
        assertEquals(1, rig.released)
    }

    @Test fun `off then on then off, the old chain falls silent and the new one runs alone`() {
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        rig.advance(25_000)
        rig.on()
        val frozen = rig.activities
        rig.advance(100_000)
        assertEquals(2, frozen)
        assertEquals(frozen, rig.activities)
        assertEquals(1, rig.wakeUps)
        rig.off()
        assertEquals(2, rig.wakeUps)
        rig.advanceMin(1)
        assertEquals(frozen + 6, rig.activities)
    }

    @Test fun `off on off with no time between, one chain per minute`() {
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        rig.on()
        rig.off()
        rig.advanceMin(1)
        assertEquals(6, rig.activities)
        assertEquals(2, rig.wakeUps)
        assertEquals(2, rig.acquireCalls)
        assertEquals(1, rig.acquireCalls - rig.released)
    }

    @Test fun `arming both off during a session is a disarm that frees the wakelock`() {
        rig.armBoth(wifi = true, usb = true)
        rig.off()
        rig.advance(15_000)
        assertTrue(rig.armBoth(wifi = false, usb = false, limitMin = 31))
        assertFalse(ka.status().active)
        assertEquals("disarmed", ka.status().lastStop)
        assertEquals(1, rig.released)
        val act = rig.activities
        rig.advanceMin(10)
        assertEquals(act, rig.activities)
    }

    @Test fun `usb switched off mid-session does not end the running chain, the next session has none`() {
        rig.armBoth(wifi = true, usb = true)
        rig.off()
        rig.armBoth(wifi = true, usb = false)
        rig.advanceMin(1)
        assertTrue(ka.status().active)
        assertEquals(6, rig.activities)
        rig.on()
        val (wake, act) = rig.wakeUps to rig.activities
        rig.off()
        rig.advanceMin(5)
        assertEquals(wake, rig.wakeUps)
        assertEquals(act, rig.activities)
        assertTrue(ka.status().active)
    }

    @Test fun `a refused limit with usb on arms nothing`() {
        assertFalse(rig.armBoth(wifi = false, usb = true, limitMin = 31))
        rig.off()
        rig.advanceMin(5)
        assertEquals(0, rig.acquireCalls)
        assertEquals(0, rig.wakeUps)
        assertFalse(ka.status().active)
    }

    @Test fun `a refused limit keeps the earlier wifi-only arm, usb stays off`() {
        assertTrue(rig.armBoth(wifi = true, usb = false, limitMin = 30))
        assertFalse(rig.armBoth(wifi = true, usb = true, limitMin = 31))
        rig.off()
        rig.advanceMin(2)
        assertEquals(28, ka.status().remainingMin)
        assertEquals(0, rig.wakeUps)
        assertEquals(0, rig.activities)
        assertTrue(ka.status().active)
    }
}
