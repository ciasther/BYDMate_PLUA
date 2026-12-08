package com.bydmate.app.helper.offreport

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The daemon's 12 V read: a dead or invalid sensor is no reading, never a low one. */
class OffWifiDaemonVoltageTest {

    private val realReader = OffWiper.reader

    @After fun tearDown() {
        OffWiper.reader = realReader
    }

    private fun read(raw: Int?): Int? {
        OffWiper.reader = { _, _, _ -> raw }
        val m = OffWifiDaemon::class.java.getDeclaredMethod("readVoltageMilli").apply { isAccessible = true }
        return m.invoke(OffWifiDaemon) as Int?
    }

    @Test fun `a volts float becomes millivolts`() {
        assertEquals(12_300, read(12.3f.toRawBits()))
    }

    @Test fun `zero, negative, NaN and no answer are no reading`() {
        assertNull(read(0f.toRawBits()))
        assertNull(read((-0.5f).toRawBits()))
        assertNull(read(Float.NaN.toRawBits()))
        assertNull(read(null))
    }
}
