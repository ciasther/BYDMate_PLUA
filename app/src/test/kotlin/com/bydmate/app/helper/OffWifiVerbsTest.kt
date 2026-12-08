package com.bydmate.app.helper

import android.os.Parcel
import com.bydmate.app.helper.offreport.OffReport
import com.bydmate.app.helper.offreport.readOffWifiStatus
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** TX_OFF_WIFI_ARM and TX_OFF_WIFI_STATUS on the daemon side: a bad limit is refused with -1 and arms nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class OffWifiVerbsTest {

    private val parcels = mutableListOf<Parcel>()

    private fun parcel() = Parcel.obtain().also { parcels += it }

    private val realSchedule = OffReport.schedule

    @Before fun setUp() {
        OffReport.schedule = { _, _ -> }
    }

    @After fun tearDown() {
        arm(0, 0, 0)
        OffReport.schedule = realSchedule
        OffReport.resetForTest()
        parcels.forEach { it.recycle() }
    }

    private fun arm(enabled: Int, limit: Int, mv: Int, usb: Int? = null): Parcel {
        val data = parcel().apply {
            writeInt(enabled); writeInt(limit); writeInt(mv)
            usb?.let { writeInt(it) }
            setDataPosition(0)
        }
        val reply = parcel()
        assertTrue(handleOffWifiTransact(HelperBinderProtocol.TX_OFF_WIFI_ARM, data, reply))
        reply.setDataPosition(0)
        return reply
    }

    @Test fun `a limit outside the list is answered with minus one`() {
        listOf(-1, 1, 31, Int.MAX_VALUE).forEach { limit ->
            assertEquals("limit $limit", -1, arm(1, limit, 11_800).readInt())
        }
    }

    @Test fun `a refused arm leaves the daemon idle`() {
        arm(1, 31, 11_800)
        val reply = parcel()
        assertTrue(handleOffWifiTransact(HelperBinderProtocol.TX_OFF_WIFI_STATUS, parcel(), reply))
        reply.setDataPosition(0)
        assertEquals(0, reply.readInt())
        val status = readOffWifiStatus(reply)!!
        assertFalse(status.active)
        assertEquals(0, status.remainingMin)
    }

    @Test fun `switching it off is accepted whatever the limit field holds`() {
        assertEquals(0, arm(0, 31, 0).readInt())
    }

    @Test fun `a status reply starts with ok and ends with a readable status`() {
        val reply = parcel()
        handleOffWifiTransact(HelperBinderProtocol.TX_OFF_WIFI_STATUS, parcel(), reply)
        reply.setDataPosition(0)
        assertEquals(0, reply.readInt())
        assertTrue(readOffWifiStatus(reply) != null)
    }

    @Test fun `a fourth int is the usb flag, so usb alone makes the limit count`() {
        assertEquals(-1, arm(0, 31, 11_800, usb = 1).readInt())
        assertEquals(-1, arm(0, 31, 11_800, usb = 2).readInt())
        assertEquals(0, arm(0, 31, 11_800, usb = 0).readInt())
    }

    @Test fun `an old client with three ints means usb off and still arms wifi`() {
        assertEquals(0, arm(0, 31, 11_800).readInt())
        assertEquals(-1, arm(1, 31, 11_800).readInt())
        assertEquals(0, arm(1, 60, 11_800).readInt())
    }

    @Test fun `usb alone with a valid limit is accepted`() {
        assertEquals(0, arm(0, 60, 11_800, usb = 1).readInt())
        assertEquals(0, arm(1, 60, 11_800, usb = 1).readInt())
    }
}
