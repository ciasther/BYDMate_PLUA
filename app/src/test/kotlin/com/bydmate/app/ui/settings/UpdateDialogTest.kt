package com.bydmate.app.ui.settings

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.font.FontWeight
import com.bydmate.app.R
import com.bydmate.app.ui.ShownScreen
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.textFault
import com.bydmate.app.ui.theme.BYDMateTheme
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The update dialog: however long the notes or the error are, its buttons stay on the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class UpdateDialogTest {

    private companion object {
        const val INSTALL = "Pobierz i zainstaluj"
        const val CLOSE = "Zamknij"
        const val BACKUP = "Zrób kopię"
        const val RETRY = "Spróbuj ponownie"
    }

    private val notes = (1..40).joinToString("\n") { "- zmiana numer $it, opisana jednym zwykłym zdaniem" }

    private fun everyWindow(state: UpdateState, backup: Boolean = false, check: (String, WindowSize, ShownScreen) -> Unit) {
        for (size in listOf(WindowSize.THIRD, WindowSize.HALF, WindowSize.FULL)) for (scale in listOf(1f, 1.3f)) {
            showScreen("pl", size, {
                BYDMateTheme(scale) {
                    UpdateDialog("3.0.1", state, onCheck = {}, onDismiss = {}, onBackup = if (backup) ({}) else null)
                }
            }) { screen -> check("${size.width} dp, text $scale, backup $backup", size, screen) }
        }
    }

    private fun onScreen(node: SemanticsNode, size: WindowSize): Boolean {
        val (x, y) = node.positionInRoot.x to node.positionInRoot.y
        return x >= 0 && y >= 0 && x + node.size.width <= size.widthPx && y + node.size.height <= size.heightPx
    }

    private fun checkButton(case: String, label: String, size: WindowSize, screen: ShownScreen) {
        val text = screen.withText(label)
        val button = generateSequence(text) { it.parent }.first { SemanticsActions.OnClick in it.config }
        val height = button.size.height / WindowSize.PX_PER_DP
        assertTrue("$case: $label is $height dp high", height >= 56f)
        assertTrue("$case: $label at ${button.positionInRoot} of ${button.size}", onScreen(button, size))
        assertEquals("$case: $label", null, textFault(screen.layoutOf(text)))
    }

    @Test fun `long notes never push the buttons off the screen, with the backup and without it`() {
        val state = UpdateState.Available("3.1.0", notes)
        for (backup in listOf(false, true)) everyWindow(state, backup) { case, size, screen ->
            val labels = listOf(INSTALL, CLOSE) + if (backup) listOf(BACKUP) else emptyList()
            for (label in labels) checkButton(case, label, size, screen)
            assertEquals(case, backup, BACKUP in screen.texts())
        }
    }

    @Test fun `a long error leaves the retry button on the screen`() {
        everyWindow(UpdateState.Error("java.net.UnknownHostException ".repeat(60))) { case, size, screen ->
            for (label in listOf(RETRY, CLOSE)) checkButton(case, label, size, screen)
        }
    }

    @Test fun `the progress of the download is seen without scrolling`() {
        everyWindow(UpdateState.Downloading("3.1.0", "Pobrano 45%")) { case, size, screen ->
            val bar = screen.nodes().single { SemanticsProperties.ProgressBarRangeInfo in it.config }
            for (node in listOf(screen.withText("Pobrano 45%"), bar)) {
                assertTrue("$case: ${node.positionInRoot} of ${node.size}", node.size.height > 0 && onScreen(node, size))
                val scrolling = generateSequence(node) { it.parent }.any { SemanticsProperties.VerticalScrollAxisRange in it.config }
                assertTrue("$case: inside a scrolled part", !scrolling)
            }
            checkButton(case, CLOSE, size, screen)
        }
    }

    @Test fun `the bar shows the percent of the text, and only movement when there is none`() {
        val shown = mapOf("Pobieranie: 0%" to 0f, "Pobieranie: 45%" to 0.45f, "Pobieranie: 100%" to 1f, "Instalowanie…" to null)
        for ((text, fraction) in shown) everyWindow(UpdateState.Downloading("3.1.0", text)) { case, _, screen ->
            val bar = screen.nodes().single { SemanticsProperties.ProgressBarRangeInfo in it.config }
            val info = bar.config[SemanticsProperties.ProgressBarRangeInfo]
            assertEquals("$case: $text", fraction, info.current.takeIf { info != ProgressBarRangeInfo.Indeterminate })
        }
    }

    // --- the percent and the error ---

    @Test fun `the percent is read from the progress text`() {
        val read = mapOf(
            "Pobieranie: 0%" to 0, "Pobieranie: 45%" to 45, "Завантаження: 7 %" to 7, "100%" to 100, "250%" to 100,
            "" to null, "Pobieranie wstrzymane" to null, "Pobrano 12 MB" to null, "%" to null,
        )
        assertEquals(read, read.mapValues { (text, _) -> progressPercent(text) })
    }

    @Test fun `no network is told apart from every other cause`() {
        val other = R.string.update_download_failed
        val offline = listOf(UnknownHostException("api.github.com"), ConnectException("refused"), SocketTimeoutException("timeout"))
        for (error in offline) for (shown in listOf(error, IOException("wrapped", error), IllegalStateException(IOException(error)))) {
            assertEquals("$shown", R.string.plua_service_update_no_internet, updateErrorRes(shown, other))
        }
        for (error in listOf(IOException("disk full"), IllegalStateException("HTTP 500"), Exception(), IOException("a", IOException("b")))) {
            assertEquals("$error", other, updateErrorRes(error, other))
        }
    }

    @Test fun `causes that go round in a circle do not hang the dialog`() {
        val first = IOException("first")
        first.initCause(IOException("second", first))
        assertEquals(R.string.update_download_failed, updateErrorRes(first, R.string.update_download_failed))
    }

    // --- the notes themselves ---

    @Test fun `headings of every level are bold and lose their marks`() {
        for (level in 1..6) {
            val text = releaseNotesText("wstęp\n${"#".repeat(level)} Nowości\n- jedna")
            assertEquals("wstęp\nNowości\n- jedna", text.text)
            val bold = text.spanStyles.single()
            assertEquals(FontWeight.Bold, bold.item.fontWeight)
            assertEquals("Nowości", text.text.substring(bold.start, bold.end))
        }
    }

    @Test fun `ordinary lines stay as they are`() {
        for (line in listOf("- jedna zmiana", "#123 naprawione", "naprawia #123", "a # b", "####### siedem", "", "**ważne**")) {
            val text = releaseNotesText("początek\n$line\nkoniec")
            assertEquals("początek\n$line\nkoniec", text.text)
            assertTrue(line, text.spanStyles.isEmpty())
        }
    }
}
