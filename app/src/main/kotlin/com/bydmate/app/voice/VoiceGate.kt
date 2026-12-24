package com.bydmate.app.voice

import com.bydmate.app.data.local.entity.TripEntity
import com.bydmate.app.data.remote.DiParsData

/** Runtime gate for voice sessions: whether voice is enabled (master switch)
 *  and the current vehicle snapshot used to enforce dispatcher safety blocks
 *  (e.g. the >80 km/h window-open block). Injected so the orchestrator stays
 *  free of Context/service statics and is unit-testable. */
interface VoiceGate {
    /** Master switch and no phone session: false starts no session, opens no microphone. */
    fun isEnabled(): Boolean

    /** The master switch alone; speech outside a session is gated by [phoneSession] instead. */
    fun masterEnabled(): Boolean = isEnabled()

    /** The call or projection in progress; null when none (default keeps plain fakes honest). */
    fun phoneSession(): PhoneSession? = null
    fun vehicleSnapshot(): DiParsData?

    /** Age of [vehicleSnapshot] in milliseconds, or null when unknown (no snapshot yet).
     *  Default null keeps plain fakes honest: "unknown" rather than "fresh". */
    fun snapshotAgeMs(): Long? = null

    /** The range estimate the dashboard and the widget show, km; null when there is none. */
    fun rangeKm(): Double? = null

    /** The newest finished trip; null when there is none. */
    suspend fun lastTrip(): TripEntity? = null

    /** True when the user enabled spoken agent answers (Settings mirror). */
    fun ttsEnabled(): Boolean

    /** True when the session closes itself after a done command or a final agent answer. */
    fun closeAfterCommand(): Boolean = false
}

private const val MAX_SNAPSHOT_AGE_MS = 30_000L

/** The snapshot while it still tells how the car is now: it is never cleared when the car stops answering,
 *  so one older than half a minute, or of unknown age, is no reading. */
internal fun VoiceGate.freshSnapshot(): DiParsData? =
    vehicleSnapshot()?.takeIf { snapshotAgeMs()?.let { age -> age <= MAX_SNAPSHOT_AGE_MS } == true }
