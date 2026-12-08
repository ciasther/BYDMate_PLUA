package com.bydmate.app.voice

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.ui.tech.remainKwhForDisplay
import java.util.Locale
import kotlin.math.roundToInt

/** Answers of the status questions, Polish and Ukrainian only. A reading the car does not give is null. */
internal object VehicleQuestionStatus {

    private enum class Kind(val closed: IntRange, val open: IntRange) {
        HINGE(0..0, 1..1),
        PANE(0..0, 1..100),
        HATCH(2..2, 1..3),
    }

    private class Panel(val pl: String, val uk: String, value: Int?, kind: Kind) {
        val isOpen: Boolean? = when (value) {
            null -> null
            in kind.closed -> false
            in kind.open -> true
            else -> null
        }
    }

    fun answer(q: VehicleQuestion, d: DiParsData?, language: VoiceLanguage): String? {
        if (d == null || (language != VoiceLanguage.PL && language != VoiceLanguage.UK)) return null
        val uk = language == VoiceLanguage.UK
        return when (q) {
            VehicleQuestion.TIRE_PRESSURE -> tires(d, uk)
            VehicleQuestion.ALL_CLOSED -> allClosed(d, uk)
            VehicleQuestion.MILEAGE -> mileage(d, uk)
            VehicleQuestion.BATTERY_TEMP -> batteryTemp(d, uk)
            VehicleQuestion.CHARGING -> charging(d, uk)
            VehicleQuestion.ENERGY_KWH -> energy(d, uk)
            VehicleQuestion.WORK_MODE -> workMode(d, uk)
            else -> null
        }
    }

    internal fun decimal(v: Double): String = String.format(Locale.ROOT, "%.1f", v).replace('.', ',')

    private fun tires(d: DiParsData, uk: Boolean): String? {
        val bar = listOf(d.tirePressFL, d.tirePressFR, d.tirePressRL, d.tirePressRR)
            .map { kpa -> kpa?.takeIf { it > 0 }?.let { decimal(it / 100.0) } ?: return null }
        return if (uk) {
            "Тиск у шинах: ліва передня ${bar[0]}, права передня ${bar[1]}, ліва задня ${bar[2]}, права задня ${bar[3]} бара."
        } else {
            "Ciśnienie w oponach: lewa przednia ${bar[0]}, prawa przednia ${bar[1]}, lewa tylna ${bar[2]}, prawa tylna ${bar[3]} bara."
        }
    }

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

    private fun allClosed(d: DiParsData, uk: Boolean): String? {
        val panels = listOf(
            Panel("lewe przednie drzwi", "ліві передні двері", d.doorFL, Kind.HINGE),
            Panel("prawe przednie drzwi", "праві передні двері", d.doorFR, Kind.HINGE),
            Panel("lewe tylne drzwi", "ліві задні двері", d.doorRL, Kind.HINGE),
            Panel("prawe tylne drzwi", "праві задні двері", d.doorRR, Kind.HINGE),
            Panel("lewa przednia szyba", "ліве переднє вікно", d.windowFL, Kind.PANE),
            Panel("prawa przednia szyba", "праве переднє вікно", d.windowFR, Kind.PANE),
            Panel("lewa tylna szyba", "ліве заднє вікно", d.windowRL, Kind.PANE),
            Panel("prawa tylna szyba", "праве заднє вікно", d.windowRR, Kind.PANE),
            Panel("szyberdach", "люк", d.sunroof, Kind.PANE),
            Panel("bagażnik", "багажник", d.trunk, Kind.HATCH),
            Panel("maska", "капот", d.hood, Kind.HINGE),
        )
        if (panels.any { it.isOpen == null }) return null
        val open = panels.filter { it.isOpen == true }.joinToString(", ") { if (uk) it.uk else it.pl }
        return when {
            open.isNotEmpty() -> if (uk) "Не все зачинено. Відчинено: $open." else "Nie wszystko jest zamknięte. Otwarte: $open."
            uk -> "Все зачинено."
            else -> "Wszystko jest zamknięte."
        }
    }
}
