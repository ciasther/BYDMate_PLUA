package com.bydmate.app.voice.answers

import com.bydmate.app.data.autoservice.Pm25
import com.bydmate.app.data.carstatus.CarServiceStatus
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.telegram.LiveTrip
import com.bydmate.app.navdata.NavGuidanceHub

/** Readings of the car the live snapshot does not hold. Every one is null when the car gives none. */
interface CarReads {
    suspend fun seats(d: DiParsData): SeatLevels
    suspend fun wheelHeat(): Int?
    suspend fun driveModeTarget(): Int?
    suspend fun sohPercent(): Double?
    suspend fun service(): CarServiceStatus?
    suspend fun air(): Pm25?

    /** Active codes of the last saved fault scan; null without one, or once faults were erased after it. */
    fun lastScanCodes(): Int?
}

/** The trip, the consumption, the route and the music. */
interface DriveReads {
    /** False on a hybrid: the kWh figures are only half of what it burns. */
    fun electricOnly(): Boolean
    suspend fun capacityKwh(): Double?
    fun consumptionNow(): Double?
    suspend fun consumptionAvg(): Double?
    fun trip(): LiveTrip?
    fun nav(nowMs: Long): NavGuidanceHub.Snapshot
    fun playing(): NowPlaying?
}
