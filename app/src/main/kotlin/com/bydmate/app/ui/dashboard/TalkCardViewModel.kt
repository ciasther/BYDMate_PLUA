package com.bydmate.app.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bydmate.app.service.TrackingService
import com.bydmate.app.ui.assist.AssistStarter
import com.bydmate.app.ui.assist.OwnPhrases
import com.bydmate.app.ui.assist.TalkStatus
import com.bydmate.app.ui.assist.talkCanEnd
import com.bydmate.app.ui.assist.talkStatusFlow
import com.bydmate.app.voice.AgentIdentity
import com.bydmate.app.voice.VoiceController
import com.bydmate.app.voice.VoiceJournal
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceKnownNames
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The assistant card on the dashboard. [last]: the latest phrase that was heard in words. */
data class TalkCardState(
    val ready: Boolean,
    val talking: Boolean = false,
    val last: VoiceJournalEntry? = null,
    val suggestions: List<String> = emptyList(),
)

@HiltViewModel
class TalkCardViewModel @Inject constructor(
    private val starter: AssistStarter,
    private val voice: VoiceController,
    journal: VoiceJournal,
    private val known: VoiceKnownNames,
    private val identity: () -> AgentIdentity,
) : ViewModel() {

    // Read again whenever the dashboard comes to the front: the setup may have finished meanwhile.
    private val ready = MutableStateFlow(starter.isReady())
    private val language = MutableStateFlow(identity().language)

    internal val status: StateFlow<TalkStatus> = talkStatusFlow(voice.state, voice.mic, voice.listening)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TalkStatus.IDLE)

    // The first automation; understanding it loads the word lists, so off the main thread and not waited for.
    private val ownPhrase: Flow<String?> = combine(language, known.names) { lang, names ->
        OwnPhrases(names, lang).rules(limit = 1).firstOrNull()
    }.flowOn(Dispatchers.Default).onStart { emit(null) }

    val state: StateFlow<TalkCardState> = combine(
        ready,
        combine(voice.state, voice.listening, ::talkCanEnd).distinctUntilChanged(),
        journal.entries.map { list -> list.firstOrNull { it.transcript.isNotBlank() } },
        combine(language, TrackingService.lastData, ownPhrase, TalkSuggestions::of).distinctUntilChanged(),
        ::TalkCardState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), TalkCardState(ready.value))

    fun refresh() {
        ready.value = starter.isReady()
        language.value = identity().language
        if (language.value.localOnly) viewModelScope.launch { known.refresh() }
    }

    /** "Speak", or "End" during a conversation. */
    fun toggle() {
        if (talkCanEnd(voice.state.value, voice.listening.value)) voice.endByTouch() else ready.value = starter.talk()
    }

    fun say(phrase: String) {
        ready.value = starter.say(phrase)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
