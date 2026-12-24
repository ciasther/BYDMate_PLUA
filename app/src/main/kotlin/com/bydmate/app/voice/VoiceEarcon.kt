package com.bydmate.app.voice

import android.media.AudioManager
import android.media.ToneGenerator

/** Short cues a driver can tell apart without looking at the screen. */
class VoiceEarcon(private val volume: Int = 70) {
    /** The microphone is open: speak now. */
    fun start() = beep(ToneGenerator.TONE_PROP_BEEP, 40)
    /** A question is waiting for the driver's answer. */
    fun ask() = beep(ToneGenerator.TONE_PROP_BEEP2, 250)
    fun ok() = beep(ToneGenerator.TONE_PROP_ACK, 150)
    fun fail() = beep(ToneGenerator.TONE_PROP_NACK, 250)
    /** Something was heard that may not have been meant for the assistant. */
    fun missed() = beep(ToneGenerator.TONE_PROP_NACK, 150, volume / 2)
    /** The conversation is over and the microphone is off. */
    fun off() = beep(ToneGenerator.TONE_PROP_PROMPT, 200)

    private fun beep(tone: Int, ms: Int, loudness: Int = volume) {
        runCatching {
            val tg = toneGenerator(loudness)
            tg.startTone(tone, ms)
            Thread { Thread.sleep((ms + 50).toLong()); tg.release() }.start()
        }
    }

    // BYD "Voice" stream (17), same route as agent TTS: beeps stay audible while a session
    // ducks STREAM_MUSIC to near-zero -- on the music stream every earcon was swallowed by
    // the session's own duck (field report APK 340). Fall back to the music stream if the
    // firmware rejects the custom stream type.
    private fun toneGenerator(loudness: Int): ToneGenerator =
        runCatching { ToneGenerator(SherpaTtsEngine.BYD_STREAM_BTTS, loudness) }
            .getOrElse { ToneGenerator(AudioManager.STREAM_MUSIC, loudness) }
}
