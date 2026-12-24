package com.bydmate.app.ui.debug

import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.theme.BYDMateTheme
import com.bydmate.app.voice.VoiceJournalEntry
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class VoiceJournalScreenTest {

    private val line = JournalRow(
        VoiceJournalEntry(
            transcript = "zamknij okna", route = VoiceJournalEntry.Route.NLU, detail = "", outcome = VoiceJournalEntry.Outcome.OK,
        ),
        canLearn = false,
    )
    private val rows = MutableStateFlow(listOf(line))
    private val model = mockk<VoiceJournalViewModel>(relaxed = true) {
        every { rows } returns this@VoiceJournalScreenTest.rows
        every { aliases } returns MutableStateFlow(emptyList())
        every { learn } returns MutableStateFlow(null)
        every { saved } returns MutableStateFlow(false)
        every { clear() } answers { this@VoiceJournalScreenTest.rows.value = emptyList() }
    }

    @Test fun `clearing is offered only while there is something to clear`() {
        showScreen("pl", WindowSize.HALF, { BYDMateTheme { VoiceJournalScreen({}, model) } }) { screen ->
            assertEquals(1, screen.texts().count { it == "Wyczyść" })
            screen.tap("Wyczyść")
            verify(exactly = 1) { model.clear() }
            assertTrue("${screen.texts()}", "Wyczyść" !in screen.texts())
            assertTrue("${screen.texts()}", screen.texts().none { "zamknij okna" in it })
            rows.value = listOf(line)
            screen.settle()
            assertTrue("${screen.texts()}", "Wyczyść" in screen.texts())
        }
    }
}
