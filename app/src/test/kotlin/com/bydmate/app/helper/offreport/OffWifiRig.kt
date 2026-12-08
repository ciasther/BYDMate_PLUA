package com.bydmate.app.helper.offreport

/** Fake clock, hand-run scheduler and counting hooks around one [OffWifiKeepAlive]. Time only moves in [advance]. */
internal class OffWifiRig {

    private class Entry(val due: Long, val seq: Long, val task: Runnable)

    var now = 0L
    var clockFn: (() -> Long)? = null
    var voltage: () -> Int? = { 12_000 }
    var wifiOn: () -> Boolean? = { true }
    var enable: () -> Boolean = { true }
    var acquire: () -> AutoCloseable? = { AutoCloseable { released++ } }
    var wakeUp: () -> Unit = { }
    var userActivity: () -> Unit = { }
    var enables = 0
    var wakeUps = 0
    var activities = 0
    var acquireCalls = 0
    var released = 0

    private val queue = mutableListOf<Entry>()
    private var seq = 0L

    val ka = OffWifiKeepAlive(
        OffWifiHooks(
            clock = { clockFn?.invoke() ?: now },
            readVoltageMilli = { voltage() },
            readWifiOn = { wifiOn() },
            enableWifi = { enables++; enable() },
            awake = OffAwakeHooks(
                acquireWakeLock = { acquireCalls++; acquire() },
                wakeUp = { wakeUps++; wakeUp() },
                userActivity = { activities++; userActivity() },
            ),
            schedule = { delayMs, task -> queue += Entry(now + delayMs, seq++, task) },
        ),
    )

    fun armBoth(wifi: Boolean, usb: Boolean, limitMin: Int = 0, mv: Int = 11_800) =
        ka.arm(OffWifiArm(wifi, usb, limitMin, mv))

    /** Feeds [readings] one per voltage read, then 12 V. */
    fun feed(vararg readings: Int?) {
        val rest = readings.toMutableList()
        voltage = { if (rest.isEmpty()) 12_000 else rest.removeAt(0) }
    }

    /** Power-off, with the scheduled start run at once. */
    fun off() {
        ka.onPower(0, true)
        advance(0)
    }

    fun on() {
        ka.onPower(1, false)
        advance(0)
    }

    /** Runs every task due within [ms] in time order; a task that schedules more is run too if due. */
    fun advance(ms: Long) {
        val end = now + ms
        while (true) {
            val next = queue.filter { it.due <= end }.minWithOrNull(compareBy({ it.due }, { it.seq })) ?: break
            queue.remove(next)
            now = maxOf(now, next.due)
            next.task.run()
        }
        now = maxOf(now, end)
    }

    fun advanceMin(min: Long) = advance(min * MIN_MS)

    companion object {
        const val MIN_MS = 60_000L
    }
}
