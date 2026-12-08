package com.bydmate.app.helper.offreport

import com.bydmate.app.data.autoservice.SentinelDecoder
import com.bydmate.app.data.nativestack.FidAddresses
import com.bydmate.app.helper.readGlobalSettingUnchecked
import com.bydmate.app.helper.shExecBounded
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** The daemon's wiring of [OffWifiKeepAlive]: real 12 V read, `wifi_on`, `svc wifi enable`, wakelock, own thread. */
internal object OffWifiDaemon {

    private const val TX_GET_FLOAT = 7
    private const val WAKE_TAG = "bydmate:offwifi"
    private const val ENABLE_WIFI = "svc wifi enable"
    private const val ENABLE_TIMEOUT_MS = 5_000L
    private const val MILLI = 1000

    private val executor by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "offwifi").apply { isDaemon = true } }
    }

    val keepAlive: OffWifiKeepAlive by lazy {
        OffWifiKeepAlive(
            OffWifiHooks(
                readVoltageMilli = ::readVoltageMilli,
                readWifiOn = { readGlobalSettingUnchecked("wifi_on")?.let { it != 0 } },
                enableWifi = { !shExecBounded(ENABLE_WIFI, timeoutMs = ENABLE_TIMEOUT_MS).contains("[timeout") },
                awake = OffAwakeHooks(
                    acquireWakeLock = { acquireOffWakeLock(WAKE_TAG) },
                    wakeUp = ::offWakeUp,
                    userActivity = ::offUserActivity,
                ),
                schedule = { delayMs, task -> executor.schedule(task, delayMs, TimeUnit.MILLISECONDS) },
            ),
        )
    }

    private fun readVoltageMilli(): Int? {
        val address = FidAddresses.of("voltage12v")
        return OffWiper.reader(TX_GET_FLOAT, address.device, address.fid)
            ?.let(SentinelDecoder::parseFloatFromShellInt)
            ?.takeIf { it > 0f }
            ?.let { (it * MILLI).roundToInt() }
    }
}
