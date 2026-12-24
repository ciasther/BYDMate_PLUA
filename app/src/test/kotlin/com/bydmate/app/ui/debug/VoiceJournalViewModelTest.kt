package com.bydmate.app.ui.debug

import android.content.Context
import android.content.SharedPreferences
import com.bydmate.app.voice.AliasError
import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceJournal
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceJournalEntry.Outcome
import com.bydmate.app.voice.VoiceLanguage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceJournalViewModelTest {

    private val pl = VoiceLanguage.PL
    private fun entry(text: String, outcome: Outcome = Outcome.NOT_UNDERSTOOD) =
        VoiceJournalEntry(transcript = text, route = VoiceJournalEntry.Route.REFUSED, detail = "", outcome = outcome)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `only an untaught not-understood line with text can be taught`() {
        val rows = journalRows(
            listOf(
                entry("abrakadabra"), entry("abrakadabra", Outcome.OK), entry("a", Outcome.BLOCKED),
                entry("b", Outcome.ERROR), entry(""), entry("  ,. "),
            ),
            emptyList(), pl,
        )
        assertEquals(listOf(true, false, false, false, false, false), rows.map { it.canLearn })
    }

    @Test fun `a taught phrase is not offered again, ignoring case and diacritics`() {
        val taught = listOf(VoiceAliasStore.Alias("Łódź", "x", pl))
        assertFalse(journalRows(listOf(entry("lodz")), taught, pl).single().canLearn)
        assertFalse(journalRows(listOf(entry("ŁÓDŹ!")), taught, pl).single().canLearn)
        assertTrue(journalRows(listOf(entry("lodzie")), taught, pl).single().canLearn)
    }

    @Test fun `an alias of another language does not hide the line`() {
        val taught = listOf(VoiceAliasStore.Alias("abrakadabra", "x", VoiceLanguage.UK))
        assertTrue(journalRows(listOf(entry("abrakadabra")), taught, pl).single().canLearn)
    }

    @Test fun `languages without local commands never offer teaching`() {
        for (l in listOf(VoiceLanguage.RU, VoiceLanguage.DE)) {
            assertFalse(journalRows(listOf(entry("abrakadabra")), emptyList(), l).single().canLearn)
        }
    }

    @Test fun `rows keep the order and the entries`() {
        val e = listOf(entry("a"), entry("b"), entry("c"))
        assertEquals(e, journalRows(e, emptyList(), pl).map { it.entry })
        assertTrue(journalRows(emptyList(), emptyList(), pl).isEmpty())
    }

    private class Env(code: String = "pl", var answer: AliasError? = null) {
        val prefs = mockk<SharedPreferences> { every { getString(any(), any()) } returns code }
        val context = mockk<Context> { every { getSharedPreferences(any(), any()) } returns prefs }
        val aliases = MutableStateFlow<List<VoiceAliasStore.Alias>>(emptyList())
        val store = mockk<VoiceAliasStore> {
            every { observe() } returns aliases
            coEvery { add(any(), any(), any()) } answers { answer }
            coEvery { remove(any()) } returns Unit
        }
        val journal = VoiceJournal()
        val vm = VoiceJournalViewModel(journal, store, context)
    }

    @Test fun `startLearn trims the transcript and offers help phrases`() {
        val env = Env()
        env.vm.startLearn(entry("  abrakadabra  "))
        val s = env.vm.learn.value!!
        assertEquals("abrakadabra", s.heard)
        assertEquals("", s.target)
        assertNull(s.error)
        assertTrue(s.suggestions.isNotEmpty())
    }

    @Test fun `the typed target narrows the offered phrases, whatever form its words have`() {
        val env = Env()
        env.vm.startLearn(entry("abrakadabra"))
        env.vm.setTarget("okna")
        val offered = env.vm.learn.value!!.suggestions
        assertTrue("$offered", offered.isNotEmpty() && offered.all { "okn" in it })
        env.vm.setTarget("okno")
        assertEquals(offered, env.vm.learn.value!!.suggestions)
        env.vm.setTarget("xyz")
        assertTrue(env.vm.learn.value!!.suggestions.isEmpty())
    }

    @Test fun `a refused save shows the error and keeps the dialog and the typed target`() {
        val env = Env(answer = AliasError.TARGET_UNKNOWN)
        env.vm.startLearn(entry("abrakadabra"))
        env.vm.setTarget("blablabla")
        env.vm.save()
        val s = env.vm.learn.value!!
        assertEquals(AliasError.TARGET_UNKNOWN, s.error)
        assertEquals("blablabla", s.target)
        assertFalse(env.vm.saved.value)
    }

    @Test fun `typing a new target clears the shown error`() {
        val env = Env(answer = AliasError.DUPLICATE)
        env.vm.startLearn(entry("x y"))
        env.vm.setTarget("a")
        env.vm.save()
        env.vm.setTarget("ab")
        assertNull(env.vm.learn.value!!.error)
    }

    @Test fun `a successful save closes the dialog and raises saved until consumed`() {
        val env = Env()
        env.vm.startLearn(entry("abrakadabra"))
        env.vm.setTarget("zamknij wszystkie okna")
        env.vm.save()
        assertNull(env.vm.learn.value)
        assertTrue(env.vm.saved.value)
        coVerify(exactly = 1) { env.store.add("abrakadabra", "zamknij wszystkie okna", pl) }
        env.vm.consumeSaved()
        assertFalse(env.vm.saved.value)
    }

    @Test fun `save without an open dialog does nothing`() {
        val env = Env()
        env.vm.save()
        coVerify(exactly = 0) { env.store.add(any(), any(), any()) }
        assertFalse(env.vm.saved.value)
    }

    @Test fun `dismiss closes the dialog without saving`() {
        val env = Env()
        env.vm.startLearn(entry("abrakadabra"))
        env.vm.dismissLearn()
        assertNull(env.vm.learn.value)
        coVerify(exactly = 0) { env.store.add(any(), any(), any()) }
    }

    @Test fun `the save uses the language of the voice preference`() {
        val env = Env(code = "uk")
        env.vm.startLearn(entry("абракадабра"))
        env.vm.setTarget("закрий всі вікна")
        env.vm.save()
        coVerify { env.store.add("абракадабра", "закрий всі вікна", VoiceLanguage.UK) }
    }

    @Test fun `removeAlias forwards to the store`() {
        val env = Env()
        val a = VoiceAliasStore.Alias("a", "b", pl)
        env.vm.removeAlias(a)
        coVerify(exactly = 1) { env.store.remove(a) }
    }
}
