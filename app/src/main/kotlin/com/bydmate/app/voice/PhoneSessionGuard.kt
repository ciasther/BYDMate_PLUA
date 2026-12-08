package com.bydmate.app.voice

import android.content.Context
import android.media.AudioManager
import android.os.Build
import com.bydmate.app.service.TrackingService
import com.bydmate.app.ui.widget.WidgetPreferences

/** A phone session the assistant must stay out of: a call, or a phone projection app on screen. */
enum class PhoneSession { CALL, PROJECTION }

private val CALL_MODES = setOf(AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE)
private const val CALL_SCREENING_MIN_SDK = 30

/** Pure decision: a call wins over projection. [projectionPackages] empty = compatibility off. */
fun phoneSessionOf(audioMode: Int, sdk: Int, foregroundPkg: String?, projectionPackages: Set<String>): PhoneSession? = when {
    audioMode in CALL_MODES -> PhoneSession.CALL
    audioMode == AudioManager.MODE_CALL_SCREENING && sdk >= CALL_SCREENING_MIN_SDK -> PhoneSession.CALL
    foregroundPkg != null && foregroundPkg in projectionPackages -> PhoneSession.PROJECTION
    else -> null
}

/** Pure: the session as the voice key must treat it. A projection without key yielding blocks
 *  the session like a call (key swallowed, nothing started). */
fun voiceKeySession(session: PhoneSession?, yieldKey: Boolean): PhoneSession? =
    if (session == PhoneSession.PROJECTION && !yieldKey) PhoneSession.CALL else session

interface PhoneSessionGuard {
    fun current(): PhoneSession?
    fun keySession(): PhoneSession?
}

class AndroidPhoneSessionGuard(private val context: Context) : PhoneSessionGuard {
    private val prefs by lazy { WidgetPreferences(context) }
    private val audio by lazy { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    override fun current(): PhoneSession? {
        if (!prefs.isPhoneCompatEnabled()) return null
        return phoneSessionOf(
            audio.mode, Build.VERSION.SDK_INT,
            TrackingService.foregroundPackage.value, prefs.getProjectionPackages(),
        )
    }

    /** API 31+: [onCall] runs on the main thread when the audio mode turns into a call. */
    fun onCallStarted(onCall: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        audio.addOnModeChangedListener(context.mainExecutor) {
            if (current() == PhoneSession.CALL) onCall()
        }
    }

    override fun keySession(): PhoneSession? = voiceKeySession(current(), prefs.isYieldVoiceKey())
}
