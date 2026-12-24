package com.bydmate.app.data.automation

import org.junit.Assert.assertEquals
import org.junit.Test

class ResolveVolumeOpTest {
    @Test fun `absolute level clamps to max`() {
        assertEquals(ActionDispatcher.VolumeOp.SetTo(15), ActionDispatcher.resolveVolumeOp("20", 7, 15))
        assertEquals(ActionDispatcher.VolumeOp.SetTo(10), ActionDispatcher.resolveVolumeOp("10", 7, 15))
    }
    @Test fun `relative steps from current and clamps`() {
        assertEquals(ActionDispatcher.VolumeOp.SetTo(8), ActionDispatcher.resolveVolumeOp("+1", 7, 15))
        assertEquals(ActionDispatcher.VolumeOp.SetTo(6), ActionDispatcher.resolveVolumeOp("-1", 7, 15))
        assertEquals(ActionDispatcher.VolumeOp.SetTo(15), ActionDispatcher.resolveVolumeOp("+9", 14, 15))
        assertEquals(ActionDispatcher.VolumeOp.SetTo(0), ActionDispatcher.resolveVolumeOp("-9", 2, 15))
    }
    @Test fun `mute and unmute`() {
        assertEquals(ActionDispatcher.VolumeOp.Mute, ActionDispatcher.resolveVolumeOp("mute", 7, 15))
        assertEquals(ActionDispatcher.VolumeOp.Unmute, ActionDispatcher.resolveVolumeOp("unmute", 7, 15))
    }
    @Test fun `zero is a level and a negative max degrades to zero`() {
        assertEquals(ActionDispatcher.VolumeOp.SetTo(0), ActionDispatcher.resolveVolumeOp("0", 7, 15))
        assertEquals(ActionDispatcher.VolumeOp.SetTo(0), ActionDispatcher.resolveVolumeOp("5", 7, -1))
    }
    @Test fun `garbage is invalid`() {
        assertEquals(ActionDispatcher.VolumeOp.Invalid, ActionDispatcher.resolveVolumeOp("loud", 7, 15))
    }

    @Test fun `percent is a share of the scale, rounded`() {
        fun level(payload: String, max: Int) = ActionDispatcher.resolveVolumeOp(payload, 7, max)
        assertEquals(ActionDispatcher.VolumeOp.SetTo(20), level("50%", 39))   // 19.5
        assertEquals(ActionDispatcher.VolumeOp.SetTo(4), level("25%", 15))    // 3.75
        assertEquals(ActionDispatcher.VolumeOp.SetTo(39), level("100%", 39))
        assertEquals("a bare number stays a level", ActionDispatcher.VolumeOp.SetTo(39), level("50", 39))
    }
    @Test fun `zero percent is silent, anything above keeps at least one step`() {
        assertEquals(ActionDispatcher.VolumeOp.SetTo(0), ActionDispatcher.resolveVolumeOp("0%", 7, 39))
        assertEquals(ActionDispatcher.VolumeOp.SetTo(1), ActionDispatcher.resolveVolumeOp("1%", 7, 39))
        assertEquals("no scale", ActionDispatcher.VolumeOp.SetTo(0), ActionDispatcher.resolveVolumeOp("50%", 7, 0))
    }
    @Test fun `percent outside 0 to 100, signed or without a number is invalid`() {
        for (payload in listOf("101%", "-5%", "+5%", "%", "abc%", "5.5%", "50%%")) {
            assertEquals(payload, ActionDispatcher.VolumeOp.Invalid, ActionDispatcher.resolveVolumeOp(payload, 7, 39))
        }
    }
}
