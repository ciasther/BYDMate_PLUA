package com.bydmate.app.voice.run

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceOverlayText
import com.bydmate.app.voice.VoiceRefusal
import com.bydmate.app.voice.answers.CarReads
import com.bydmate.app.voice.freshSnapshot

/** "Warmer", "stronger": reads what is set now and sets the next value, or says why it cannot. */
internal class LocalClimate(private val gate: VoiceGate, private val actions: LocalActions, private val car: () -> CarReads?) {

    suspend fun temp(change: Int, language: VoiceLanguage): List<Outcome> {
        val label = "ac_temp_step=$change"
        val range = NumberSlot.TEMP.range
        val now = gate.freshSnapshot()?.acTemp?.takeIf { it in range } ?: return listOf(
            Outcome.Refused(label, VoiceOverlayText.tempUnknown(language), VoiceRefusal.gate("ac_temp_unknown"), reason = null),
        )
        val target = (now + change).coerceIn(range)
        if (target == now) return listOf(Outcome.Told(label, LocalLevelTexts.tempLimit(language, now, warmest = change > 0)))
        return actions.commands(listOf(NumberSlot.TEMP.command(target)), language)
    }

    suspend fun step(step: ParseResult.Step, language: VoiceLanguage): List<Outcome> {
        val label = "step=${step.target.name.lowercase()}:${step.delta}"
        if (step.target == StepTarget.WHEEL_HEAT) return wheel(step, label, language)
        val now = level(step.target)
            ?: return listOf(Outcome.Refused(label, LocalLevelTexts.levelUnknown(language, step.target), LEVEL_UNKNOWN, reason = null))
        val range = if (step.target == StepTarget.FAN) NumberSlot.FAN.range else SEAT_LEVELS
        val target = (now + step.delta).coerceIn(range)
        val lowerThanOff = now == 0 && step.delta < 0
        if (target != now && !lowerThanOff) return actions.commands(listOf(command(step.target, target)), language)
        val text = when {
            step.delta > 0 -> LocalLevelTexts.highest(language)
            now != 0 -> LocalLevelTexts.lowest(language)
            else -> LocalLevelTexts.alreadyOff(language, step.target)
        }
        return listOf(Outcome.Told(label, text))
    }

    private suspend fun level(target: StepTarget): Int? {
        val d = gate.freshSnapshot() ?: return null
        if (target == StepTarget.FAN) return d.fanLevel?.takeIf { it in 0..NumberSlot.FAN.range.last }
        val seats = withKnownSeats(d)
        return when (target) {
            StepTarget.SEAT_HEAT_DRIVER -> seats.seatHeatDriver
            StepTarget.SEAT_HEAT_PASSENGER -> seats.seatHeatPassenger
            StepTarget.SEAT_VENT_DRIVER -> seats.seatVentDriver
            else -> seats.seatVentPassenger
        }
    }

    /** [d] with the front seat levels as [CarReads] knows them: on some cars the snapshot says 0 whatever the
     *  seats do (#441). An unknown level is null. */
    suspend fun withKnownSeats(d: DiParsData): DiParsData {
        val seats = readOrNull { car()?.seats(d) }
        return d.copy(
            seatHeatDriver = seats?.heatDriver,
            seatHeatPassenger = seats?.heatPassenger,
            seatVentDriver = seats?.ventDriver,
            seatVentPassenger = seats?.ventPassenger,
        )
    }

    private fun command(target: StepTarget, level: Int): String {
        if (target == StepTarget.FAN) return NumberSlot.FAN.command(level)
        val seat = target.id.substringAfter(':')
        val kind = if (target == StepTarget.SEAT_HEAT_DRIVER || target == StepTarget.SEAT_HEAT_PASSENGER) "加热" else "通风"
        return seat + "座椅" + kind + if (level == 0) "关闭" else "${level}档"
    }

    /** The car says only whether the wheel is heated, never how strongly. */
    private suspend fun wheel(step: ParseResult.Step, label: String, language: VoiceLanguage): List<Outcome> {
        val state = readOrNull { car()?.wheelHeat() }
        return when {
            step.delta > 0 && state != WHEEL_ON -> actions.commands(listOf("方向盘加热"), language)
            step.delta < 0 && state == WHEEL_OFF -> listOf(Outcome.Told(label, LocalLevelTexts.alreadyOff(language, step.target)))
            else -> listOf(Outcome.Refused(label, LocalLevelTexts.levelUnknown(language, step.target), LEVEL_UNKNOWN, reason = null))
        }
    }

    private companion object {
        val SEAT_LEVELS = 0..5
        const val WHEEL_ON = 2
        const val WHEEL_OFF = 1
        const val LEVEL_UNKNOWN = VoiceRefusal.VALUE_UNKNOWN
    }
}
