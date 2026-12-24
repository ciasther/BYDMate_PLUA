package com.bydmate.app.ui.overlay

import android.content.Context
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.unit.dp
import com.bydmate.app.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** The card window when the screen of the car turns: it fits the screen of now and keeps the driver's place. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "pl-w1280dp-h720dp-land-hdpi")
class OverlayWindowTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("voice", Context.MODE_PRIVATE)
    private val frames = Frames()

    @Before fun noPlaceYet() {
        prefs.edit().clear().commit()
    }

    @After fun stopFrames() = frames.stop()

    private fun px(dp: Int) = (dp * 1.5f).toInt()

    /** Opens the window as the app does; the result tells what the system was last asked for. */
    @OptIn(InternalComposeUiApi::class)
    private fun open(check: (Window) -> Unit) {
        WindowRecomposerPolicy.withFactory({ frames.recomposer }) {
            val handle = OverlayWindow(app) { _, _ -> Box(Modifier.height(200.dp)) }.attach()
            try {
                frames.play(10)
                check(Window())
            } finally {
                handle.destroy()
                frames.play(2)
            }
        }
    }

    private inner class Window {
        private val global = ReflectionHelpers.callStaticMethod<Any>(Class.forName("android.view.WindowManagerGlobal"), "getInstance")
        private val view = ReflectionHelpers.getField<List<View>>(global, "mViews").last()
        private val root = ReflectionHelpers.getField<List<Any>>(global, "mRoots").last()
        val params: WindowManager.LayoutParams get() = ReflectionHelpers.getField(root, "mWindowAttributes")

        fun turn(qualifiers: String) {
            RuntimeEnvironment.setQualifiers(qualifiers)
            view.dispatchConfigurationChanged(app.resources.configuration)
            frames.play(10)
        }
    }

    @Test fun `a turned screen narrows the card, the driver's place stays saved and the card comes back to it`() {
        prefs.edit().putInt("orb_x_abs", px(500)).putInt("orb_y", px(300)).commit()
        open { window ->
            val before = Triple(window.params.width, window.params.x, window.params.y)
            assertEquals(Triple(px(760), px(500), px(300)), before)

            window.turn("pl-w720dp-h1280dp-port-hdpi")
            val turned = window.params
            assertEquals(px(720 - 2 * 16), turned.width)
            assertTrue("x ${turned.x}", turned.x >= 0 && turned.x + turned.width <= px(720))
            assertEquals("the height still has room for it", px(300), turned.y)
            assertEquals(px(500) to px(300), prefs.getInt("orb_x_abs", -1) to prefs.getInt("orb_y", -1))

            window.turn("pl-w1280dp-h720dp-land-hdpi")
            assertEquals(before, Triple(window.params.width, window.params.x, window.params.y))
        }
    }

    @Test fun `a card never moved stays in the middle of either screen and saves no place`() {
        open { window ->
            assertEquals((px(1280) - px(760)) / 2, window.params.x)
            window.turn("pl-w720dp-h1280dp-port-hdpi")
            assertEquals(px(16), window.params.x)
            window.turn("pl-w1280dp-h720dp-land-hdpi")
            assertEquals((px(1280) - px(760)) / 2, window.params.x)
        }
        assertTrue(prefs.all.isEmpty())
    }
}
