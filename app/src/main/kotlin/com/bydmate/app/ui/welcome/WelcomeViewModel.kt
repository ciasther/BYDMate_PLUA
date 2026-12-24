package com.bydmate.app.ui.welcome

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bydmate.app.R
import com.bydmate.app.data.autoservice.AdbOnDeviceClient
import com.bydmate.app.data.local.HistoryImporter
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.settings.RegionalPreset
import com.bydmate.app.data.settings.VoiceLanguageSwitcher
import com.bydmate.app.service.TrackingService
import com.bydmate.app.util.appLocalizedContext
import com.bydmate.app.util.applyAppLanguage
import com.bydmate.app.voice.VoiceLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WelcomeUiState(
    val step: Int = 1,
    val language: String = "ru",
    val batteryCapacity: String = SettingsRepository.DEFAULT_BATTERY_CAPACITY,
    val currency: String = SettingsRepository.DEFAULT_CURRENCY,
    val currencySymbol: String = "BYN",
    /** True once the user picked a currency; language changes stop overriding it. */
    val currencyTouched: Boolean = false,
    val homeTariff: String = SettingsRepository.DEFAULT_HOME_TARIFF,
    val dcTariff: String = SettingsRepository.DEFAULT_DC_TARIFF,
    /** True once the user typed a tariff; language changes stop overriding both. */
    val tariffTouched: Boolean = false,
    val isLoading: Boolean = false,
    val importStatus: String? = null,
    val isComplete: Boolean = false,
    /** True when the user chose to open the assistant setup wizard right after Welcome. */
    val openAssistantSetup: Boolean = false,
    val adbCheck: AdbCheck = AdbCheck.NotChecked,
)

/** State of the wizard's advisory ADB check. */
enum class AdbCheck { NotChecked, Checking, Failed, Ok }

@HiltViewModel
class WelcomeViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val localePreferences: LocalePreferences,
    private val historyImporter: HistoryImporter,
    private val adbClient: AdbOnDeviceClient,
    private val voiceLanguageSwitcher: VoiceLanguageSwitcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        WelcomeUiState().withLanguage(localePreferences.getLanguage() ?: "ru")
    )
    val uiState: StateFlow<WelcomeUiState> = _uiState.asStateFlow()

    private var regionJob: Job? = null

    fun setBatteryCapacity(value: String) = _uiState.update { it.copy(batteryCapacity = value) }
    fun setHomeTariff(value: String) = _uiState.update { it.copy(homeTariff = value, tariffTouched = true) }
    fun setDcTariff(value: String) = _uiState.update { it.copy(dcTariff = value, tariffTouched = true) }

    fun setCurrency(code: String) {
        val currency = findCurrency(code)
        _uiState.update {
            it.copy(currency = currency.code, currencySymbol = currency.symbol, currencyTouched = true)
        }
    }

    /** Sets a user-typed custom currency symbol (trimmed and capped to [SettingsRepository.CUSTOM_CURRENCY_MAX_CHARS]). */
    fun setCustomCurrency(text: String) {
        val symbol = text.trim().take(SettingsRepository.CUSTOM_CURRENCY_MAX_CHARS)
        if (symbol.isEmpty()) return
        _uiState.update {
            it.copy(
                currency = SettingsRepository.CUSTOM_CURRENCY_CODE,
                currencySymbol = symbol,
                currencyTouched = true,
            )
        }
    }

    /** Applies the language right away, together with its region, so the following wizard steps render in it. */
    fun setLanguage(lang: String) {
        val previous = _uiState.value.language
        applyAppLanguage(appContext, localePreferences, lang)
        _uiState.update { it.withLanguage(lang) }
        applyRegion(RegionalPreset.forLanguage(lang), RegionalPreset.forLanguage(previous))
    }

    /** Units and assistant language of the region; leaving a region brings the default assistant language back. */
    private fun applyRegion(preset: RegionalPreset?, previous: RegionalPreset?) {
        if (preset == null && previous == null) return
        val earlier = regionJob
        regionJob = viewModelScope.launch {
            earlier?.join()
            if (preset != null) {
                settingsRepository.setStrings(mapOf(
                    SettingsRepository.KEY_UNITS to SettingsRepository.DEFAULT_UNITS,
                    SettingsRepository.KEY_PRESSURE_UNIT to SettingsRepository.DEFAULT_PRESSURE_UNIT,
                ))
            }
            voiceLanguageSwitcher.switch((preset?.voiceLanguage ?: VoiceLanguage.RU).code)
        }
    }

    /**
     * One connect to the on-device adbd. No daemon spawn here: the service does that once the
     * wizard ends. May block up to 60 s while DiLink shows its own «Allow debugging» dialog.
     */
    fun checkAdb() {
        if (_uiState.value.adbCheck == AdbCheck.Checking) return
        _uiState.update { it.copy(adbCheck = AdbCheck.Checking) }
        viewModelScope.launch {
            val ok = adbClient.connect().isSuccess
            if (!ok) Log.i(TAG, "ADB check failed: ${adbClient.lastConnectFailure()}")
            _uiState.update { it.copy(adbCheck = if (ok) AdbCheck.Ok else AdbCheck.Failed) }
        }
    }

    /** Moves the wizard by [delta] steps, clamped to 1..[TOTAL_STEPS]. */
    fun moveStep(delta: Int) = _uiState.update { it.copy(step = (it.step.toLong() + delta).coerceIn(1L, TOTAL_STEPS.toLong()).toInt()) }

    fun startBydMate(openAssistantSetup: Boolean = false) {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            // @ApplicationContext is not localized — resolve status strings via the app-selected language.
            val ctx = appContext.appLocalizedContext()
            _uiState.update { it.copy(isLoading = true, importStatus = ctx.getString(R.string.welcome_saving_settings_status)) }

            regionJob?.join()

            // Save all settings
            val state = _uiState.value
            settingsRepository.setString(SettingsRepository.KEY_BATTERY_CAPACITY, state.batteryCapacity)
            if (state.currency == SettingsRepository.CUSTOM_CURRENCY_CODE) {
                settingsRepository.setCustomCurrency(state.currencySymbol)
            } else {
                settingsRepository.setString(SettingsRepository.KEY_CURRENCY, state.currency)
            }
            settingsRepository.setString(SettingsRepository.KEY_HOME_TARIFF, state.homeTariff)
            settingsRepository.setString(SettingsRepository.KEY_DC_TARIFF, state.dcTariff)

            // Detect upgrade vs fresh install
            val isUpgrade = historyImporter.hasTrips()

            _uiState.update {
                it.copy(importStatus = if (isUpgrade)
                    ctx.getString(R.string.welcome_updating_data_status)
                else
                    ctx.getString(R.string.welcome_importing_trips_status))
            }

            if (isUpgrade) {
                historyImporter.deduplicateWithExisting()
            }
            historyImporter.runSync()

            // Mark setup complete
            settingsRepository.setSetupCompleted()

            // Start tracking service
            TrackingService.start(appContext, com.bydmate.app.service.AutostartTrace.TRIGGER_WELCOME)

            _uiState.update {
                it.copy(
                    isLoading = false,
                    isComplete = true,
                    openAssistantSetup = openAssistantSetup,
                )
            }
        }
    }

    companion object {
        const val TOTAL_STEPS = 4
        private const val TAG = "Welcome"

        private fun findCurrency(code: String): SettingsRepository.Currency =
            SettingsRepository.resolveCurrency(code)
    }
}
