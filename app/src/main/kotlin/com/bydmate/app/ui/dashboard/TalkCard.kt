package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.bydmate.app.R
import com.bydmate.app.ui.assist.TalkStatus
import com.bydmate.app.ui.debug.journalNote
import com.bydmate.app.ui.debug.journalVerdict
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.voice.VoiceJournalEntry

/** The assistant within reach: the talk button, whose turn it is, the last phrase and what to try. */
@Composable
internal fun TalkCard(
    onOpenHelp: () -> Unit,
    onOpenSetup: () -> Unit,
    viewModel: TalkCardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.refresh() }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardSurface, RoundedCornerShape(16.dp))
            .padding(12.dp),
    ) {
        // Larger text needs the narrow layout sooner.
        val narrow = maxWidth < NARROW_BELOW * LocalDensity.current.fontScale
        when {
            !state.ready && !state.talking -> SetupContent(onOpenSetup)
            narrow -> NarrowTalkContent(state, status, viewModel::toggle, viewModel::say, onOpenHelp)
            else -> WideTalkContent(state, status, viewModel::toggle, viewModel::say, onOpenHelp)
        }
    }
}

@Composable
private fun SetupContent(onOpenSetup: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BigButton(R.string.talk_button_setup, Icons.Filled.Settings, GO_COLORS, Modifier.width(BIG_BUTTON_WIDTH), onOpenSetup)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.talk_setup_title), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.talk_setup_text), color = TextSecondary, fontSize = 16.sp)
        }
    }
}

@Composable
private fun WideTalkContent(
    state: TalkCardState,
    status: TalkStatus,
    onToggle: () -> Unit,
    onSay: (String) -> Unit,
    onOpenHelp: () -> Unit,
) {
    // Top, not centre: the button must not move when the last command appears.
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        TalkToggle(state.talking, status, Modifier.width(BIG_BUTTON_WIDTH), onToggle)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusRow(status, helpLabel = true, onOpenHelp)
            state.last?.let { LastCommand(it) }
            Suggestions(state.suggestions, onSay)
        }
    }
}

/** Every part gets the whole width of the card; the last command goes under the button, which stays put. */
@Composable
private fun NarrowTalkContent(
    state: TalkCardState,
    status: TalkStatus,
    onToggle: () -> Unit,
    onSay: (String) -> Unit,
    onOpenHelp: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatusRow(status, helpLabel = false, onOpenHelp)
        TalkToggle(state.talking, status, Modifier.fillMaxWidth(), onToggle)
        state.last?.let { LastCommand(it) }
        Suggestions(state.suggestions, onSay)
    }
}

/** "Speak" is green; "End" stays dark with the colour of the state around it, so green always means "you may start". */
@Composable
private fun TalkToggle(talking: Boolean, status: TalkStatus, modifier: Modifier, onToggle: () -> Unit) {
    if (talking) {
        BigButton(R.string.card_button_end, Icons.Filled.Stop, BigButtonColors(NavyDark, TextPrimary, status.tone.color), modifier, onToggle)
    } else {
        BigButton(R.string.talk_button_speak, Icons.Filled.Mic, GO_COLORS, modifier, onToggle)
    }
}

@Composable
private fun StatusRow(status: TalkStatus, helpLabel: Boolean, onOpenHelp: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(status.icon, contentDescription = null, tint = status.tone.color, modifier = Modifier.size(24.dp))
        Text(
            stringResource(status.title), color = status.tone.color, fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        HelpButton(helpLabel, onOpenHelp)
    }
}

@Composable
private fun HelpButton(withLabel: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.voice_help_title)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .sizeIn(minWidth = 60.dp, minHeight = 60.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            Icons.AutoMirrored.Filled.HelpOutline, contentDescription = label.takeUnless { withLabel },
            tint = TextPrimary, modifier = Modifier.size(if (withLabel) 20.dp else 28.dp),
        )
        if (withLabel) Text(label, color = TextPrimary, fontSize = 16.sp)
    }
}

@Composable
private fun Suggestions(phrases: List<String>, onSay: (String) -> Unit) {
    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier.fillMaxWidth().fadingEdges(scrollState).horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        phrases.forEach { phrase ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardSurfaceElevated)
                    .clickable(role = Role.Button) { onSay(phrase) }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(phrase, color = TextPrimary, fontSize = 16.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun LastCommand(entry: VoiceJournalEntry) {
    val verdict = journalVerdict(entry)
    val outcome = listOfNotNull(stringResource(verdict.title), journalNote(entry)?.text()).joinToString(" – ")
    Column {
        Text(
            stringResource(R.string.talk_heard, entry.transcript),
            color = TextPrimary, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(outcome, color = verdict.color, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BigButton(label: Int, icon: ImageVector, colors: BigButtonColors, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(BIG_BUTTON_SHAPE)
            .background(colors.container)
            .border(4.dp, colors.border, BIG_BUTTON_SHAPE)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = colors.content, modifier = Modifier.size(44.dp))
        Text(
            stringResource(label), color = colors.content, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, textAlign = TextAlign.Center,
        )
    }
}

private class BigButtonColors(val container: Color, val content: Color, val border: Color)

private val GO_COLORS = BigButtonColors(AccentGreen, NavyDark, AccentGreen)
private val BIG_BUTTON_SHAPE = RoundedCornerShape(20.dp)
private val BIG_BUTTON_WIDTH = 152.dp
private val NARROW_BELOW = 540.dp
