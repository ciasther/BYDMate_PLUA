package com.bydmate.app.voice.answers

import android.content.Context
import com.bydmate.app.data.autoservice.Pm25
import com.bydmate.app.data.autoservice.Pm25Reader
import com.bydmate.app.data.autoservice.SentinelDecoder
import com.bydmate.app.data.carstatus.CarServiceStatus
import com.bydmate.app.data.carstatus.CarStatusReader
import com.bydmate.app.data.dtc.DtcParser
import com.bydmate.app.data.dtc.DtcScanRepository
import com.bydmate.app.data.nativestack.FidCatalogManager
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.vehicle.FrontSeatHeatState
import com.bydmate.app.data.vehicle.HelperClient
import com.bydmate.app.data.vehicle.SeatChannel
import com.bydmate.app.data.vehicle.SeatChannelStorePrefs
import com.bydmate.app.data.vehicle.SeatGroup
import com.bydmate.app.data.vehicle.WriteAllowlist
import com.bydmate.app.domain.battery.BatteryStateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** [CarReads] over the helper daemon and the readers the other screens already use; read-only. */
class AndroidCarReads @Inject constructor(
    @ApplicationContext private val context: Context,
    private val helper: HelperClient,
    private val battery: BatteryStateRepository,
    private val carStatus: CarStatusReader,
    private val pm25: Pm25Reader,
    private val scans: DtcScanRepository,
) : CarReads {

    /**
     * On cars of the fallback seat channel the snapshot fields stay 0 whatever the seats do (#441):
     * heating is read from the platform state fid there, and a ventilation of 0 is unknown.
     */
    override suspend fun seats(d: DiParsData): SeatLevels {
        val prefs = context.getSharedPreferences("seat_channel", Context.MODE_PRIVATE)
        if (SeatChannelStorePrefs(prefs).winner() != SeatChannel.FALLBACK) {
            return SeatLevels(d.seatHeatDriver, d.seatVentDriver, d.seatHeatPassenger, d.seatVentPassenger)
        }
        return SeatLevels(
            heatDriver = heatState(SeatGroup.DRIVER_HEAT) ?: d.seatHeatDriver.running(),
            ventDriver = d.seatVentDriver.running(),
            heatPassenger = heatState(SeatGroup.PASSENGER_HEAT) ?: d.seatHeatPassenger.running(),
            ventPassenger = d.seatVentPassenger.running(),
        )
    }

    private fun Int?.running(): Int? = this?.takeIf { it > 0 }

    /** State fid: 1 = off, 2..6 = on, returned as 0 and 1..5. */
    private suspend fun heatState(group: SeatGroup): Int? {
        val fid = FrontSeatHeatState.stateFid(FidCatalogManager.readCachedCatalog(context), group) ?: return null
        return readInt(FrontSeatHeatState.READ_DEV, fid)?.takeIf { it in 1..6 }?.let { it - 1 }
    }

    private suspend fun readInt(dev: Int, fid: Int): Int? = helper.read(dev, fid)?.toInt()?.let(SentinelDecoder::decodeInt)

    override suspend fun wheelHeat(): Int? =
        readInt(WriteAllowlist.STEERING_HEAT_STATE_DEV, WriteAllowlist.STEERING_HEAT_STATE_FID)

    override suspend fun driveModeTarget(): Int? =
        readInt(WriteAllowlist.DRIVE_MODE_DEV, WriteAllowlist.DRIVE_MODE_TARGET_FID)

    override suspend fun sohPercent(): Double? = battery.refresh().sohPercent?.toDouble()

    override suspend fun service(): CarServiceStatus? = carStatus.read()

    override suspend fun air(): Pm25? = pm25.read()

    override fun lastScanCodes(): Int? {
        val scan = scans.last.value ?: return null
        if ((scans.erasedAt.value ?: 0L) >= scan.at) return null
        return DtcParser.summarize(scan.results).takeIf { it.answered > 0 && it.unreadBlocks == 0 }?.now
    }
}
