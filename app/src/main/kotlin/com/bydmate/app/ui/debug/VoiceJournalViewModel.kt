package com.bydmate.app.ui.debug

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bydmate.app.ui.voicehelp.helpSuggestions
import com.bydmate.app.voice.AliasError
import com.bydmate.app.voice.VoiceAliasStore
import com.bydmate.app.voice.VoiceHelp
import com.bydmate.app.voice.VoiceJournal
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceText
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A journal line; [canLearn] when the assistant did not understand it and it is not taught yet. */
data class JournalRow(val entry: VoiceJournalEntry, val canLearn: Boolean)

/** The teaching dialog: the [heard] text, the phrase typed in [target] and the matching help phrases. */
data class LearnState(
    val heard: String,
    val target: String = "",
    val suggestions: List<String> = emptyList(),
    val error: AliasError? = null,
)

internal fun journalRows(
    entries: List<VoiceJournalEntry>,
    aliases: List<VoiceAliasStore.Alias>,
    language: VoiceLanguage,
): List<JournalRow> {
    val taught = aliases.filter { it.language == language }.map { VoiceText.searchKey(it.heard) }.toSet()
    return entries.map { entry ->
        val heard = VoiceText.searchKey(entry.transcript)
        JournalRow(
            entry,
            language.localOnly && entry.outcome == VoiceJournalEntry.Outcome.NOT_UNDERSTOOD &&
                heard.isNotEmpty() && heard !in taught,
        )
    }
}

@HiltViewModel
class VoiceJournalViewModel @Inject constructor(
    private val journal: VoiceJournal,
    private val aliasStore: VoiceAliasStore,
    @ApplicationContext context: Context,
) : ViewModel() {

    private val language = VoiceLanguage.fromCode(
        context.getSharedPreferences("voice", Context.MODE_PRIVATE).getString(VoiceLanguage.PREF_KEY, null),
    )
    private val categories by lazy { VoiceHelp.categories(language) }

    val aliases: StateFlow<List<VoiceAliasStore.Alias>> = aliasStore.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val rows: StateFlow<List<JournalRow>> = combine(journal.entries, aliasStore.observe()) { entries, taught ->
        journalRows(entries, taught, language)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _learn = MutableStateFlow<LearnState?>(null)
    val learn: StateFlow<LearnState?> = _learn.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    fun clear() = journal.clear()

    fun startLearn(entry: VoiceJournalEntry) {
        _learn.value = LearnState(heard = entry.transcript.trim(), suggestions = helpSuggestions(categories, ""))
    }

    fun setTarget(text: String) = _learn.update {
        it?.copy(target = text, error = null, suggestions = helpSuggestions(categories, text))
    }

    fun dismissLearn() {
        _learn.value = null
    }

    fun save() {
        val state = _learn.value ?: return
        viewModelScope.launch {
            val error = aliasStore.add(state.heard, state.target, language)
            if (error == null) {
                _learn.value = null
                _saved.value = true
            } else {
                _learn.update { it?.copy(error = error) }
            }
        }
    }

    fun consumeSaved() {
        _saved.value = false
    }

    fun removeAlias(alias: VoiceAliasStore.Alias) {
        viewModelScope.launch { aliasStore.remove(alias) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
