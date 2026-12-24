package com.bydmate.app.ui.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.theme.BYDMateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The names under the icons of the bottom bar: one size for all, smaller in a narrow window, gone only when none fits. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class NavLabelSizeTest {

    /** The sizes the bar may use, the largest first. */
    private val sizes: List<TextUnit> = Class.forName("com.bydmate.app.ui.navigation.NavLabelSizeKt")
        .getDeclaredField("LABEL_SP").apply { isAccessible = true }.get(null)
        .let { list -> (list as List<*>).map { it as TextUnit } }

    /** The chosen size and the width in dp of the longest label at it (at the smallest size when no label is shown). */
    private class Bar(val size: TextUnit?, val longest: Float, val tab: Float)

    private fun bar(lang: String, width: Int, textScale: Float = 1f): Bar {
        lateinit var bar: Bar
        showScreen(lang, WindowSize(width), {
            BYDMateTheme(textScale) {
                val labels = Screen.entries.map { stringResource(it.labelRes) }
                val size = rememberNavLabelSize(labels)
                val style = MaterialTheme.typography.labelLarge.copy(fontSize = size ?: sizes.last())
                val measurer = rememberTextMeasurer()
                val px = labels.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
                bar = Bar(size, px / LocalDensity.current.density, (width - 8f * (labels.size - 1)) / labels.size)
            }
        }) {}
        return bar
    }

    @Test fun `the full screen shows every name at the usual size`() {
        assertEquals(14.sp, sizes.first())
        for (lang in listOf("pl", "uk")) assertEquals(lang, sizes.first(), bar(lang, 1280).size)
    }

    @Test fun `the narrower the window the smaller the names, and the icons stay alone only when none fits`() {
        for (lang in listOf("pl", "uk")) {
            val bars = (1280 downTo 240 step 20).map { it to bar(lang, it) }
            for ((width, bar) in bars) {
                val case = "$lang $width dp: ${bar.size}, longest ${bar.longest} dp in a tab of ${bar.tab} dp"
                if (bar.size == null) assertTrue(case, bar.longest > bar.tab) else assertTrue(case, bar.longest <= bar.tab + 0.01f)
            }
            val used = bars.map { it.second.size }
            assertEquals("$lang: from the largest to none, never back", sizes + null, used.distinct())
        }
    }

    @Test fun `half of the screen still has names`() {
        for (lang in listOf("pl", "uk")) assertNotNull(lang, bar(lang, WindowSize.HALF.width).size)
    }

    @Test fun `a larger text of the app counts too`() {
        for (lang in listOf("pl", "uk")) {
            val width = (1280 downTo 240 step 20).last { bar(lang, it).size == sizes.last() }
            assertNull(lang, bar(lang, width, textScale = 1.3f).size)
        }
    }
}
