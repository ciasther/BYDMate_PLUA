package com.bydmate.app.ui.assist

import android.content.Context
import android.util.Log
import com.bydmate.app.ui.navigation.ExternalRoute
import com.bydmate.app.voice.ContinuousAsr
import com.bydmate.app.voice.VoiceController
import com.bydmate.app.voice.VoiceGate
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** Starts the assistant from a touch. False = it is switched off or its speech files are missing,
 *  so the caller opens the setup instead. */
@Singleton
class AssistStarter @Inject constructor(
    private val voice: VoiceController,
    private val gate: VoiceGate,
    private val asr: ContinuousAsr,
) {
    fun isEnabled(): Boolean = gate.masterEnabled()

    fun isReady(): Boolean = isEnabled() && asr.isReady()

    fun talk(): Boolean = whenReady { voice.onPttPressed() }

    /** Runs a suggested phrase as if it had been spoken. */
    fun say(phrase: String): Boolean = whenReady { voice.runPhrase(phrase) }

    private inline fun whenReady(action: () -> Unit): Boolean {
        if (!isReady()) return false
        action()
        return true
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AssistEntryPoint {
    fun assistStarter(): AssistStarter
    fun voiceController(): VoiceController
}

/** The talk button for places Hilt does not build: the widget and the system entries. */
internal object AssistEntry {
    private const val TAG = "AssistEntry"

    fun of(context: Context): AssistEntryPoint =
        EntryPointAccessors.fromApplication(context.applicationContext, AssistEntryPoint::class.java)

    /** True when the conversation was toggled, false when the setup was opened instead. */
    fun talk(context: Context): Boolean {
        if (of(context).assistStarter().talk()) return true
        openSetup(context)
        return false
    }

    fun openSetup(context: Context) {
        runCatching { context.startActivity(ExternalRoute.intent(context, ExternalRoute.ASSISTANT_SETUP)) }
            .onFailure { Log.w(TAG, "assistant setup not opened: ${it.message}") }
    }
}
