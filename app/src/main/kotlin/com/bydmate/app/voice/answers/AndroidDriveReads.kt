package com.bydmate.app.voice.answers

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import com.bydmate.app.data.nativestack.VehicleKind
import com.bydmate.app.data.nativestack.VehicleKindMonitor
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.telegram.LiveTrip
import com.bydmate.app.domain.calculator.ConsumptionAggregator
import com.bydmate.app.domain.calculator.OdometerConsumptionBuffer
import com.bydmate.app.media.MediaSessionListenerService
import com.bydmate.app.navdata.NavGuidanceHub
import com.bydmate.app.service.TrackingService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** [DriveReads] over the running service, the guidance hub and the media sessions. */
class AndroidDriveReads @Inject constructor(
    @ApplicationContext private val context: Context,
    private val kind: VehicleKindMonitor,
    private val settings: SettingsRepository,
    private val odometer: OdometerConsumptionBuffer,
) : DriveReads {

    override fun electricOnly(): Boolean = kind.kind.value != VehicleKind.HYBRID

    override suspend fun capacityKwh(): Double? = settings.getBatteryCapacity()

    override fun consumptionNow(): Double? = ConsumptionAggregator.state.value.displayValue

    override suspend fun consumptionAvg(): Double? = odometer.recentAvgConsumption()

    /** Only when the counters cover the whole session, as in the Telegram report. */
    override fun trip(): LiveTrip? {
        val startedAt = TrackingService.sessionStartedAt.value ?: return null
        val km = TrackingService.tripDistanceKm.value ?: return null
        if (!TrackingService.liveWholeSession.value) return null
        return LiveTrip(km, TrackingService.tripKwhConsumed.value, startedAt)
    }

    override fun nav(nowMs: Long): NavGuidanceHub.Snapshot = NavGuidanceHub.snapshot(nowMs)

    /** Null without the notification-listener access, which the sessions need. */
    override fun playing(): NowPlaying? {
        val sessions = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
        val controllers = try {
            sessions.getActiveSessions(ComponentName(context, MediaSessionListenerService::class.java))
        } catch (_: SecurityException) {
            return null
        }
        val playing = controllers.firstOrNull { it.playbackState?.state in PLAYING } ?: return NowPlaying(null, null)
        val meta = playing.metadata
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        val track = NowPlaying(meta?.getString(MediaMetadata.METADATA_KEY_TITLE), artist)
        return track.takeUnless { it.title.isNullOrBlank() && it.artist.isNullOrBlank() }
    }

    private companion object {
        val PLAYING = setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING)
    }
}
