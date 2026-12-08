package com.bydmate.app.helper.offreport

import android.os.Parcel

/**
 * TX_OFF_WIFI_STATUS reply after the leading status int. [remainingMin]: minutes to the limit,
 * -1 = no limit, 0 = not active. [lastVoltageMilli]: the last 12 V reading, 0 = none yet.
 * [lastStop]: why the last session ended (`power_on`, `limit`, `low_voltage`, `disarmed`), "" = none.
 */
data class OffWifiStatus(
    val active: Boolean,
    val remainingMin: Int,
    val lastVoltageMilli: Int,
    val lastStop: String,
)

private const val OFF_WIFI_MAX_STOP = 32
private const val OFF_WIFI_MIN_BYTES = 4 * 4

internal fun writeOffWifiStatus(p: Parcel, s: OffWifiStatus) {
    p.writeInt(if (s.active) 1 else 0)
    p.writeInt(s.remainingMin)
    p.writeInt(s.lastVoltageMilli)
    p.writeString(s.lastStop)
}

/** Null on a truncated reply or an oversized reason. */
internal fun readOffWifiStatus(p: Parcel): OffWifiStatus? {
    if (p.dataAvail() < OFF_WIFI_MIN_BYTES) return null
    val active = p.readInt() != 0
    val remaining = p.readInt()
    val voltage = p.readInt()
    val stop = p.readString()?.takeIf { it.length <= OFF_WIFI_MAX_STOP } ?: return null
    return OffWifiStatus(active, remaining, voltage, stop)
}
