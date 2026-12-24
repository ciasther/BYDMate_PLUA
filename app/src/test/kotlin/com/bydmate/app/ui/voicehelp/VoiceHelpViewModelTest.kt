package com.bydmate.app.ui.voicehelp

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.bydmate.app.ui.assist.AssistStarter
import com.bydmate.app.voice.VoiceHelp
import com.bydmate.app.voice.VoiceKnownNames
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.free.KnownNames
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceHelpViewModelTest {

    private val names = MutableStateFlow(KnownNames.NONE)
    private val known = mockk<VoiceKnownNames>(relaxed = true) { every { names } returns this@VoiceHelpViewModelTest.names }
    private val starter = mockk<AssistStarter>()
    private val created = mutableListOf<VoiceHelpViewModel>()

    @Before fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    // The own phrases are worked out on a real background thread: it must be over before Main is reset.
    @After fun tearDown() {
        runBlocking { created.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        Dispatchers.resetMain()
    }

    private fun vm(saved: String? = "pl"): VoiceHelpViewModel {
        val context = mockk<Context> {
            every { getSharedPreferences("voice", any()) } returns
                mockk { every { getString(VoiceLanguage.PREF_KEY, any()) } returns saved }
        }
        return VoiceHelpViewModel(context, starter, known).also { created += it }
    }

    private fun VoiceHelpViewModel.await(until: (VoiceHelpViewModel.UiState) -> Boolean) =
        runBlocking { withTimeout(30_000) { state.first(until) } }

    @Test fun `without names only the fixed phrases are shown`() {
        val state = vm().await { it.categories.isNotEmpty() }
        assertEquals(VoiceHelp.categories(VoiceLanguage.PL), state.categories)
        assertEquals(VoiceHelpViewModel.Own(), state.own)
    }

    @Test fun `the driver's names appear once read and follow the language of the page`() {
        val vm = vm()
        names.value = KnownNames(places = listOf("Dom"), rules = listOf("Myjnia"))
        assertEquals(
            VoiceHelpViewModel.Own(listOf("uruchom automatyzację Myjnia"), listOf("nawiguj: Dom")),
            vm.await { it.own.rules.isNotEmpty() }.own,
        )

        names.value = KnownNames(rules = listOf("Мийка"))
        vm.setLanguage(VoiceLanguage.UK)
        val uk = vm.await { it.own.rules == listOf("запусти автоматизацію Мийка") }
        assertEquals(VoiceLanguage.UK, uk.language)
        assertEquals(VoiceHelp.categories(VoiceLanguage.UK), uk.categories)

        names.value = KnownNames.NONE
        vm.await { it.own == VoiceHelpViewModel.Own() }
    }

    @Test fun `the page opens in the saved local language, Polish otherwise, and never leaves the two`() {
        assertEquals(VoiceLanguage.UK, vm("uk").state.value.language)
        val vm = vm("ru")
        assertEquals(VoiceLanguage.PL, vm.state.value.language)
        vm.setLanguage(VoiceLanguage.EN)
        assertEquals(VoiceLanguage.PL, vm.await { it.categories.isNotEmpty() }.language)
    }

    @Test fun `refresh reads the names again`() {
        val vm = vm()
        coVerify(exactly = 0) { known.refresh() }
        vm.refresh()
        coVerify(exactly = 1) { known.refresh() }
    }

    @Test fun `a phrase runs as spoken, false tells that the setup is needed`() {
        every { starter.say("zamknij okna") } returnsMany listOf(true, false)
        val vm = vm()
        assertTrue(vm.say("zamknij okna"))
        assertFalse(vm.say("zamknij okna"))
    }
}
