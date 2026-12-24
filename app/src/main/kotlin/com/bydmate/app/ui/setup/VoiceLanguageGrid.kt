package com.bydmate.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bydmate.app.R
import com.bydmate.app.voice.VoiceLanguage

private const val CELL_MIN_DP = 280f
private const val GAP_DP = 10
private const val MAX_COLUMNS = 3

/** The app language decides which of the two the bilingual assistant is stored as; elsewhere a Ukrainian choice stays. */
internal fun bilingualCode(appLanguage: String, current: String): String = when {
    appLanguage == VoiceLanguage.UK.code || appLanguage == VoiceLanguage.PL.code -> appLanguage
    current == VoiceLanguage.UK.code -> current
    else -> VoiceLanguage.PL.code
}

/** As many columns as fit the width; larger text needs wider cells. */
internal fun languageColumns(widthDp: Float, fontScale: Float): Int {
    val cell = CELL_MIN_DP * fontScale.coerceAtLeast(1f)
    return ((widthDp + GAP_DP) / (cell + GAP_DP)).toInt().coerceIn(1, MAX_COLUMNS)
}

/**
 * Polish and Ukrainian as one card, then the other languages in columns. Shared between the wizard's
 * LANGUAGE step and the manual Assistant language page.
 */
@Composable
fun VoiceLanguageGrid(
    selectedCode: String,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val appLanguage = LocalConfiguration.current.locales[0].language
    val (local, others) = VoiceLanguage.entries.partition { it.localOnly }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = languageColumns(maxWidth.value, LocalDensity.current.fontScale)
        Column(verticalArrangement = Arrangement.spacedBy(GAP_DP.dp)) {
            SetupOptionCard(
                title = stringResource(R.string.plua_start_bilingual),
                badge = stringResource(R.string.setup_mode_offline_badge),
                badgeHighlighted = true,
                selected = local.any { it.code == selectedCode },
                centerVertically = true,
                onClick = { onChoose(bilingualCode(appLanguage, selectedCode)) },
            )
            SetupSectionCaption(stringResource(R.string.plua_start_other_languages), Modifier.padding(top = 6.dp))
            others.chunked(columns).forEach { row -> LanguageCardRow(row, columns, selectedCode, onChoose) }
        }
    }
}

@Composable
private fun LanguageCardRow(
    languages: List<VoiceLanguage>,
    columns: Int,
    selectedCode: String,
    onChoose: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(GAP_DP.dp),
    ) {
        languages.forEach { lang ->
            SetupOptionCard(
                title = lang.nativeName,
                badge = stringResource(
                    if (lang.offline) R.string.setup_mode_offline_badge else R.string.setup_lang_online_badge,
                ),
                badgeHighlighted = lang.offline,
                selected = lang.code == selectedCode,
                centerVertically = true,
                onClick = { onChoose(lang.code) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        repeat(columns - languages.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
