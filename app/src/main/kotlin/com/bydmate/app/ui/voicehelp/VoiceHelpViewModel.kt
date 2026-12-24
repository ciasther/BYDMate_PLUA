package com.bydmate.app.ui.voicehelp

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bydmate.app.ui.assist.AssistStarter
import com.bydmate.app.ui.assist.OwnPhrases
import com.bydmate.app.voice.HelpCategory
import com.bydmate.app.voice.VoiceHelp
import com.bydmate.app.voice.VoiceKnownNames
import com.bydmate.app.voice.VoiceLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VoiceHelpViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val starter: AssistStarter,
    private val known: VoiceKnownNames,
) : ViewModel() {

    /** Phrases with the driver's own names; not filtered by the query yet. */
    data class Own(val rules: List<String> = emptyList(), val places: List<String> = emptyList())

    data class UiState(
        val language: VoiceLanguage,
        val query: String = "",
        val categories: List<HelpCategory> = emptyList(),
        val own: Own = Own(),
    )

    private val language = MutableStateFlow(initialLanguage(context))
    private val query = MutableStateFlow("")

    // Understanding the names loads the word lists: off the main thread, the fixed phrases do not wait.
    private val own: Flow<Own> = combine(language, known.names) { lang, names ->
        OwnPhrases(names, lang).let { Own(it.rules(), it.places()) }
    }.flowOn(Dispatchers.Default).onStart { emit(Own()) }

    val state: StateFlow<UiState> = combine(language, query, own) { lang, q, mine ->
        UiState(lang, q, filterHelp(VoiceHelp.categories(lang), q), mine)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState(language.value))

    fun setLanguage(value: VoiceLanguage) = language.update { value.takeIf { it.localOnly } ?: it }

    fun setQuery(value: String) = query.update { value }

    /** Reads the driver's names again: they may have changed on another screen. */
    fun refresh() {
        viewModelScope.launch { known.refresh() }
    }

    /** Runs a phrase as if spoken; false = the assistant needs its setup first. */
    fun say(phrase: String): Boolean = starter.say(phrase)

    private fun initialLanguage(context: Context): VoiceLanguage {
        val saved = VoiceLanguage.fromCode(
            context.getSharedPreferences("voice", Context.MODE_PRIVATE).getString(VoiceLanguage.PREF_KEY, null),
        )
        return if (saved.localOnly) saved else VoiceLanguage.PL
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
