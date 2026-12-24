package com.bydmate.app.voice

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.ui.tech.remainKwhForDisplay
import com.bydmate.app.voice.answers.SnapshotAnswers
import java.util.Locale
import kotlin.math.roundToInt

/** Answers of the status questions, Polish and Ukrainian only. A reading the car does not give is null. */
internal object VehicleQuestionStatus {

    fun answer(q: VehicleQuestion, d: DiParsData?, language: VoiceLanguage): String? {
        if (d == null || (language != VoiceLanguage.PL && language != VoiceLanguage.UK)) return null
        val uk = language == VoiceLanguage.UK
        return when (q) {
            VehicleQuestion.MILEAGE -> mileage(d, uk)
            VehicleQuestion.BATTERY_TEMP -> batteryTemp(d, uk)
            VehicleQuestion.CHARGING -> charging(d, uk)
            VehicleQuestion.ENERGY_KWH -> energy(d, uk)
            VehicleQuestion.WORK_MODE -> workMode(d, uk)
            else -> SnapshotAnswers.answer(q, d, uk)
        }
    }

    internal fun decimal(v: Double): String = String.format(Locale.ROOT, "%.1f", v).replace('.', ',')

    private fun mileage(d: DiParsData, uk: Boolean): String? {
        val km = d.mileage?.takeIf { it.isFinite() && it > 0 }?.roundToInt() ?: return null
        return if (uk) {
            "Пробіг $km ${VehicleQuestion.plural(km, "кілометр", "кілометри", "кілометрів")}."
        } else {
            "Przebieg wynosi $km ${VehicleQuestion.plPlural(km, "kilometr", "kilometry", "kilometrów")}."
        }
    }

    private fun batteryTemp(d: DiParsData, uk: Boolean): String? {
        val t = d.avgBatTemp?.takeIf { it in -40..100 } ?: return null
        return if (uk) "Температура батареї ${VehicleQuestion.ukDegrees(t)}." else "Temperatura baterii to ${VehicleQuestion.plDegrees(t)}."
    }

    /** Gun 1 = not plugged; 0 is the cold-start sentinel (see NativeParsReader), so it answers nothing. */
    private fun charging(d: DiParsData, uk: Boolean): String? = when {
        d.chargeGunState == 1 -> if (uk) "Авто не підключене до зарядки." else "Auto nie jest podłączone do ładowarki."
        (d.chargeGunState ?: 0) < 2 -> null
        d.chargingStatus == 1 -> if (uk) "Зарядку підключено, але заряджання не триває." else "Ładowarka jest podłączona, ale ładowanie nie trwa."
        d.chargingStatus == 2 -> if (uk) "Авто зараз заряджається." else "Auto się teraz ładuje."
        else -> null
    }

    private fun energy(d: DiParsData, uk: Boolean): String? {
        val kwh = remainKwhForDisplay(d.batteryRemainKwh, d.soc)?.takeIf { it.isFinite() && it > 0 } ?: return null
        return if (uk) "У батареї залишилось ${decimal(kwh)} кіловат-години." else "W baterii zostało ${decimal(kwh)} kilowatogodziny."
    }

    private fun workMode(d: DiParsData, uk: Boolean): String? = when (d.workMode) {
        1 -> if (uk) "Режим роботи: електричний." else "Tryb napędu: elektryczny."
        2 -> if (uk) "Режим роботи: примусовий електричний." else "Tryb napędu: wymuszony elektryczny."
        3 -> if (uk) "Режим роботи: гібридний." else "Tryb napędu: hybrydowy."
        else -> null
    }
}
