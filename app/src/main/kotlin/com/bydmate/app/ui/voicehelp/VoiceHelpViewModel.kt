package com.bydmate.app.ui.voicehelp

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bydmate.app.voice.HelpCategory
import com.bydmate.app.voice.VoiceHelp
import com.bydmate.app.voice.VoiceLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@HiltViewModel
class VoiceHelpViewModel @Inject constructor(
    @ApplicationContext context: Context,
) : ViewModel() {

    data class UiState(
        val language: VoiceLanguage,
        val query: String = "",
        val categories: List<HelpCategory> = emptyList(),
    )

    private val language = MutableStateFlow(initialLanguage(context))
    private val query = MutableStateFlow("")

    val state: StateFlow<UiState> = combine(language, query) { lang, q ->
        UiState(lang, q, filterHelp(VoiceHelp.categories(lang), q))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState(language.value))

    fun setLanguage(value: VoiceLanguage) = language.update { value.takeIf { it.localOnly } ?: it }

    fun setQuery(value: String) = query.update { value }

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
