package com.bydmate.app.ui.automation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.R
import com.bydmate.app.data.automation.OneShotTrigger
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.PlaceEntity
import com.bydmate.app.ui.components.bydSwitchColors
import com.bydmate.app.ui.setup.isNarrowWindow
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.AccentOrange
import com.bydmate.app.ui.theme.CardSurfaceElevated
import com.bydmate.app.ui.theme.NavyDark
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.TextPrimary
import com.bydmate.app.ui.theme.TextSecondary

/** Free space on each side of the editor. */
internal val EDITOR_MARGIN = 32.dp

/** Below this width the buttons of a row go under its field. */
private const val COMPACT_EDITOR_DP = 560

/** The editor's width in the window, counted in the current text size: larger text leaves less room. */
@Composable
private fun editorWidth(): Float =
    (LocalConfiguration.current.screenWidthDp - 2 * EDITOR_MARGIN.value) / LocalDensity.current.fontScale

/** Conditions and actions stand one under the other. */
@Composable
internal fun isOneColumnEditor(): Boolean = isNarrowWindow(editorWidth())

@Composable
internal fun isCompactEditor(): Boolean = editorWidth() < COMPACT_EDITOR_DP

/** Name and conditions. Rows go straight into the caller's scrolled column: [anchor] measures their y in it. */
@Composable
internal fun EditorWhenSection(
    editing: EditingRule,
    places: List<PlaceEntity>,
    missing: List<Missing>,
    onUpdate: (EditingRule.() -> EditingRule) -> Unit,
    anchor: (String) -> Modifier,
) {
    val hasOneShot = editing.triggers.any { it.kind == OneShotTrigger.KIND }
    EditorField(
        value = editing.name,
        onValueChange = { v -> onUpdate { copy(name = v) } },
        placeholder = stringResource(R.string.automation_rule_name_placeholder),
        highlight = Missing.Name in missing,
        enabled = !editing.saving,
        textStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
        modifier = Modifier.fillMaxWidth().then(anchor("name")),
    )
    Spacer(Modifier.height(14.dp))
    SectionHeader(stringResource(R.string.automation_section_when))

    // «Все условия / Любое условие» only once there is something to combine.
    if (editing.triggers.size >= 2) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip(stringResource(R.string.auto_ui_logic_all), editing.triggerLogic == "AND") {
                onUpdate { copy(triggerLogic = "AND") }
            }
            // A one-shot rule combines only with «Все условия».
            ChoiceChip(
                stringResource(R.string.auto_ui_logic_any), editing.triggerLogic == "OR",
                enabled = !hasOneShot || editing.triggerLogic == "OR",
            ) {
                onUpdate { copy(triggerLogic = "OR") }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    editing.triggers.forEachIndexed { idx, trigger ->
        TriggerRow(
            index = idx,
            trigger = trigger,
            places = places,
            missing = missing,
            showArrows = editing.triggers.size > 1,
            onUpdate = { newTrigger ->
                onUpdate {
                    copy(triggers = triggers.toMutableList().apply { set(idx, newTrigger) })
                }
            },
            onMoveUp = if (idx > 0) {
                { onUpdate { copy(triggers = triggers.moveItem(idx, up = true)) } }
            } else null,
            onMoveDown = if (idx < editing.triggers.lastIndex) {
                { onUpdate { copy(triggers = triggers.moveItem(idx, up = false)) } }
            } else null,
            onDelete = {
                onUpdate {
                    copy(triggers = triggers.toMutableList().apply { removeAt(idx) })
                }
            },
            modifier = anchor("t$idx"),
        )
        Spacer(Modifier.height(8.dp))
    }

    eventTriggerWithOthers(editing.triggers)?.let { kind ->
        EventTriggerWarning(kind)
        Spacer(Modifier.height(8.dp))
    }

    if (editing.triggers.size < 5) {
        AddTriggerButton(
            places = places,
            highlight = Missing.NoConditions in missing,
            modifier = anchor("addTrigger"),
            onAdd = { t ->
                onUpdate {
                    copy(
                        triggers = triggers + t,
                        triggerLogic = if (t.kind == OneShotTrigger.KIND) "AND" else triggerLogic,
                    )
                }
            },
        )
    }
}

/** Actions and settings; see [EditorWhenSection] for [anchor]. */
@Composable
internal fun EditorThenSection(
    editing: EditingRule,
    places: List<PlaceEntity>,
    tgBotConnected: Boolean,
    missing: List<Missing>,
    onUpdate: (EditingRule.() -> EditingRule) -> Unit,
    onTestAction: (ActionDef) -> Unit,
    anchor: (String) -> Modifier,
) {
    SectionHeader(stringResource(R.string.automation_section_then))

    editing.actions.forEachIndexed { idx, action ->
        ActionRow(
            index = idx,
            action = action,
            places = places,
            tgBotConnected = tgBotConnected,
            highlight = missing.any { it is Missing.Action && it.action == idx + 1 },
            showArrows = editing.actions.size > 1,
            onUpdate = { newAction ->
                onUpdate {
                    copy(actions = actions.toMutableList().apply { set(idx, newAction) })
                }
            },
            onTest = onTestAction,
            onMoveUp = if (idx > 0) {
                { onUpdate { copy(actions = actions.moveItem(idx, up = true)) } }
            } else null,
            onMoveDown = if (idx < editing.actions.lastIndex) {
                { onUpdate { copy(actions = actions.moveItem(idx, up = false)) } }
            } else null,
            onDelete = {
                onUpdate {
                    copy(actions = actions.toMutableList().apply { removeAt(idx) })
                }
            },
            modifier = anchor("a$idx"),
        )
        Spacer(Modifier.height(8.dp))
    }

    if (editing.actions.size < MAX_RULE_ACTIONS) {
        AddActionButton(
            highlight = Missing.NoActions in missing,
            modifier = anchor("addAction"),
            onAdd = { a -> onUpdate { copy(actions = actions + a) } },
        )
    }

    Spacer(Modifier.height(20.dp))
    EditorSettings(editing, onUpdate)
}

@Composable
private fun EditorSettings(editing: EditingRule, onUpdate: (EditingRule.() -> EditingRule) -> Unit) {
    SectionHeader(stringResource(R.string.automation_section_settings))

    // Cooldown: «Не чаще, чем раз в 60 с»
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.auto_ui_cooldown), fontSize = EDITOR_TEXT, color = TextPrimary, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(12.dp))
        // The field owns its text: binding it to cooldownSeconds.toString() made an
        // empty field unrepresentable, so Backspace on the last digit was reverted
        // and the caret jumped to the start (#163). Empty commits as 0.
        var cooldownText by remember(editing.id) {
            mutableStateOf(editing.cooldownSeconds.toString())
        }
        EditorField(
            value = cooldownText,
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }
                cooldownText = digits
                onUpdate { copy(cooldownSeconds = digits.toIntOrNull() ?: 0) }
            },
            // Frozen while the draft is [EditingRule.saving]: onUpdate is a
            // no-op then, and without this the field's own remembered text
            // would still change, diverging from the frozen snapshot.
            enabled = !editing.saving,
            keyboardType = KeyboardType.Number,
            centered = true,
            modifier = Modifier.width(96.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.auto_ui_unit_s), fontSize = EDITOR_TEXT, color = TextSecondary)
    }
    Spacer(Modifier.height(4.dp))

    SettingRow(stringResource(R.string.automation_setting_park_only)) {
        Switch(
            checked = editing.requirePark,
            onCheckedChange = { v -> onUpdate { copy(requirePark = v) } },
            colors = bydSwitchColors(),
        )
    }
    SettingRow(stringResource(R.string.automation_setting_confirm_before)) {
        Switch(
            checked = editing.confirmBeforeExecute,
            onCheckedChange = { v -> onUpdate { copy(confirmBeforeExecute = v) } },
            colors = bydSwitchColors(),
        )
    }
    SettingRow(stringResource(R.string.automation_setting_once_per_trip)) {
        Switch(
            checked = editing.fireOncePerTrip,
            onCheckedChange = { v -> onUpdate { copy(fireOncePerTrip = v) } },
            colors = bydSwitchColors(),
        )
    }
    // Play chime once when the rule fires
    SettingRow(stringResource(R.string.automation_setting_play_sound)) {
        Switch(
            checked = editing.playSound,
            onCheckedChange = { v -> onUpdate { copy(playSound = v) } },
            colors = bydSwitchColors(),
        )
    }
}

/**
 * Test run, what is still missing and the closing buttons in one line. [stacked] is for one column: the warning
 * above the buttons; the test run then ends the scrolled column, so the footer stays low.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorFooter(
    editing: EditingRule,
    error: String?,
    reason: String?,
    stacked: Boolean,
    canTest: Boolean,
    canShare: Boolean,
    complete: Boolean,
    onTestRun: () -> Unit,
    onCancel: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    @Composable
    fun Closing() {
        OutlinedEditorButton(stringResource(R.string.automation_cancel_button), onClick = onCancel)
        OutlinedEditorButton(stringResource(R.string.automation_share_button), enabled = canShare, onClick = onShare)
        Button(
            onClick = onSave,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (complete) AccentGreen else CardSurfaceElevated,
                contentColor = if (complete) NavyDark else TextSecondary,
            ),
            shape = FIELD_SHAPE,
            enabled = !editing.saving,
        ) { Text(stringResource(R.string.automation_save_button), fontSize = EDITOR_TEXT, fontWeight = FontWeight.SemiBold) }
    }
    if (stacked) {
        Column(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (error ?: reason)?.let { FooterLine(it, isError = error != null) }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) { Closing() }
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TestRunButton(canTest, onTestRun, Modifier.widthIn(max = 420.dp).padding(end = 16.dp))
        Row(Modifier.weight(1f).padding(end = 12.dp), horizontalArrangement = Arrangement.End) {
            (error ?: reason)?.let { FooterLine(it, isError = error != null) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Closing() }
    }
}

/** «Тестовый запуск»: every action now, as if the conditions had matched. */
@Composable
internal fun TestRunButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        OutlinedEditorButton(
            stringResource(R.string.automation_test_run_button),
            enabled = enabled,
            leadingIcon = Icons.Outlined.PlayArrow,
            onClick = onClick,
        )
        Text(
            stringResource(R.string.automation_test_run_hint),
            fontSize = 14.sp, color = TextSecondary, lineHeight = 18.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** What is still missing, or why the last save was refused. */
@Composable
private fun FooterLine(text: String, isError: Boolean) {
    val color = if (isError) SocRed else AccentOrange
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.WarningAmber, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = EDITOR_TEXT, lineHeight = 22.sp, color = color)
    }
}
