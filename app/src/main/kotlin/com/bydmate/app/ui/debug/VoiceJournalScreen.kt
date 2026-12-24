package com.bydmate.app.ui.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bydmate.app.R
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val TOUCH_MIN = 56.dp

/** The left edge of the journal: under the back arrow. */
internal val SIDE_PADDING = 20.dp

/** The last voice sessions in plain words: what was heard, what came of it and why not. The
 *  technical codes are only in the diagnostic dump. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceJournalScreen(
    onBack: () -> Unit,
    viewModel: VoiceJournalViewModel = hiltViewModel(),
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val aliases by viewModel.aliases.collectAsStateWithLifecycle()
    val learn by viewModel.learn.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.voice_learn_saved)
    LaunchedEffect(saved) {
        if (saved) {
            snackbar.showSnackbar(savedMessage)
            viewModel.consumeSaved()
        }
    }
    learn?.let { VoiceLearnDialog(it, viewModel::setTarget, viewModel::save, viewModel::dismissLearn) }
    // The journal now spans restarts, so the date matters too.
    val timeFormat = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_voice_journal_entry_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(TOUCH_MIN)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.voice_help_back))
                    }
                },
                actions = {
                    if (rows.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clear() }, modifier = Modifier.heightIn(min = TOUCH_MIN)) {
                            Text(stringResource(R.string.talk_journal_clear), fontSize = 16.sp)
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item { VoiceAliasList(aliases, viewModel::removeAlias) }
            if (rows.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.talk_journal_empty), fontSize = 18.sp, color = TextSecondary,
                        modifier = Modifier.padding(horizontal = SIDE_PADDING, vertical = 16.dp),
                    )
                }
            }
            items(rows) { row ->
                VoiceJournalRow(row, timeFormat, onLearn = { viewModel.startLearn(row.entry) })
            }
        }
    }
}

@Composable
private fun VoiceJournalRow(row: JournalRow, timeFormat: SimpleDateFormat, onLearn: () -> Unit) {
    val entry = row.entry
    val verdict = journalVerdict(entry)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = TOUCH_MIN).padding(horizontal = SIDE_PADDING, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(timeFormat.format(Date(entry.timestampMs)), fontSize = 16.sp, color = TextSecondary)
        Column(modifier = Modifier.weight(1f)) {
            if (entry.transcript.isNotBlank()) {
                Text(stringResource(R.string.talk_heard, entry.transcript), fontSize = 18.sp, color = TextPrimary)
            }
            Text(stringResource(verdict.title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = verdict.color)
            journalNote(entry)?.let { Text(it.text(), fontSize = 16.sp, color = TextSecondary) }
        }
        if (row.canLearn) {
            TextButton(onClick = onLearn, modifier = Modifier.heightIn(min = TOUCH_MIN)) {
                Text(stringResource(R.string.voice_learn_button), fontSize = 16.sp)
            }
        }
    }
}
