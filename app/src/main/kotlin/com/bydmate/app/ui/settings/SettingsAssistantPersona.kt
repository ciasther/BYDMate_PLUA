package com.bydmate.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bydmate.app.R
import com.bydmate.app.data.automation.MusicApps
import com.bydmate.app.data.automation.RouteNavigatorUris
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.voice.AgentPersona

/** Navigator and music app the voice assistant opens; both need the internet. */
@Composable
private fun RouteAndMusicAppRows(state: SettingsUiState, viewModel: SettingsViewModel) {
    val routeNavigatorIds = listOf(
        RouteNavigatorUris.YANDEX,
        RouteNavigatorUris.DGIS,
        RouteNavigatorUris.MAPS,
        RouteNavigatorUris.WAZE,
        RouteNavigatorUris.GMAPS,
    )
    SettingChipRow(
        title = stringResource(R.string.settings_route_navigator_label),
        description = stringResource(R.string.settings_route_navigator_hint) + " " +
            stringResource(R.string.settings_online_required),
        options = listOf(
            stringResource(R.string.settings_route_navigator_yandex),
            stringResource(R.string.settings_route_navigator_dgis),
            stringResource(R.string.settings_route_navigator_maps),
            stringResource(R.string.settings_route_navigator_waze),
            stringResource(R.string.settings_route_navigator_gmaps),
        ),
        selectedIndex = routeNavigatorIds.indexOf(state.routeNavigator).coerceAtLeast(0),
        onSelect = { viewModel.setRouteNavigator(routeNavigatorIds[it]) },
    )
    SettingDivider()
    val musicAppIds = listOf(MusicApps.SPOTIFY, MusicApps.YTMUSIC, MusicApps.YANDEX, MusicApps.ACTIVE)
    SettingChipRow(
        title = stringResource(R.string.settings_music_app_label),
        description = stringResource(R.string.settings_music_app_hint) + " " +
            stringResource(R.string.settings_online_required),
        options = listOf(
            stringResource(R.string.settings_music_app_spotify),
            stringResource(R.string.settings_music_app_ytmusic),
            stringResource(R.string.settings_music_app_yandex),
            stringResource(R.string.settings_music_app_active),
        ),
        selectedIndex = musicAppIds.indexOf(state.musicApp).coerceAtLeast(0),
        onSelect = { viewModel.setMusicApp(musicAppIds[it]) },
    )
}

@Composable
internal fun AssistantPersonaCard(state: SettingsUiState, viewModel: SettingsViewModel, localOnly: Boolean) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurfaceElevated),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsTextField(
                label = stringResource(R.string.settings_agent_name_label),
                value = state.agentName,
                onValueChange = { viewModel.setAgentName(it) },
                keyboardType = KeyboardType.Text,
            )
            SettingHint(stringResource(R.string.settings_agent_name_hint))
            SettingDivider()
            if (!localOnly) {
                AssistantPersonaRow(state, viewModel)
                SettingDivider()
            }
            RouteAndMusicAppRows(state, viewModel)
        }
    }
}

@Composable
private fun AssistantPersonaRow(state: SettingsUiState, viewModel: SettingsViewModel) {
    val personaIds = listOf(AgentPersona.SNARKY.id, AgentPersona.NAVIGATOR.id, AgentPersona.ENGINEER.id)
    SettingChipRow(
        title = stringResource(R.string.settings_agent_persona_label),
        options = listOf(
            stringResource(R.string.settings_persona_snarky),
            stringResource(R.string.settings_persona_navigator),
            stringResource(R.string.settings_persona_engineer),
        ),
        selectedIndex = personaIds.indexOf(state.agentPersona).coerceAtLeast(0),
        onSelect = { viewModel.setAgentPersona(personaIds[it]) },
    )
}
