package com.bydmate.app.ui.welcome

import android.content.ClipboardManager
import android.content.Context
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.theme.BYDMateTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class WelcomeCopyCommandTest {

    private val command = "打开应用com.bydmate.app"
    private val clipboard get() =
        RuntimeEnvironment.getApplication().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    @Test fun `a touch copies the start command and says so`() {
        val hints = mapOf("pl" to ("Dotknij, aby skopiować" to "Skopiowano!"), "uk" to ("Торкніться, щоб скопіювати" to "Скопійовано!"))
        for ((lang, hint) in hints) {
            val (before, after) = hint
            clipboard.clearPrimaryClip()
            val model = mockk<WelcomeViewModel>(relaxed = true)
            every { model.uiState } returns MutableStateFlow(WelcomeUiState(step = 4, language = lang))
            showScreen(lang, WindowSize.HALF, { BYDMateTheme { WelcomeScreen(model) {} } }) { screen ->
                assertTrue("${screen.texts()}", before in screen.texts() && after !in screen.texts())
                assertEquals("nothing is copied unasked", null, clipboard.primaryClip)
                screen.tap(before)
                assertEquals(command, clipboard.primaryClip?.getItemAt(0)?.text.toString())
                assertTrue("${screen.texts()}", after in screen.texts() && before !in screen.texts() && command in screen.texts())
            }
        }
    }
}
