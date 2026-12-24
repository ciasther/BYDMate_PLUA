package com.bydmate.app.ui.welcome

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.Role
import com.bydmate.app.ui.components.AppAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import com.bydmate.app.R
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bydmate.app.data.autoservice.AdbRestoreManager
import com.bydmate.app.ui.components.AdbEnableSteps
import com.bydmate.app.ui.settings.CurrencyPicker
import com.bydmate.app.ui.setup.SetupGhostButton
import com.bydmate.app.ui.setup.SetupPrimaryButton
import com.bydmate.app.ui.setup.isNarrowWindow
import com.bydmate.app.ui.theme.*

@Composable
fun WelcomeScreen(
    viewModel: WelcomeViewModel = hiltViewModel(),
    onComplete: (openAssistantSetup: Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.isComplete) {
        if (state.isComplete) onComplete(state.openAssistantSetup)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyDark, NavyDeep)))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.plua_start_welcome_title),
            color = AccentGreen,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            stringResource(R.string.welcome_step_indicator, state.step, WelcomeViewModel.TOTAL_STEPS),
            color = TextSecondary,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(16.dp))

        when {
            state.isLoading -> SavingStatus(state)
            state.step == 1 -> LanguageStep(state, viewModel)
            state.step == 2 -> TariffStep(state, viewModel)
            state.step == 3 -> AdbStep(state, viewModel)
            else -> AutoStartStep(viewModel)
        }
    }
}

@Composable
private fun SavingStatus(state: WelcomeUiState) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize(),
    ) {
        CircularProgressIndicator(color = AccentGreen)
        Spacer(modifier = Modifier.height(8.dp))
        Text(state.importStatus ?: stringResource(R.string.welcome_loading_default), color = TextSecondary, fontSize = 16.sp)
    }
}

/** Back, skip (straight to the assistant setup) and next. */
@Composable
private fun StepNavigation(viewModel: WelcomeViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SetupGhostButton(
            text = stringResource(R.string.welcome_back_button),
            onClick = { viewModel.moveStep(-1) },
            modifier = Modifier.weight(1f),
        )
        SetupGhostButton(
            text = stringResource(R.string.setup_skip),
            onClick = { viewModel.startBydMate(openAssistantSetup = true) },
            modifier = Modifier.weight(1f),
        )
        SetupPrimaryButton(
            text = stringResource(R.string.welcome_next_button),
            onClick = { viewModel.moveStep(1) },
            modifier = Modifier.weight(1f),
        )
    }
}

/** Two columns side by side, one below the other in a narrow window; the buttons always stay in view. */
@Composable
private fun StepColumns(
    left: @Composable ColumnScope.() -> Unit,
    right: @Composable ColumnScope.() -> Unit,
    navigation: @Composable () -> Unit,
) {
    val gap = Arrangement.spacedBy(12.dp)
    if (isNarrowWindow()) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = gap) {
            Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = gap) {
                left()
                right()
            }
            navigation()
        }
    } else {
        Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = gap,
                content = left,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = gap) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = gap,
                    content = right,
                )
                navigation()
            }
        }
    }
}

@Composable
private fun TariffStep(state: WelcomeUiState, viewModel: WelcomeViewModel) {
    StepColumns(
        left = {
            SectionCard(stringResource(R.string.welcome_battery_section_title)) {
                WelcomeTextField(
                    label = stringResource(R.string.settings_battery_capacity_label),
                    value = state.batteryCapacity,
                    onValueChange = { viewModel.setBatteryCapacity(it) }
                )
                Text(
                    stringResource(R.string.welcome_battery_capacity_hint),
                    color = TextMuted,
                    fontSize = 16.sp
                )
            }

            SectionCard(stringResource(R.string.settings_app_currency_label)) {
                CurrencyPicker(
                    currencyCode = state.currency,
                    currencySymbol = state.currencySymbol,
                    onSelectCurrency = { viewModel.setCurrency(it) },
                    onSaveCustomCurrency = { viewModel.setCustomCurrency(it) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        right = {
            SectionCard(stringResource(R.string.welcome_tariff_section_title)) {
                WelcomeTextField(
                    label = stringResource(R.string.welcome_tariff_home_label, state.currencySymbol),
                    value = state.homeTariff,
                    onValueChange = { viewModel.setHomeTariff(it) }
                )
                WelcomeTextField(
                    label = stringResource(R.string.welcome_tariff_dc_label, state.currencySymbol),
                    value = state.dcTariff,
                    onValueChange = { viewModel.setDcTariff(it) }
                )
            }
        },
        navigation = { StepNavigation(viewModel) },
    )
}

@Composable
private fun AdbStep(state: WelcomeUiState, viewModel: WelcomeViewModel) {
    var helpOpen by remember { mutableStateOf(false) }

    StepColumns(
        left = {
            SectionCard(stringResource(R.string.welcome_adb_title)) {
                Text(stringResource(R.string.welcome_adb_intro), color = TextSecondary, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(4.dp))
                AdbEnableSteps()
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.welcome_adb_gives), color = TextMuted, fontSize = 16.sp)
            }
        },
        right = {
            SectionCard(stringResource(R.string.welcome_adb_check_title)) {
                val (dotColor, stateText) = when (state.adbCheck) {
                    AdbCheck.Ok -> AccentGreen to stringResource(R.string.welcome_adb_state_ok)
                    AdbCheck.Failed -> SocRed to stringResource(R.string.welcome_adb_state_failed)
                    else -> TextMuted to stringResource(R.string.welcome_adb_state_not_checked)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(dotColor))
                    Text(stateText, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                if (state.adbCheck == AdbCheck.Ok) {
                    Text(stringResource(R.string.welcome_adb_ok_hint), color = TextSecondary, fontSize = 16.sp)
                } else {
                    Button(
                        onClick = { viewModel.checkAdb() },
                        enabled = state.adbCheck != AdbCheck.Checking,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentBlue,
                            disabledContainerColor = AccentBlue
                        )
                    ) {
                        if (state.adbCheck == AdbCheck.Checking) {
                            CircularProgressIndicator(
                                color = NavyDark,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.welcome_adb_checking), color = NavyDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                stringResource(
                                    if (state.adbCheck == AdbCheck.Failed) R.string.welcome_adb_check_again_button
                                    else R.string.welcome_adb_check_button
                                ),
                                color = NavyDark, fontSize = 16.sp, fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(stringResource(R.string.welcome_adb_check_hint), color = TextMuted, fontSize = 16.sp)
                }
            }

            // Restore runs on wireless debugging, which Android 10 does not have: nothing to explain there.
            if (AdbRestoreManager.isSupportedOn(Build.VERSION.SDK_INT)) {
                SectionCard(stringResource(R.string.welcome_adb_instruction_title)) {
                    OutlinedButton(
                        onClick = { helpOpen = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(stringResource(R.string.welcome_adb_instruction_button), color = TextSecondary, fontSize = 16.sp)
                    }
                }
            }
        },
        // «Далее» stays enabled: the check is advisory, the user may skip it.
        navigation = { StepNavigation(viewModel) },
    )

    // Same long explanation as the Settings ADB-restore help.
    if (helpOpen) {
        AppAlertDialog(
            onDismissRequest = { helpOpen = false },
            containerColor = CardSurface,
            title = {
                Text(stringResource(R.string.settings_adb_restore_help_title), color = TextPrimary)
            },
            text = {
                Text(
                    stringResource(R.string.settings_adb_restore_help_body),
                    color = TextSecondary, fontSize = 16.sp, lineHeight = 22.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { helpOpen = false }) {
                    Text(stringResource(R.string.nav_autostart_dialog_button), color = AccentGreen, fontSize = 16.sp)
                }
            },
        )
    }
}

@Composable
private fun AutoStartStep(viewModel: WelcomeViewModel) {
    val context = LocalContext.current

    StepColumns(
        left = {
            val openSettingsError = stringResource(R.string.welcome_autostart_open_settings_error)
            SectionCard(stringResource(R.string.welcome_autostart_step_title)) {
                Text(
                    stringResource(R.string.welcome_autostart_step_description),
                    color = TextSecondary,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.welcome_autostart_instruction_1), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.welcome_autostart_instruction_2), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.welcome_autostart_instruction_3), color = AccentGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Button(
                    onClick = {
                        val opened = runCatching {
                            val intent = Intent(Intent.ACTION_MAIN).apply {
                                setClassName(
                                    "com.byd.appstartmanagement",
                                    "com.byd.appstartmanagement.frame.AppStartManagement"
                                )
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }.isSuccess
                        if (!opened) {
                            runCatching {
                                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = android.net.Uri.parse("package:${context.packageName}")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(fallback)
                            }
                            Toast.makeText(
                                context,
                                openSettingsError,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                ) {
                    Text(stringResource(R.string.welcome_autostart_open_settings_button), color = NavyDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    stringResource(R.string.welcome_autostart_off_note),
                    color = TextMuted,
                    fontSize = 16.sp
                )
                Text(
                    stringResource(R.string.welcome_autostart_apk_update_warning),
                    color = SocYellow,
                    fontSize = 16.sp
                )
            }
        },
        right = {
            SectionCard(stringResource(R.string.welcome_autostart_dilink_section_title)) {
                Text(
                    stringResource(R.string.welcome_autostart_dilink_hint),
                    color = TextSecondary,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(stringResource(R.string.welcome_autostart_dilink_instruction), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(modifier = Modifier.height(2.dp))
                val dilinkCommand = "打开应用com.bydmate.app"
                var copied by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, AccentGreen, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("DiLink+ command", dilinkCommand))
                            copied = true
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dilinkCommand, color = AccentGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(
                                if (copied) R.string.welcome_autostart_command_copied_toast else R.string.plua_start_tap_to_copy,
                            ),
                            color = TextSecondary,
                            fontSize = 16.sp,
                        )
                    }
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.welcome_autostart_command_explanation),
                    color = TextMuted,
                    fontSize = 16.sp
                )
            }
        },
        navigation = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SetupGhostButton(
                    text = stringResource(R.string.welcome_back_button),
                    onClick = { viewModel.moveStep(-1) },
                )
                SetupGhostButton(
                    text = stringResource(R.string.welcome_finish_done),
                    onClick = { viewModel.startBydMate(openAssistantSetup = false) },
                )
                SetupPrimaryButton(
                    text = stringResource(R.string.welcome_setup_assistant),
                    onClick = { viewModel.startBydMate(openAssistantSetup = true) },
                    modifier = Modifier.weight(1f),
                )
            }
        },
    )
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun WelcomeTextField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 16.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = AccentGreen,
            unfocusedBorderColor = CardBorder,
            focusedLabelColor = AccentGreen,
            unfocusedLabelColor = TextSecondary,
            cursorColor = AccentGreen
        )
    )
}
