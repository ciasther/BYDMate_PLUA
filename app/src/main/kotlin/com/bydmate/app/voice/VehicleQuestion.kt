package com.bydmate.app.voice

import com.bydmate.app.data.local.entity.TripEntity
import com.bydmate.app.data.remote.DiParsData
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A read question of the built-in dictionary (`ASK <id>`), answered from the car's own readings
 * without the agent. [answer] is the short sentence to say in the assistant language, or null when the car does
 * not report the value: the phrase then goes to the agent like an unrecognized one. Pure.
 */
enum class VehicleQuestion(val id: String) {
    OUTSIDE_TEMP("outside_temp"),
    CABIN_TEMP("cabin_temp"),
    SOC("soc"),
    RANGE("range"),
    AC_TEMP("ac_temp"),
    FUEL_PERCENT("fuel_percent"),
    FUEL_RANGE("fuel_range"),
    EV_RANGE("ev_range"),
    TIRE_PRESSURE("tire_pressure"),
    MILEAGE("mileage"),
    BATTERY_TEMP("battery_temp"),
    CHARGING("charging"),
    ENERGY_KWH("energy_kwh"),
    ALL_CLOSED("all_closed"),
    WORK_MODE("work_mode"),
    LAST_TRIP_DISTANCE("last_trip_distance"),
    LAST_TRIP_CONSUMPTION("last_trip_consumption"),
    LAST_TRIP_SUMMARY("last_trip_summary"),
    DISTANCE_TODAY("distance_today"),
    DISTANCE_WEEK("distance_week"),
    DISTANCE_MONTH("distance_month"),
    TRIP_COST_MONTH("trip_cost_month"),
    LAST_CHARGE_COST("last_charge_cost"),
    LAST_CHARGE_KWH("last_charge_kwh"),
    LAST_CHARGE_WHEN("last_charge_when"),
    CHARGE_COST_MONTH("charge_cost_month"),
    CLIMATE_STATE("climate_state"),
    FAN_LEVEL("fan_level"),
    SEATS_STATE("seats_state"),
    WHEEL_HEAT_STATE("wheel_heat_state"),
    LIGHTS_STATE("lights_state"),
    LOCKED("locked"),
    WINDOWS_STATE("windows_state"),
    SPEED("speed"),
    GEAR("gear"),
    DRIVE_MODE("drive_mode"),
    CRUISE("cruise"),
    SEATBELTS("seatbelts"),
    TIRE_TEMP("tire_temp"),
    TIRE_FL("tire_fl"),
    TIRE_FR("tire_fr"),
    TIRE_RL("tire_rl"),
    TIRE_RR("tire_rr"),
    VOLTAGE_12V("voltage_12v"),
    BATTERY_HEALTH("battery_health"),
    KEY_BATTERY("key_battery"),
    CHARGE_POWER("charge_power"),
    CHARGE_TIME("charge_time"),
    CONSUMPTION_NOW("consumption_now"),
    CONSUMPTION_AVG("consumption_avg"),
    TRIP_NOW("trip_now"),
    FAULTS("faults"),
    SERVICE_DUE("service_due"),
    AIR_QUALITY("air_quality"),
    NOW_PLAYING("now_playing"),
    NAV_ETA("nav_eta"),
    NAV_NEXT("nav_next"),
    NAV_LIMIT("nav_limit"),
    CAN_REACH("can_reach"),
    CAR_REPORT("car_report"),
    TIME_NOW("time_now"),
    DATE_TODAY("date_today");

    val isTrip: Boolean get() = this == LAST_TRIP_DISTANCE || this == LAST_TRIP_CONSUMPTION || this == LAST_TRIP_SUMMARY

    /** Answered from the trip and charge history ([VoiceHistory]), Polish and Ukrainian only. */
    val isHistory: Boolean
        get() = when (this) {
            DISTANCE_TODAY, DISTANCE_WEEK, DISTANCE_MONTH, TRIP_COST_MONTH,
            LAST_CHARGE_COST, LAST_CHARGE_KWH, LAST_CHARGE_WHEN, CHARGE_COST_MONTH -> true
            else -> false
        }

    /** [rangeKm] is the estimate the dashboard shows: the snapshot itself holds no range. A
     *  charge or a climate setpoint of 0 is a cold-start reading, not a value. The status
     *  and last-trip questions are asked and answered in Polish and Ukrainian only. */
    fun answer(
        d: DiParsData?,
        rangeKm: Double?,
        language: VoiceLanguage = VoiceLanguage.RU,
        lastTrip: TripEntity? = null,
    ): String? =
        VehicleQuestionTrip.answer(this, lastTrip, language) ?: VehicleQuestionStatus.answer(this, d, language) ?: when (language) {
            VoiceLanguage.EN -> answerEn(d, rangeKm)
            VoiceLanguage.ES -> answerEs(d, rangeKm)
            VoiceLanguage.PL -> answerPl(d, rangeKm)
            VoiceLanguage.UK -> answerUk(d, rangeKm)
            else -> answerRu(d, rangeKm)
        }

    private fun value(d: DiParsData?, rangeKm: Double?, strictRange: Boolean): Int? = when (this) {
        OUTSIDE_TEMP -> d?.exteriorTemp
        CABIN_TEMP -> d?.insideTemp
        SOC -> d?.soc?.takeIf { it in 1..100 }
        RANGE -> rangeKm?.takeIf { !strictRange || (it.isFinite() && it >= 0) }?.roundToInt()
        AC_TEMP -> d?.acTemp?.takeIf { it > 0 }
        FUEL_PERCENT -> d?.fuelPercent?.takeIf { it in 0..100 }
        FUEL_RANGE -> d?.fuelRangeKm?.takeIf { it >= 0 }
        EV_RANGE -> d?.evRangeKm?.takeIf { it >= 0 }
        else -> null
    }

    private fun answerRu(d: DiParsData?, rangeKm: Double?): String? = value(d, rangeKm, false)?.let {
        when (this) {
            OUTSIDE_TEMP -> "Снаружи ${degrees(it)}."
            CABIN_TEMP -> "В салоне ${degrees(it)}."
            SOC -> "Заряд $it ${plural(it, "процент", "процента", "процентов")}."
            RANGE -> "Запас хода $it ${plural(it, "километр", "километра", "километров")}."
            AC_TEMP -> "Климат на ${degrees(it)}."
            FUEL_PERCENT -> "Уровень топлива $it ${plural(it, "процент", "процента", "процентов")}."
            FUEL_RANGE -> "Запас хода на топливе $it км."
            EV_RANGE -> "Запас хода на батарее $it км."
            else -> null
        }
    }

    private fun answerEn(d: DiParsData?, rangeKm: Double?): String? = value(d, rangeKm, false)?.let {
        when (this) {
            OUTSIDE_TEMP -> "It is ${enDegrees(it)} outside."
            CABIN_TEMP -> "It is ${enDegrees(it)} in the cabin."
            SOC -> "The battery is at $it percent."
            RANGE -> "The range is $it ${if (it == 1) "kilometer" else "kilometers"}."
            AC_TEMP -> "The climate is set to ${enDegrees(it)}."
            FUEL_PERCENT -> "Fuel level is $it percent."
            FUEL_RANGE -> "Fuel range is $it kilometers."
            EV_RANGE -> "Electric range is $it kilometers."
            else -> null
        }
    }

    private fun answerEs(d: DiParsData?, rangeKm: Double?): String? = value(d, rangeKm, false)?.let {
        when (this) {
            OUTSIDE_TEMP -> "La temperatura exterior es de ${esDegrees(it)}."
            CABIN_TEMP -> "La temperatura interior es de ${esDegrees(it)}."
            SOC -> "La batería está al $it por ciento."
            RANGE -> "La autonomía es de $it ${if (it == 1) "kilómetro" else "kilómetros"}."
            AC_TEMP -> "El clima está en ${esDegrees(it)}."
            FUEL_PERCENT -> "El combustible está al $it por ciento."
            FUEL_RANGE -> "La autonomía con combustible es de $it kilómetros."
            EV_RANGE -> "La autonomía eléctrica es de $it kilómetros."
            else -> null
        }
    }

    private fun answerPl(d: DiParsData?, rangeKm: Double?): String? = value(d, rangeKm, true)?.let {
        when (this) {
            OUTSIDE_TEMP -> "Na zewnątrz jest ${plDegrees(it)}."
            CABIN_TEMP -> "W kabinie jest ${plDegrees(it)}."
            SOC -> "Poziom naładowania baterii to $it procent."
            RANGE -> "Zasięg wskazywany przez komputer wynosi $it ${plPlural(it, "kilometr", "kilometry", "kilometrów")}."
            AC_TEMP -> "Klimatyzacja jest ustawiona na ${plDegrees(it)}."
            FUEL_PERCENT -> "Poziom paliwa to $it procent."
            FUEL_RANGE -> "Zasięg na paliwie wynosi $it ${plPlural(it, "kilometr", "kilometry", "kilometrów")}."
            EV_RANGE -> "Zasięg elektryczny wynosi $it ${plPlural(it, "kilometr", "kilometry", "kilometrów")}."
            else -> null
        }
    }

    private fun answerUk(d: DiParsData?, rangeKm: Double?): String? = value(d, rangeKm, true)?.let {
        when (this) {
            OUTSIDE_TEMP -> "На вулиці ${ukDegrees(it)}."
            CABIN_TEMP -> "У салоні ${ukDegrees(it)}."
            SOC -> "Заряд батареї $it ${plural(it, "відсоток", "відсотки", "відсотків")}."
            RANGE -> "Запас ходу за даними комп’ютера $it ${plural(it, "кілометр", "кілометри", "кілометрів")}."
            AC_TEMP -> "Кондиціонер встановлено на ${ukDegrees(it)}."
            FUEL_PERCENT -> "Рівень пального $it ${plural(it, "відсоток", "відсотки", "відсотків")}."
            FUEL_RANGE -> "Запас ходу на пальному $it ${plural(it, "кілометр", "кілометри", "кілометрів")}."
            EV_RANGE -> "Запас ходу на електриці $it ${plural(it, "кілометр", "кілометри", "кілометрів")}."
            else -> null
        }
    }

    companion object {
        internal fun plPlural(n: Int, one: String, few: String, many: String): String = when {
            n == 1 -> one
            n % 100 in 12..14 -> many
            n % 10 in 2..4 -> few
            else -> many
        }

        internal fun plDegrees(t: Int): String {
            val n = abs(t)
            val units = plPlural(n, "stopień", "stopnie", "stopni")
            return if (t < 0) "minus $n $units" else "$n $units"
        }

        internal fun ukDegrees(t: Int): String {
            val n = abs(t)
            val units = plural(n, "градус", "градуси", "градусів")
            return if (t < 0) "мінус $n $units" else "$n $units"
        }

        fun of(id: String): VehicleQuestion? = entries.firstOrNull { it.id == id }

        private fun degrees(t: Int): String {
            val n = abs(t)
            val said = "$n ${plural(n, "градус", "градуса", "градусов")}"
            return if (t < 0) "минус $said" else said
        }

        private fun enDegrees(t: Int): String {
            val n = abs(t)
            val said = "$n ${if (n == 1) "degree" else "degrees"}"
            return if (t < 0) "minus $said" else said
        }

        private fun esDegrees(t: Int): String {
            val n = abs(t)
            val said = "$n ${if (n == 1) "grado" else "grados"}"
            return if (t < 0) "menos $said" else said
        }

        /** The Russian form of a noun after [n] >= 0: 1 градус, 2 градуса, 5 градусов, 11 градусов. */
        internal fun plural(n: Int, one: String, few: String, many: String): String = when {
            n % 100 in 11..14 -> many
            n % 10 == 1 -> one
            n % 10 in 2..4 -> few
            else -> many
        }
    }
}
