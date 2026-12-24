package com.bydmate.app.ui.debug

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.ui.components.AppAlertDialog
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.voice.AliasError

@StringRes
internal fun AliasError.messageRes(): Int = when (this) {
    AliasError.LANGUAGE_UNSUPPORTED -> R.string.voice_alias_error_language
    AliasError.HEARD_EMPTY -> R.string.voice_alias_error_heard_empty
    AliasError.HEARD_TOO_LONG -> R.string.voice_alias_error_heard_too_long
    AliasError.HEARD_IS_COMMAND -> R.string.voice_alias_error_heard_command
    AliasError.HEARD_IS_AUTOMATION -> R.string.voice_alias_error_heard_automation
    AliasError.HEARD_NEGATED -> R.string.voice_alias_error_heard_negated
    AliasError.HEARD_IS_ANSWER -> R.string.voice_alias_error_heard_answer
    AliasError.TARGET_UNKNOWN -> R.string.voice_alias_error_target_unknown
    AliasError.DUPLICATE -> R.string.voice_alias_error_duplicate
    AliasError.LIMIT -> R.string.voice_alias_error_limit
}

@Composable
internal fun VoiceLearnDialog(
    state: LearnState,
    onTargetChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.voice_learn_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.voice_learn_heard, state.heard), fontSize = 18.sp)
                OutlinedTextField(
                    value = state.target,
                    onValueChange = onTargetChange,
                    label = { Text(stringResource(R.string.voice_learn_target_label), fontSize = 16.sp) },
                    textStyle = LocalTextStyle.current.copy(fontSize = 18.sp),
                    singleLine = true,
                    isError = state.error != null,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                state.error?.let { Text(stringResource(it.messageRes()), fontSize = 16.sp, color = MaterialTheme.colorScheme.error) }
                state.suggestions.forEach {
                    Text(
                        it,
                        fontSize = 18.sp,
                        color = TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onTargetChange(it) }
                            .heightIn(min = TOUCH_MIN)
                            .wrapContentHeight(Alignment.CenterVertically),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = state.target.isNotBlank(), modifier = Modifier.heightIn(min = TOUCH_MIN)) {
                Text(stringResource(R.string.voice_learn_save), fontSize = 16.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = TOUCH_MIN)) {
                Text(stringResource(R.string.voice_learn_cancel), fontSize = 16.sp)
            }
        },
    )
}
