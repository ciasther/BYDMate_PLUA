package com.bydmate.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.ui.theme.CardBorder
import com.bydmate.app.ui.theme.TextMuted
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.voice.VoiceText

internal const val SEARCH_MIN_CHARS = 2

internal fun search(
    query: String,
    entries: List<Pair<String, SettingsSearchEntry>>,
): List<Pair<String, SettingsSearchEntry>> {
    val needle = VoiceText.searchKey(query)
    if (needle.length < SEARCH_MIN_CHARS) return emptyList()
    return entries
        .filter { (title, _) -> VoiceText.searchKey(title).contains(needle) }
        .distinctBy { (title, entry) -> Triple(VoiceText.searchKey(title), entry.section, entry.page) }
}

@Composable
internal fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit) {
    SettingsTextField(
        label = stringResource(R.string.settings_search_hint),
        value = query,
        onValueChange = onQueryChange,
        keyboardType = KeyboardType.Text,
    )
}

@Composable
internal fun SettingsSearchResults(
    query: String,
    localOnly: Boolean,
    onPick: (SettingsSearchEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = visibleSearchIndex(localOnly).map { stringResource(it.titleRes) to it }
    val results = remember(query, entries) { search(query, entries) }
    Column(modifier = modifier.verticalScroll(rememberScrollState())) {
        if (results.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_search_empty),
                color = TextMuted,
                fontSize = 14.sp,
                modifier = Modifier.padding(16.dp),
            )
        }
        results.forEach { (title, entry) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(entry) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(text = title, color = TextPrimary, fontSize = 14.sp)
                Text(
                    text = stringResource(entry.section.labelRes),
                    color = TextMuted,
                    fontSize = 11.sp,
                )
            }
            HorizontalDivider(color = CardBorder)
        }
    }
}
