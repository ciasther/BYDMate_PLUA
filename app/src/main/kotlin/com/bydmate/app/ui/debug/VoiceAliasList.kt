package com.bydmate.app.ui.debug

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.ui.theme.TextSecondary
import com.bydmate.app.voice.VoiceAliasStore

@Composable
internal fun VoiceAliasList(aliases: List<VoiceAliasStore.Alias>, onRemove: (VoiceAliasStore.Alias) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(
                if (expanded) R.string.voice_alias_list_title_open else R.string.voice_alias_list_title_closed,
                aliases.size,
            ),
            fontSize = 15.sp,
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 10.dp),
        )
        if (expanded && aliases.isEmpty()) {
            Text(stringResource(R.string.voice_alias_list_empty), fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(horizontal = 12.dp))
        }
        if (expanded) aliases.forEach { alias ->
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${alias.heard} → ${alias.target}", fontSize = 14.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { onRemove(alias) }) { Text(stringResource(R.string.voice_alias_remove)) }
            }
        }
    }
}
