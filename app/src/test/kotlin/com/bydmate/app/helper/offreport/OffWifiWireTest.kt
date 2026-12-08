package com.bydmate.app.helper.offreport

import android.os.Parcel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class OffWifiWireTest {

    private fun read(fill: (Parcel) -> Unit): OffWifiStatus? {
        val p = Parcel.obtain()
        try {
            fill(p)
            p.setDataPosition(0)
            return readOffWifiStatus(p)
        } finally {
            p.recycle()
        }
    }

    @Test fun `a status survives the parcel, active and idle`() {
        listOf(
            OffWifiStatus(true, 29, 12_345, ""),
            OffWifiStatus(false, 0, 0, "low_voltage"),
            OffWifiStatus(true, -1, 11_000, "x".repeat(32)),
        ).forEach { s -> assertEquals(s, read { writeOffWifiStatus(it, s) }) }
    }

    @Test fun `a stop reason over 32 characters is refused`() {
        assertNull(read { writeOffWifiStatus(it, OffWifiStatus(true, 1, 1, "x".repeat(33))) })
    }

    @Test fun `a truncated reply is refused`() {
        assertNull(read { })
        assertNull(read { it.writeInt(1); it.writeInt(5) })
        assertNull(read { it.writeInt(1); it.writeInt(5); it.writeInt(12_000) })
    }

    @Test fun `a reply with a null reason is refused`() {
        assertNull(read { it.writeInt(1); it.writeInt(5); it.writeInt(12_000); it.writeString(null) })
    }
}
