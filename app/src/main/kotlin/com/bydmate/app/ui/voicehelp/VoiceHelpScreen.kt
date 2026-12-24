package com.bydmate.app.ui.voicehelp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.bydmate.app.R
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.voice.HelpCategory
import com.bydmate.app.voice.VoiceLanguage

private val HelpLanguages = listOf(VoiceLanguage.PL, VoiceLanguage.UK)
private val TOUCH_MIN = 56.dp

// Three columns on the full 1280 dp screen, one in a split window.
private val COLUMN_MIN_WIDTH = 380.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceHelpScreen(
    onBack: () -> Unit,
    onOpenAssistantSetup: () -> Unit,
    viewModel: VoiceHelpViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.refresh() }
    }
    val categories = ownCategories(state) + state.categories
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.voice_help_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(TOUCH_MIN)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.voice_help_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(COLUMN_MIN_WIDTH),
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            wide { Text(stringResource(R.string.talk_help_intro), fontSize = 20.sp, color = TextPrimary) }
            wide { LanguageChips(state.language, viewModel::setLanguage) }
            wide {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    placeholder = { Text(stringResource(R.string.voice_help_search_hint), fontSize = 18.sp) },
                    textStyle = LocalTextStyle.current.copy(fontSize = 18.sp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (categories.isEmpty()) {
                wide { Text(stringResource(R.string.voice_help_empty), fontSize = 18.sp, color = TextSecondary) }
            }
            categories.forEach { category ->
                wide {
                    Text(category.title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, modifier = Modifier.padding(top = 12.dp))
                }
                items(category.phrases) { phrase ->
                    if (phrase in category.examples) {
                        ExampleRow(phrase)
                    } else {
                        PhraseRow(phrase) { if (!viewModel.say(phrase)) onOpenAssistantSetup() }
                    }
                }
            }
        }
    }
}

/** A row over all the columns. */
private fun LazyGridScope.wide(content: @Composable () -> Unit) = item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun LanguageChips(selected: VoiceLanguage, onSelect: (VoiceLanguage) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HelpLanguages.forEach { lang ->
            FilterChip(
                selected = selected == lang,
                onClick = { onSelect(lang) },
                label = { Text(lang.nativeName, fontSize = 18.sp) },
                modifier = Modifier.heightIn(min = TOUCH_MIN),
            )
        }
    }
}

/** The driver's automations and places that match the search; a section without names is left out. */
@Composable
private fun ownCategories(state: VoiceHelpViewModel.UiState): List<HelpCategory> = filterHelp(
    listOf(
        HelpCategory(stringResource(R.string.talk_help_own_rules), state.own.rules),
        HelpCategory(stringResource(R.string.talk_help_own_places), state.own.places),
    ).filter { it.phrases.isNotEmpty() },
    state.query,
)

/** Only shows how to say it: not a button, so neither the card nor the play icon. */
@Composable
private fun ExampleRow(phrase: String) {
    Box(modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
        Text(phrase, fontSize = 20.sp, color = TextSecondary)
    }
}

@Composable
private fun PhraseRow(phrase: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(28.dp))
        Text(phrase, fontSize = 20.sp, color = TextPrimary)
    }
}
