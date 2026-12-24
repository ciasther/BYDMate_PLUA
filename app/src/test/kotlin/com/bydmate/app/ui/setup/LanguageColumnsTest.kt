package com.bydmate.app.ui.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageColumnsTest {

    @Test fun `as many columns as the names fit in, three at most`() {
        assertEquals(3, languageColumns(972f, 1f))
        assertEquals(2, languageColumns(592f, 1f))
        assertEquals("larger text needs wider cells", 2, languageColumns(972f, 1.3f))
        assertEquals("smaller text does not narrow them", 3, languageColumns(972f, 0.85f))
        assertEquals(3, languageColumns(3000f, 1f))
    }

    @Test fun `never fewer than one column`() {
        for (width in listOf(0f, 1f, 120f, 280f)) for (scale in listOf(0.85f, 1f, 2f)) {
            assertTrue("$width at $scale", languageColumns(width, scale) >= 1)
        }
        assertEquals(1, languageColumns(120f, 1f))
    }
}
