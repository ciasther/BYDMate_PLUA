package com.bydmate.app.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #188: with the split feature off only SPLIT is refused, so the user always has a way out of it. */
class LeftTapModeChipTest {
    @Test
    fun `APP selection always accepted`() {
        assertTrue(leftTapModeSelectable(idx = 0, splitFeatureEnabled = true))
        assertTrue(leftTapModeSelectable(idx = 0, splitFeatureEnabled = false))
    }

    @Test
    fun `SPLIT selection accepted only when split feature is on`() {
        assertTrue(leftTapModeSelectable(idx = 1, splitFeatureEnabled = true))
        assertFalse(leftTapModeSelectable(idx = 1, splitFeatureEnabled = false))
    }

    @Test
    fun `TALK selection always accepted`() {
        assertTrue(leftTapModeSelectable(idx = 2, splitFeatureEnabled = true))
        assertTrue(leftTapModeSelectable(idx = 2, splitFeatureEnabled = false))
    }
}
