package com.bydmate.app.voice.answers

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.vehicle.DriveMode
import com.bydmate.app.domain.BatteryThresholds
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VehicleQuestionStatus

/** Speed, gear, cruise control, drive mode, the 12 V battery and the key fob. */
internal object DrivingAnswers {

    fun answer(q: VehicleQuestion, d: DiParsData, uk: Boolean): String? = when (q) {
        VehicleQuestion.SPEED -> speed(d.speed, uk)
        VehicleQuestion.GEAR -> gear(d.gear, uk)
        VehicleQuestion.CRUISE -> cruise(d.cruiseMode, uk)
        VehicleQuestion.DRIVE_MODE -> driveMode(null, d, uk)
        VehicleQuestion.VOLTAGE_12V -> voltage(d.voltage12v, uk)
        VehicleQuestion.KEY_BATTERY -> keyBattery(d.keyBatteryStatus, uk)
        else -> null
    }

    private fun speed(kmh: Int?, uk: Boolean): String? = when {
        kmh == null || kmh !in 0..MAX_SPEED -> null
        kmh == 0 -> if (uk) "Авто стоїть." else "Auto stoi."
        uk -> "Швидкість ${AnswerWords.km(kmh, true)} на годину."
        else -> "Prędkość ${AnswerWords.km(kmh, false)} na godzinę."
    }

    private fun gear(gear: Int?, uk: Boolean): String? = when (gear) {
        1 -> if (uk) "Передача P, паркування." else "Bieg P, parkowanie."
        2 -> if (uk) "Передача R, задній хід." else "Bieg R, wsteczny."
        3 -> if (uk) "Передача N, нейтраль." else "Bieg N, luz."
        4 -> if (uk) "Передача D, рух уперед." else "Bieg D, jazda do przodu."
        else -> null
    }

    private fun cruise(mode: Int?, uk: Boolean): String? = when (mode) {
        in CRUISE_ON -> if (uk) "Круїз-контроль увімкнено." else "Tempomat jest włączony."
        CRUISE_OFF -> if (uk) "Круїз-контроль вимкнено." else "Tempomat jest wyłączony."
        else -> null
    }

    /** [target] is the mode the car really holds; without it the snapshot's coarser field answers. */
    fun driveMode(target: Int?, d: DiParsData, uk: Boolean): String? {
        if (target == DriveMode.TARGET_FLOTATION) {
            return if (uk) "Авто в аварійному режимі плавання." else "Auto jest w awaryjnym trybie pływania."
        }
        val mode = DriveMode.entries.firstOrNull { it.value == target } ?: snapshotMode(d.driveMode) ?: return null
        val name = MODE_NAMES.getValue(mode)
        return if (uk) "Режим їзди: ${name.second}." else "Tryb jazdy: ${name.first}."
    }

    private fun snapshotMode(raw: Int?): DriveMode? = when (raw) {
        1 -> DriveMode.ECO
        2 -> DriveMode.SPORT
        3 -> DriveMode.NORMAL
        4 -> DriveMode.SNOW
        else -> null
    }

    fun voltage(volts: Double?, uk: Boolean): String? {
        val v = volts?.takeIf { it.isFinite() && it > 0 } ?: return null
        val said = VehicleQuestionStatus.decimal(v)
        val note = when {
            v < BatteryThresholds.V12_CRIT -> if (uk) " Це дуже мало." else " To bardzo mało."
            v < BatteryThresholds.V12_WARN -> if (uk) " Це трохи замало." else " To trochę za mało."
            else -> ""
        }
        return (if (uk) "Напруга акумулятора 12 вольт: $said вольта." else "Napięcie akumulatora 12 woltów: $said wolta.") + note
    }

    /** 0 = fine, anything above = low. */
    private fun keyBattery(status: Int?, uk: Boolean): String? = when {
        status == null || status < 0 -> null
        status == 0 -> if (uk) "Батарейка в ключі в порядку." else "Bateria w pilocie jest w porządku."
        uk -> "Батарейка в ключі сідає, варто замінити."
        else -> "Bateria w pilocie jest słaba, warto ją wymienić."
    }

    private val CRUISE_ON = 3..7
    private const val CRUISE_OFF = 2
    private const val MAX_SPEED = 300

    private val MODE_NAMES = mapOf(
        DriveMode.NORMAL to ("normalny" to "звичайний"),
        DriveMode.ECO to ("ekonomiczny" to "економічний"),
        DriveMode.SPORT to ("sportowy" to "спортивний"),
        DriveMode.SNOW to ("śnieg" to "сніг"),
        DriveMode.SAND to ("piasek" to "пісок"),
        DriveMode.MUD to ("błoto" to "багно"),
        DriveMode.MOUNTAIN to ("góry" to "гори"),
        DriveMode.ROCK to ("skały" to "скелі"),
        DriveMode.SMART to ("inteligentny" to "розумний"),
    )
}
