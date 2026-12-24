package com.bydmate.app.ui.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetTalkLayoutTest {

    @Test fun `the microphone keeps a 76 dp touch target until the panel's height stops it`() {
        assertEquals(76, WidgetTalkLayout.micDp(1f))
        assertEquals("a bigger widget does not shrink it", 76, WidgetTalkLayout.micDp(1.5f))
        assertEquals(95, WidgetTalkLayout.micDp(0.8f))
        assertEquals(WidgetButtonLayout.PANEL_HEIGHT_DP, WidgetTalkLayout.micDp(0.5f))
        for (scale in listOf(0.75f, 0.8f, 0.9f, 1f, 1.3f)) {
            assertTrue("$scale", WidgetTalkLayout.micDp(scale) * scale >= 76f)
        }
    }

    @Test fun `without the microphone the widget keeps its old width`() {
        assertEquals(WidgetButtonLayout.PANEL_WIDTH_DP, WidgetTalkLayout.widthDp(1f, withMic = false))
        assertEquals(WidgetButtonLayout.PANEL_WIDTH_DP + 8 + 76, WidgetTalkLayout.widthDp(1f, withMic = true))
    }

    @Test fun `tap zones are counted on the panel alone`() {
        for (scale in listOf(0.7f, 1f, 1.5f)) {
            val density = 1.5f * scale
            val panelPx = (WidgetButtonLayout.PANEL_WIDTH_DP * density).toInt()
            val viewPx = (WidgetTalkLayout.widthDp(scale, withMic = true) * density).toInt()
            assertEquals("$scale", panelPx.toFloat(), WidgetTalkLayout.panelWidthPx(viewPx, scale, withMic = true).toFloat(), 1f)
        }
        assertEquals(390, WidgetTalkLayout.panelWidthPx(390, 1f, withMic = false))
    }
}
