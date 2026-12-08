package com.bydmate.app.helper.offreport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The USB half of the keep-alive: which hooks each arm mode touches, and at what rhythm. */
class OffUsbKeepAliveTest {

    private val rig = OffWifiRig()
    private val ka get() = rig.ka
    private val awakeMs = OffWifiKeepAlive.AWAKE_MS
    private val wakeUpMs = OffWifiKeepAlive.AWAKE_MS * OffWifiKeepAlive.WAKE_UP_EVERY

    @Test fun `wifi only, the screen computer is never woken for two hours`() {
        assertTrue(rig.armBoth(wifi = true, usb = false))
        rig.wifiOn = { false }
        rig.off()
        rig.advanceMin(120)
        assertEquals(0, rig.wakeUps)
        assertEquals(0, rig.activities)
        assertEquals(121, rig.enables)
        assertTrue(ka.status().active)
    }

    @Test fun `usb only, wifi is never enabled and the wake-up comes once at the start`() {
        rig.armBoth(wifi = false, usb = true)
        rig.wifiOn = { false }
        rig.off()
        assertEquals(1, rig.wakeUps)
        assertEquals(0, rig.activities)
        rig.advanceMin(5)
        assertEquals(0, rig.enables)
        assertEquals(1, rig.wakeUps)
        assertEquals(1, rig.acquireCalls)
    }

    @Test fun `usb only, user activity comes every 10 seconds, six in the first minute`() {
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        rig.advance(awakeMs - 1)
        assertEquals(0, rig.activities)
        rig.advance(1)
        assertEquals(1, rig.activities)
        rig.advance(50_000)
        assertEquals(6, rig.activities)
        assertEquals(1, rig.wakeUps)
    }

    @Test fun `usb only, the wake-up repeats on the 48th call and again 480 seconds later`() {
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        rig.advance(wakeUpMs - 1)
        assertEquals(1, rig.wakeUps)
        assertEquals(47, rig.activities)
        rig.advance(1)
        assertEquals(2, rig.wakeUps)
        assertEquals(47, rig.activities)
        rig.advance(wakeUpMs)
        assertEquals(3, rig.wakeUps)
        assertEquals(94, rig.activities)
    }

    @Test fun `usb only for two hours, 16 wake-ups and 705 activity calls`() {
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        rig.advanceMin(120)
        assertEquals(16, rig.wakeUps)
        assertEquals(705, rig.activities)
    }

    @Test fun `usb only, the voltage is still read every minute`() {
        var reads = 0
        rig.voltage = { reads++; 12_000 }
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        assertEquals(1, reads)
        rig.advanceMin(5)
        assertEquals(6, reads)
    }

    @Test fun `usb only, two low readings in a row end the session and stop the chain`() {
        rig.feed(11_000, 11_000)
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        rig.advance(59_999)
        assertTrue(ka.status().active)
        rig.advance(1)
        assertFalse(ka.status().active)
        assertEquals("low_voltage", ka.status().lastStop)
        assertEquals(1, rig.released)
        assertSilentAfterStop()
    }

    @Test fun `usb only, a low reading followed by a good one does not end the session`() {
        rig.feed(11_000, 12_000, 11_000, 12_000)
        rig.armBoth(wifi = false, usb = true)
        rig.off()
        rig.advanceMin(3)
        assertTrue(ka.status().active)
    }

    @Test fun `every stop reason silences both hooks even with tasks still queued`() {
        val stops = mapOf<String, (OffWifiRig) -> Unit>(
            "power_on" to { it.on() },
            "disarmed" to { it.ka.disarm() },
            "limit" to { it.advanceMin(32) },
            "low_voltage" to { it.feed(11_000, 11_000); it.advanceMin(2) },
        )
        stops.forEach { (reason, stop) ->
            val r = OffWifiRig()
            r.armBoth(wifi = true, usb = true, limitMin = 30)
            r.off()
            r.advance(25_000)
            stop(r)
            assertEquals(reason, reason, r.ka.status().lastStop)
            assertEquals(reason, 1, r.released)
            val (wake, act) = r.wakeUps to r.activities
            r.advanceMin(60)
            assertEquals(reason, wake, r.wakeUps)
            assertEquals(reason, act, r.activities)
        }
    }

    @Test fun `both armed, one session with one wakelock and both chains running`() {
        rig.armBoth(wifi = true, usb = true)
        rig.wifiOn = { false }
        rig.off()
        rig.off()
        rig.advanceMin(5)
        assertEquals(1, rig.acquireCalls)
        assertEquals(6, rig.enables)
        assertEquals(1, rig.wakeUps)
        assertEquals(30, rig.activities)
        rig.ka.disarm()
        assertEquals(1, rig.released)
    }

    private fun assertSilentAfterStop() {
        val (wake, act) = rig.wakeUps to rig.activities
        rig.advanceMin(30)
        assertEquals(wake, rig.wakeUps)
        assertEquals(act, rig.activities)
    }
}
