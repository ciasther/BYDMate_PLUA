package com.bydmate.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

class ThemeColorsTest {

    /** WCAG 2: relative luminance of the lighter over the darker, each plus 0.05. */
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private fun assertReadable(what: String, text: Color, background: Color) {
        val ratio = contrast(text, background)
        assertTrue("$what: contrast $ratio", ratio >= 4.5f)
    }

    private object NoNodes : AbstractApplier<Unit>(Unit) {
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
        override fun remove(index: Int, count: Int) = Unit
    }

    /** The scheme a component inside the app's theme gets. */
    private fun appScheme(): ColorScheme {
        lateinit var scheme: ColorScheme
        val composition = Composition(NoNodes, Recomposer(EmptyCoroutineContext))
        composition.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                BYDMateTheme { scheme = MaterialTheme.colorScheme }
            }
        }
        composition.dispose()
        return scheme
    }

    @Test fun `the contrast formula gives the known extremes`() {
        assertEquals(21f, contrast(Color.White, Color.Black), 0.01f)
        assertEquals(1f, contrast(Color.White, Color.White), 0.01f)
    }

    @Test fun `every text colour reads on every card and on the screen`() {
        val texts = mapOf("primary" to TextPrimary, "secondary" to TextSecondary, "muted" to TextMuted)
        val grounds = mapOf("card" to CardSurface, "elevated card" to CardSurfaceElevated, "screen" to NavyDark)
        for ((text, color) in texts) for ((ground, background) in grounds) {
            assertReadable("$text on $ground", color, background)
        }
    }

    @Test fun `the label of a green or blue button reads`() {
        val scheme = appScheme()
        assertReadable("speak", NavyDark, AccentGreen)
        assertReadable("welcome", NavyDark, AccentBlue)
        assertReadable("a plain Material button", scheme.onPrimary, scheme.primary)
    }

    @Test fun `chips, dialogs and fields never fall back to the Material purple and grey`() {
        val roles = mapOf<String, (ColorScheme) -> Color>(
            "primary" to { it.primary },
            "secondaryContainer" to { it.secondaryContainer },
            "onSecondaryContainer" to { it.onSecondaryContainer },
            "tertiary" to { it.tertiary },
            "surface" to { it.surface },
            "onSurface" to { it.onSurface },
            "surfaceVariant" to { it.surfaceVariant },
            "onSurfaceVariant" to { it.onSurfaceVariant },
            "surfaceContainerLow" to { it.surfaceContainerLow },
            "surfaceContainer" to { it.surfaceContainer },
            "surfaceContainerHigh" to { it.surfaceContainerHigh },
            "surfaceContainerHighest" to { it.surfaceContainerHighest },
            "surfaceTint" to { it.surfaceTint },
            "outline" to { it.outline },
            "outlineVariant" to { it.outlineVariant },
            "error" to { it.error },
        )
        val app = appScheme()
        val material = darkColorScheme()
        for ((name, role) in roles) assertNotEquals(name, role(material), role(app))
    }

    @Test fun `text of a selected chip, a dialog and a field reads`() {
        val scheme = appScheme()
        assertReadable("selected chip", scheme.onSecondaryContainer, scheme.secondaryContainer)
        assertReadable("dialog title", scheme.onSurface, scheme.surfaceContainerHigh)
        assertReadable("dialog text", scheme.onSurfaceVariant, scheme.surfaceContainerHigh)
        assertReadable("field label", scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
    }
}
