package com.bydmate.app.ui.welcome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.data.settings.RegionalPreset
import com.bydmate.app.ui.setup.SetupGhostButton
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.CardBorder
import com.bydmate.app.ui.theme.CardSurface
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.util.APP_LANGUAGES

private const val OTHER_COLUMNS = 3

/** Polish and Ukrainian as two big cards, the rest behind «other language». A tap picks and goes on. */
@Composable
internal fun LanguageStep(state: WelcomeUiState, viewModel: WelcomeViewModel) {
    val (main, others) = APP_LANGUAGES.partition { (code, _) -> RegionalPreset.forLanguage(code) != null }
    var othersOpen by rememberSaveable { mutableStateOf(others.any { it.first == state.language }) }
    val choose: (String) -> Unit = { code ->
        if (state.language != code) viewModel.setLanguage(code)
        viewModel.moveStep(1)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LanguageRow(main, main.size, state.language, minHeight = 200.dp, fontSize = 34.sp, onChoose = choose)
        if (othersOpen) {
            others.chunked(OTHER_COLUMNS).forEach { row ->
                LanguageRow(row, OTHER_COLUMNS, state.language, minHeight = 72.dp, fontSize = 18.sp, onChoose = choose)
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            if (!othersOpen) {
                SetupGhostButton(text = stringResource(R.string.plua_start_other_language), onClick = { othersOpen = true })
            }
            Spacer(modifier = Modifier.weight(1f))
            SetupGhostButton(
                text = stringResource(R.string.setup_skip),
                onClick = { viewModel.startBydMate(openAssistantSetup = true) },
            )
        }
    }
}

@Composable
private fun LanguageRow(
    languages: List<Pair<String, String>>,
    columns: Int,
    selected: String,
    minHeight: Dp,
    fontSize: TextUnit,
    onChoose: (String) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        languages.forEach { (code, name) ->
            LanguageCard(name, code == selected, minHeight, fontSize, Modifier.weight(1f)) { onChoose(code) }
        }
        repeat(columns - languages.size) { Spacer(modifier = Modifier.weight(1f)) }
    }
}

@Composable
private fun LanguageCard(
    name: String,
    selected: Boolean,
    minHeight: Dp,
    fontSize: TextUnit,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CardSurface,
        border = BorderStroke(if (selected) 3.dp else 1.dp, if (selected) AccentGreen else CardBorder),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = minHeight).padding(12.dp),
        ) {
            Text(name, color = TextPrimary, fontSize = fontSize, fontWeight = FontWeight.Bold)
        }
    }
}
