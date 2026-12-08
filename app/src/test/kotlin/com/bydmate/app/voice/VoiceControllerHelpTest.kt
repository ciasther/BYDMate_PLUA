package com.bydmate.app.voice

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.bydmate.app.ui.navigation.ExternalRoute
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VoiceControllerHelpTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    @Test fun `what can I say opens the help route and says so`() {
        val sent = mutableListOf<Intent>()
        val ctx = mockk<Context>(relaxed = true) { every { startActivity(capture(sent)) } returns Unit }
        val r = LocalVoiceRig(VoiceLanguage.PL, ctx = ctx).also { rigs += it; it.start() }
        r.say("co mogę powiedzieć")

        assertEquals(1, sent.size)
        assertEquals(ExternalRoute.VOICE_HELP, ExternalRoute.routeFrom(sent.single()))
        assertTrue(r.actions.isEmpty())
        assertTrue(r.spoken.any { it.first == VoiceRefusalText.openingHelp(VoiceLanguage.PL) })
        assertEquals(VoiceJournalEntry.Outcome.OK, r.journal.entries.value.single().outcome)
    }

    @Test fun `Ukrainian help opens the same route and answers in Ukrainian`() {
        val sent = slot<Intent>()
        val ctx = mockk<Context>(relaxed = true) { every { startActivity(capture(sent)) } returns Unit }
        val r = LocalVoiceRig(VoiceLanguage.UK, ctx = ctx).also { rigs += it; it.start() }
        r.say("що я можу сказати")

        assertEquals(ExternalRoute.VOICE_HELP, ExternalRoute.routeFrom(sent.captured))
        assertTrue(r.spoken.any { it.first == VoiceRefusalText.openingHelp(VoiceLanguage.UK) })
    }

    @Test fun `a screen that cannot be opened is a blocked outcome and never claims success`() {
        val ctx = mockk<Context>(relaxed = true) { every { startActivity(any()) } throws ActivityNotFoundException("no") }
        val r = LocalVoiceRig(VoiceLanguage.PL, ctx = ctx).also { rigs += it; it.start() }
        r.say("pomoc")

        assertEquals(VoiceJournalEntry.Outcome.BLOCKED, r.journal.entries.value.single().outcome)
        assertTrue(r.spoken.none { it.first == VoiceRefusalText.openingHelp(VoiceLanguage.PL) })
    }
}
