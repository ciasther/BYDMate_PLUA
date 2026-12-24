package com.bydmate.app.ui.assist

import android.app.Activity
import android.os.Bundle
import android.util.Log
import com.bydmate.app.service.TrackingService

/** Invisible entry for ASSIST, VOICE_COMMAND, the launcher shortcut and the tile: presses the talk
 *  button and is gone. Works from a dead process too. */
class AssistActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A fresh process has no car data, and without a foreground service it would lose the
        // microphone as soon as this activity is gone.
        if (AssistEntry.talk(this) && !TrackingService.isRunning.value) {
            runCatching { TrackingService.start(this, TRIGGER) }
                .onFailure { Log.w(TAG, "tracking service not started: ${it.message}") }
        }
        finish()
    }

    private companion object {
        const val TAG = "AssistActivity"
        const val TRIGGER = "assist"
    }
}
