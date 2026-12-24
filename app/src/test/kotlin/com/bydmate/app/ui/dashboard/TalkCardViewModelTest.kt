package com.bydmate.app.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.bydmate.app.ui.assist.AssistStarter
import com.bydmate.app.ui.assist.TalkStatus
import com.bydmate.app.voice.AgentIdentity
import com.bydmate.app.voice.AgentPersona
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceController
import com.bydmate.app.voice.VoiceJournal
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceKnownNames
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceUiState
import com.bydmate.app.voice.free.KnownNames
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TalkCardViewModelTest {

    private val collectors = CoroutineScope(Dispatchers.Unconfined)
    private var created: TalkCardViewModel? = null
    private val voiceState = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    private val listening = MutableStateFlow(false)
    private val mic = MutableStateFlow(MicStatus())
    private val entries = MutableStateFlow(emptyList<VoiceJournalEntry>())
    private val voice = mockk<VoiceController>(relaxed = true)
    private val starter = mockk<AssistStarter>()
    private val names = MutableStateFlow(KnownNames.NONE)
    private val known = mockk<VoiceKnownNames>(relaxed = true) { every { names } returns this@TalkCardViewModelTest.names }
    private var ready = true
    private var language = VoiceLanguage.PL

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        every { voice.listening } returns listening
        every { voice.mic } returns mic
        every { voice.state } returns voiceState
        every { starter.isReady() } answers { ready }
        every { starter.talk() } answers { ready }
        every { starter.say(any()) } answers { ready }
    }

    // The own phrase is worked out on a real background thread: it must be over before Main is reset.
    @After fun tearDown() {
        runBlocking {
            collectors.coroutineContext.job.cancelAndJoin()
            created?.viewModelScope?.coroutineContext?.job?.cancelAndJoin()
        }
        Dispatchers.resetMain()
    }

    private fun vm(): TalkCardViewModel {
        val journal = mockk<VoiceJournal> { every { entries } returns this@TalkCardViewModelTest.entries }
        val vm = TalkCardViewModel(starter, voice, journal, known) { AgentIdentity("BYDMate", AgentPersona.NAVIGATOR, language = language) }
        created = vm
        collectors.launch { vm.state.collect {} }
        collectors.launch { vm.status.collect {} }
        return vm
    }

    private fun TalkCardViewModel.await(until: (TalkCardState) -> Boolean): TalkCardState =
        runBlocking { withTimeout(30_000) { state.first(until) } }

    private fun heard(text: String) =
        VoiceJournalEntry(transcript = text, route = VoiceJournalEntry.Route.NLU, detail = "", outcome = VoiceJournalEntry.Outcome.OK)

    @Test fun `the button starts the conversation, then ends it`() {
        val vm = vm()
        vm.toggle()
        verify(exactly = 1) { starter.talk() }

        listening.value = true
        vm.await { it.talking }
        vm.toggle()
        verify(exactly = 1) { voice.endByTouch() }
        verify(exactly = 1) { starter.talk() }
    }

    @Test fun `a second press while the microphone warms up ends the conversation instead of starting another`() {
        val vm = vm()
        vm.toggle()
        voiceState.value = VoiceUiState.Preparing
        vm.await { it.talking }
        vm.toggle()
        verify(exactly = 1) { voice.endByTouch() }
        verify(exactly = 1) { starter.talk() }

        voiceState.value = VoiceUiState.Idle
        vm.await { !it.talking }
        vm.toggle()
        verify(exactly = 2) { starter.talk() }
        verify(exactly = 1) { voice.endByTouch() }
    }

    @Test fun `an assistant that became unavailable shows its setup after the press, and recovers on return`() {
        val vm = vm()
        vm.await { it.ready }

        ready = false
        vm.say("zimno mi")
        vm.await { !it.ready }

        ready = true
        vm.refresh()
        vm.await { it.ready }
        ready = false
        vm.toggle()
        vm.await { !it.ready }
    }

    @Test fun `the last phrase is the latest one heard in words`() {
        val vm = vm()
        assertEquals(null, vm.state.value.last)
        entries.value = listOf(heard(""), heard(" "), heard("zamknij okna"), heard("zimno mi"))
        assertEquals("zamknij okna", vm.await { it.last != null }.last?.transcript)
    }

    @Test fun `suggestions follow the assistant's language after a return to the dashboard`() {
        val vm = vm()
        vm.await { it.suggestions == TalkSuggestions.of(VoiceLanguage.PL, null) }
        language = VoiceLanguage.UK
        vm.refresh()
        vm.await { it.suggestions == TalkSuggestions.of(VoiceLanguage.UK, null) }
    }

    @Test fun `the status tells whose turn it is`() {
        val vm = vm()
        assertEquals(TalkStatus.IDLE, vm.status.value)
        listening.value = true
        mic.value = MicStatus(MicPhase.OPEN)
        assertEquals(TalkStatus.LISTENING, vm.status.value)
    }

    @Test fun `the first automation of the driver is offered, also after a rename`() {
        val vm = vm()
        for (name in listOf("Wieczorny relaks", "Wyjazd na działkę")) {
            names.value = KnownNames(rules = listOf(name, "Myjnia"))
            val phrase = "uruchom automatyzację $name"
            val offered = vm.await { phrase in it.suggestions }.suggestions
            assertEquals(TalkSuggestions.of(VoiceLanguage.PL, null, phrase), offered)
        }
    }

    @Test fun `a return to the dashboard reads the driver's names in Polish and Ukrainian only`() {
        val vm = vm()
        language = VoiceLanguage.RU
        vm.refresh()
        coVerify(exactly = 0) { known.refresh() }
        language = VoiceLanguage.PL
        vm.refresh()
        coVerify(exactly = 1) { known.refresh() }
        language = VoiceLanguage.UK
        vm.refresh()
        coVerify(exactly = 2) { known.refresh() }
    }
}
