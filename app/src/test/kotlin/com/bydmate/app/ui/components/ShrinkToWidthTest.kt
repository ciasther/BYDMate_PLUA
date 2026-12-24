package com.bydmate.app.ui.components

import androidx.compose.ui.unit.Constraints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShrinkToWidthTest {

    @Test fun `a text that fits, or has no limit, keeps its size`() {
        assertEquals(1f, shrinkScale(80, 200), 0f)
        assertEquals("exactly", 1f, shrinkScale(200, 200), 0f)
        assertEquals(1f, shrinkScale(5000, Constraints.Infinity), 0f)
        assertEquals("nothing to draw", 1f, shrinkScale(0, 0), 0f)
    }

    @Test fun `a text too wide shrinks just enough, never grows`() {
        assertEquals(0.5f, shrinkScale(200, 100), 0f)
        for (width in 1..400 step 7) for (available in 0..400 step 9) {
            val scale = shrinkScale(width, available)
            assertTrue("$width in $available: $scale", scale <= 1f && width * scale <= available + 0.01f)
        }
    }
}
