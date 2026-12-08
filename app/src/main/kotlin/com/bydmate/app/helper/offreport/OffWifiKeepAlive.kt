package com.bydmate.app.helper.offreport

import android.os.SystemClock
import android.util.Log
import kotlin.math.ceil

internal enum class OffWifiStop { POWER_ON, LIMIT, LOW_VOLTAGE, DISARMED }

/** Everything the session touches outside itself; the daemon installs the real ones, tests fake them. */
internal class OffWifiHooks(
    val clock: () -> Long = SystemClock::elapsedRealtime,
    val readVoltageMilli: () -> Int?,
    val readWifiOn: () -> Boolean?,
    val enableWifi: () -> Boolean,
    val acquireWakeLock: () -> AutoCloseable?,
    val schedule: (delayMs: Long, task: Runnable) -> Unit,
)

/**
 * Daemon side of «Wi-Fi после выключения авто» (experimental, unconfirmed in the car): while armed,
 * a power-off starts one session that holds a partial wakelock and turns Wi-Fi back on every
 * [TICK_MS] when it is off. It ends on power-on, the limit (0 = none), two fresh 12 V readings under
 * the threshold, or a disarm. Wi-Fi is never switched off by it. Thread-safe; ticks run on the
 * scheduler of [OffWifiHooks.schedule].
 */
internal class OffWifiKeepAlive(private val hooks: OffWifiHooks) {

    companion object {
        private const val TAG = "OffWifi"
        const val TICK_MS = 60_000L
        const val FUSE_EXTRA_MS = 60_000L
        const val LOW_READS_TO_STOP = 2
        const val MIN_VOLTAGE_MILLI = 11_500
        const val MAX_VOLTAGE_MILLI = 12_600
        private const val MS_PER_MIN = 60_000L
        val LIMITS_MIN = setOf(0, 30, 60, 120, 240, 480, 1440)
    }

    private class Session(val id: Long, val startedAt: Long, val limitMs: Long, val minMv: Int, val wake: AutoCloseable?) {
        var lowReads = 0
        var noVoltageLogged = false
    }

    private val lock = Any()
    private var armed = false
    private var limitMs = 0L
    private var minMv = MIN_VOLTAGE_MILLI
    private var session: Session? = null
    private var nextId = 0L
    private var lastMv = 0
    private var lastStop: OffWifiStop? = null

    /** False = refused: [limitMinutes] is not one of [LIMITS_MIN]. The threshold is clamped. */
    fun arm(enabled: Boolean, limitMinutes: Int, minVoltageMilli: Int): Boolean {
        if (!enabled) {
            disarm()
            return true
        }
        if (limitMinutes !in LIMITS_MIN) return false
        synchronized(lock) {
            armed = true
            limitMs = limitMinutes * MS_PER_MIN
            minMv = minVoltageMilli.coerceIn(MIN_VOLTAGE_MILLI, MAX_VOLTAGE_MILLI)
        }
        return true
    }

    fun disarm() {
        synchronized(lock) { armed = false }
        finish(null, OffWifiStop.DISARMED)
    }

    /** Vendor listener thread, every power-fid event: must not block. [fired] = the power-off. */
    fun onPower(value: Int, fired: Boolean) {
        if (fired) {
            hooks.schedule(0L, Runnable { start() })
        } else if (value > 0) {
            hooks.schedule(0L, Runnable { finish(null, OffWifiStop.POWER_ON) })
        }
    }

    fun status(): OffWifiStatus = synchronized(lock) {
        val s = session
        val remaining = when {
            s == null -> 0
            s.limitMs == 0L -> -1
            else -> ceil((s.startedAt + s.limitMs - hooks.clock()) / MS_PER_MIN.toDouble()).toInt().coerceAtLeast(0)
        }
        OffWifiStatus(s != null, remaining, lastMv, lastStop?.name?.lowercase().orEmpty())
    }

    private fun start() {
        val s = synchronized(lock) {
            if (!armed || session != null) return
            val wake = runCatching { hooks.acquireWakeLock() }.getOrNull()
            if (wake == null) Log.w(TAG, "offwifi: wakelock_unavailable")
            Session(++nextId, hooks.clock(), limitMs, minMv, wake).also { session = it }
        }
        Log.i(TAG, "offwifi: start limitMin=${s.limitMs / MS_PER_MIN} minMv=${s.minMv}")
        if (s.limitMs > 0) hooks.schedule(s.limitMs + FUSE_EXTRA_MS, Runnable { finish(s.id, OffWifiStop.LIMIT) })
        tick(s.id)
    }

    private fun tick(id: Long) {
        val s = synchronized(lock) { session?.takeIf { it.id == id } } ?: return
        runCatching {
            when {
                s.limitMs > 0 && hooks.clock() - s.startedAt >= s.limitMs -> finish(id, OffWifiStop.LIMIT)
                lowVoltage(s) -> finish(id, OffWifiStop.LOW_VOLTAGE)
                hooks.readWifiOn() != true -> if (!hooks.enableWifi()) Log.w(TAG, "offwifi: enable failed")
            }
            Unit
        }.onFailure { Log.w(TAG, "offwifi: tick failed: ${it.javaClass.simpleName}") }
        if (synchronized(lock) { session?.id == id }) hooks.schedule(TICK_MS, Runnable { tick(id) })
    }

    private fun lowVoltage(s: Session): Boolean {
        val mv = runCatching { hooks.readVoltageMilli() }.getOrNull()
        if (mv == null) {
            if (!s.noVoltageLogged) Log.i(TAG, "offwifi: voltage_unavailable")
            s.noVoltageLogged = true
            return false
        }
        synchronized(lock) {
            lastMv = mv
            s.lowReads = if (mv < s.minMv) s.lowReads + 1 else 0
            return s.lowReads >= LOW_READS_TO_STOP
        }
    }

    /** Ends session [id] (null = the current one) and always releases its wakelock. */
    private fun finish(id: Long?, reason: OffWifiStop) {
        val s = synchronized(lock) {
            val current = session?.takeIf { id == null || it.id == id } ?: return
            session = null
            lastStop = reason
            current
        }
        try {
            Log.i(TAG, "offwifi: stop reason=${reason.name.lowercase()}")
        } finally {
            runCatching { s.wake?.close() }
        }
    }
}
