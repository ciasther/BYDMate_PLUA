package com.bydmate.app.voice

import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Unsupported features, the once-per-ten-minutes hint, dispatch failures without a reason and taught aliases. */
class VoiceControllerPluaQolTest {

    private val rigs = CopyOnWriteArrayList<LocalVoiceRig>()
    private val tenMin = 10 * 60 * 1000L

    @After fun closeSessions() {
        rigs.forEach { runCatching { it.stop() } }
        rigs.clear()
    }

    private fun started(lang: VoiceLanguage, echo: SelfEchoFilter = SelfEchoFilter()) =
        LocalVoiceRig(lang, echoFilter = echo).also { rigs += it; it.start() }

    private fun LocalVoiceRig.aliases(json: String): MutableMap<String, String> {
        val data = hashMapOf(VoiceAliasStore.KEY to json)
        val settings = mockk<SettingsRepository> {
            coEvery { getString(any(), any()) } answers { data[firstArg()] ?: secondArg() }
            every { observeString(any()) } returns MutableStateFlow(null)
        }
        val resolver = mockk<VoiceAutomationResolver>()
        coEvery { resolver.match(any()) } returns null
        controller.injectAliasStore(VoiceAliasStore(settings, resolver))
        return data
    }

    // --- unsupported ---

    @Test fun `an unsupported feature in Polish dispatches nothing and says what the app cannot do`() {
        val r = started(VoiceLanguage.PL)
        r.say("włącz światła drogowe")

        assertTrue(r.actions.isEmpty())
        r.assertNoAgent()
        assertTrue(r.spoken.joinToString { it.first }, r.spoken.any { it.first == VoiceUnsupported.message("high_beam", VoiceLanguage.PL) })
        val e = r.journal.entries.value.single()
        assertEquals("unsupported:high_beam", e.refusal)
        assertEquals(VoiceJournalEntry.Route.REFUSED, e.route)
        assertEquals(VoiceJournalEntry.Outcome.BLOCKED, e.outcome)
    }

    @Test fun `an unsupported feature in Ukrainian answers in Ukrainian`() {
        val r = started(VoiceLanguage.UK)
        r.say("увімкни дальнє світло")

        assertTrue(r.actions.isEmpty())
        assertTrue(r.spoken.any { it.first == VoiceUnsupported.message("high_beam", VoiceLanguage.UK) })
        assertEquals("unsupported:high_beam", r.journal.entries.value.single().refusal)
    }

    @Test fun `every unsupported feature is refused with its own code and nothing reaches the dispatcher`() {
        val r = started(VoiceLanguage.PL)
        val phrases = mapOf(
            "włącz światła mijania" to "low_beam", "włącz światła przeciwmgielne" to "fog_light",
            "zmień kolor ambientu" to "ambient_color", "włącz klimatyzację dwustrefową" to "dual_zone",
            "włącz automatyczne światła dzienne" to "drl_auto",
        )
        for ((text, id) in phrases) r.say(text)
        assertTrue(r.actions.isEmpty())
        assertEquals(phrases.values.map { "unsupported:$it" }, r.journal.entries.value.reversed().map { it.refusal })
    }

    @Test fun `a one letter typo of an unsupported phrase never runs as a different command`() {
        val r = started(VoiceLanguage.PL)
        r.say("włącz światła drogowee")
        assertTrue(r.actions.isEmpty())
    }

    // --- hint ---

    @Test fun `the hint follows the first not-understood answer only, until ten minutes pass`() {
        val r = started(VoiceLanguage.PL)
        val hint = VoiceRefusalText.hint(VoiceLanguage.PL)
        val plain = VoiceLanguage.PL.notUnderstood

        r.say("blablabla xyz qqq")
        assertTrue(r.spoken.last().first, r.spoken.last().first == "$plain. $hint")
        r.say("blablabla xyz qqq")
        assertEquals(plain, r.spoken.last().first)

        r.now.addAndGet(tenMin - 1_000)
        r.say("blablabla xyz qqq")
        assertEquals("before the border", plain, r.spoken.last().first)

        r.now.addAndGet(2_000)
        r.say("blablabla xyz qqq")
        assertEquals("after the border", "$plain. $hint", r.spoken.last().first)
    }

    @Test fun `a refusal that is not a misunderstanding never uses up the hint`() {
        val r = started(VoiceLanguage.PL)
        r.say("włącz światła drogowe")
        r.say("blablabla xyz qqq")
        assertEquals("${VoiceLanguage.PL.notUnderstood}. ${VoiceRefusalText.hint(VoiceLanguage.PL)}", r.spoken.last().first)
    }

    @Test fun `the transcript is never turned into the hint or the reason`() {
        val r = started(VoiceLanguage.PL)
        r.say("blablabla xyz qqq")
        val spoken = r.spoken.last().first
        assertFalse(spoken, spoken.contains("blablabla"))
    }

    // --- no reason from the dispatcher ---

    @Test fun `a failed dispatch without a reason is journaled with the generic reason`() {
        val r = started(VoiceLanguage.PL)
        r.dispatchResult = DispatchResult(success = false, reason = null)
        r.say("zamknij wszystkie okna")

        val e = r.journal.entries.value.single()
        assertEquals(VoiceJournalEntry.Outcome.BLOCKED, e.outcome)
        assertEquals(VoiceRefusalText.noReason(VoiceLanguage.PL), e.reason)
        assertEquals(1, r.actions.size)
    }

    @Test fun `a failed dispatch keeps the reason the dispatcher gave`() {
        val r = started(VoiceLanguage.UK)
        r.dispatchResult = DispatchResult(success = false, reason = "Скорость выше 80")
        r.say("закрий всі вікна")
        assertEquals("Скорость выше 80", r.journal.entries.value.single().reason)
    }

    // --- aliases ---

    @Test fun `a taught alias runs its target through the usual path`() {
        val control = started(VoiceLanguage.PL)
        control.say("zamknij wszystkie okna")

        val r = started(VoiceLanguage.PL)
        r.aliases("""[{"heard":"abrakadabra","target":"zamknij wszystkie okna","lang":"pl"}]""")
        r.say("abrakadabra")

        assertTrue(r.actions.isNotEmpty())
        assertEquals(control.dispatched, r.dispatched)
    }

    @Test fun `an alias runs after the echo filter, so the assistant's own words never trigger it`() {
        val echo = SelfEchoFilter()
        val r = started(VoiceLanguage.PL, echo)
        r.aliases("""[{"heard":"abrakadabra","target":"zamknij wszystkie okna","lang":"pl"}]""")
        echo.noteSpoken("abrakadabra")
        echo.onPlaybackEnd()
        r.say("abrakadabra", capturedAtMs = r.now.get() + 100)

        assertTrue("an echo of our own speech must not run an alias", r.actions.isEmpty())
    }

    @Test fun `an alias of another language is ignored`() {
        val r = started(VoiceLanguage.PL)
        r.aliases("""[{"heard":"abrakadabra","target":"закрий всі вікна","lang":"uk"}]""")
        r.say("abrakadabra")
        assertTrue(r.actions.isEmpty())
    }

    @Test fun `an alias for yes does not take the answer to a pending question`() {
        val control = started(VoiceLanguage.PL)
        control.say("zamnij okno kierowcy")
        control.say("tak")
        assertTrue("control must confirm the suggestion", control.actions.size == 1)

        val r = started(VoiceLanguage.PL)
        r.aliases("""[{"heard":"tak","target":"otwórz bagażnik","lang":"pl"}]""")
        r.say("zamnij okno kierowcy")
        r.say("tak")

        assertEquals(control.dispatched, r.dispatched)
    }

    @Test fun `a taught alias is dropped when its target no longer parses`() {
        val r = started(VoiceLanguage.PL)
        r.aliases("""[{"heard":"abrakadabra","target":"blablabla xyz","lang":"pl"}]""")
        r.say("abrakadabra")
        assertTrue(r.actions.isEmpty())
    }

    private fun LocalVoiceRig.assertNoAgent() = io.mockk.coVerify(exactly = 0) { agent.ask(any(), any(), any()) }
}
