package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VehicleQuestion

/** "ciśnienie w prawym tylnym": the pressure of the one wheel that is named. Pure. */
internal object Tires {
    private val WHEELS = mapOf(
        Doors.DRIVER to VehicleQuestion.TIRE_FL, Doors.PASSENGER to VehicleQuestion.TIRE_FR,
        Doors.REAR_LEFT to VehicleQuestion.TIRE_RL, Doors.REAR_RIGHT to VehicleQuestion.TIRE_RR,
    )

    fun named(result: ParseResult, lexemes: List<Lexeme>): ParseResult {
        if (result != ParseResult.Ask(VehicleQuestion.TIRE_PRESSURE)) return result
        // "який у мене тиск" is about all four.
        val door = Frame.of(lexemes.filterNot { "at.me" in it }).places.singleOrNull()?.let { Doors.of(it, plural = false).names }?.singleOrNull()
        return WHEELS[door]?.let(ParseResult::Ask) ?: result
    }
}
