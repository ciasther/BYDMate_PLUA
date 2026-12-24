package com.bydmate.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.bydmate.app.data.autoservice.AdbVerdict
import com.bydmate.app.ui.ShownScreen
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.theme.BYDMateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The dialogs of the main screen: nearly the whole split window, a part of the full one, buttons a driver can hit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class CardDialogTest {

    /** The card is wider than its full-width text by the 16 dp inner padding on both sides. */
    private fun cardWidth(size: WindowSize): Float = showScreen("pl", size, {
        BYDMateTheme {
            CardDetailDialog(borderColor = Color.Green, onDismiss = {}) { Text("treść", Modifier.fillMaxWidth()) }
        }
    }) { it.withText("treść").size.width / WindowSize.PX_PER_DP + 32 }

    @Test fun `in half of the screen the card takes at least nine tenths of the width`() {
        val width = cardWidth(WindowSize.HALF)
        assertTrue("$width dp of 640", width >= 0.9f * 640 && width <= 640 - 22 - 16)
    }

    @Test fun `in a third of the screen the card stays inside the window`() {
        val width = cardWidth(WindowSize.THIRD)
        val pixel = 1 / WindowSize.PX_PER_DP
        assertTrue("$width dp of 427", width >= 0.9f * 427 && width <= 427 - 22 - 16 + pixel)
    }

    @Test fun `on the full screen the card takes two fifths of the room beside its margins, as before`() {
        assertEquals((1280 - 22 - 16) * 0.4f, cardWidth(WindowSize.FULL), 1f)
    }

    private fun ShownScreen.buttons(): List<SemanticsNode> = nodes().filter {
        SemanticsActions.OnClick in it.config && it.config.getOrNull(SemanticsProperties.Role) != null
    }

    @Test fun `the buttons of the ADB dialog are at least 56 dp high in every window`() {
        for (size in listOf(WindowSize.FULL, WindowSize.HALF, WindowSize.THIRD)) {
            for (verdict in listOf(AdbVerdict.NOT_ENABLED, AdbVerdict.OFF_AFTER_REBOOT, AdbVerdict.NO_ACCESS, AdbVerdict.HELPER_DOWN)) {
                val heights = showScreen("uk", size, {
                    BYDMateTheme {
                        AdbVerdictDialog(
                            verdict, restoreEnabled = false, restoreSupported = true,
                            onCheck = {}, onEnableRestore = {}, onOpenDiagnostics = {}, onDismiss = {},
                        )
                    }
                }) { screen -> screen.buttons().map { it.size.height / WindowSize.PX_PER_DP } }
                assertTrue("$size $verdict: $heights", heights.size == 2 && heights.all { it >= 56f })
            }
        }
    }
}
