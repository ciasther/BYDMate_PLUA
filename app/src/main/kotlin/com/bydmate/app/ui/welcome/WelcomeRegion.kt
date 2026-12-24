package com.bydmate.app.ui.welcome

import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.settings.RegionalPreset

/** Starting home and fast-charging prices per kWh offered on the tariff step; the user corrects them to the real ones. */
private fun startTariffs(preset: RegionalPreset?): Pair<String, String> = when (preset) {
    RegionalPreset.POLAND -> "1.00" to "2.69"
    RegionalPreset.UKRAINE -> "4.32" to "25.00"
    null -> SettingsRepository.DEFAULT_HOME_TARIFF to SettingsRepository.DEFAULT_DC_TARIFF
}

/** Follows the language with currency and tariffs until the user picks their own: Chinese implies CNY. */
internal fun WelcomeUiState.withLanguage(lang: String): WelcomeUiState {
    val preset = RegionalPreset.forLanguage(lang)
    val code = if (lang == "zh") "CNY" else preset?.currency ?: SettingsRepository.DEFAULT_CURRENCY
    val money = SettingsRepository.resolveCurrency(code)
    val (home, dc) = startTariffs(preset)
    return copy(
        language = lang,
        currency = if (currencyTouched) currency else money.code,
        currencySymbol = if (currencyTouched) currencySymbol else money.symbol,
        homeTariff = if (tariffTouched) homeTariff else home,
        dcTariff = if (tariffTouched) dcTariff else dc,
    )
}
