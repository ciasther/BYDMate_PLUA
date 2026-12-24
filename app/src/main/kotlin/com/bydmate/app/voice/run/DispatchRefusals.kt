package com.bydmate.app.voice.run

import android.content.Context
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.ActionDispatcher.BlockReason
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceRefusal

/** Why a command did not run: [text] for the driver, [reason] as the dispatcher put it. [unreachable]: the car does not answer. */
internal class Refusal(val text: String, val code: String, val reason: String?, val unreachable: Boolean = false)

/** Puts the dispatcher's refusals into the language of the conversation; decides nothing itself but [unknownSpeed]. */
internal class DispatchRefusals(private val context: Context) {

    /** Fails CLOSED without a snapshot: safetyBlockReason() of the dispatcher lets a window or the sunroof
     *  open when the whole snapshot is missing. Automations keep that fail-soft reading untouched. */
    fun unknownSpeed(command: String, data: DiParsData?, language: VoiceLanguage): Refusal? {
        if (data != null) return null
        val opens = ActionDispatcher.isWindowOpenCommand(command) || ActionDispatcher.isSunroofOpenCommand(command) ||
            ActionDispatcher.isFrontTrunkOpenCommand(command) || ActionDispatcher.isRearTrunkOpenCommand(command)
        if (!opens) return null
        val block = ActionDispatcher.speedOnlyBlockReason(command, speed = null) ?: BlockReason.SpeedUnknown
        return held(block, dispatcherText(block), language)
    }

    /** [result]: what the dispatcher answered to [command]. */
    fun of(command: String, result: DispatchResult, language: VoiceLanguage): Refusal {
        val reason = result.reason
        val block = if (reason == null) null else SPEEDS
            .mapNotNull { ActionDispatcher.speedOnlyBlockReason(command, it) }
            .firstOrNull { dispatcherText(it)?.withoutSpeed() == reason.withoutSpeed() }
        return if (block != null) held(block, reason, language) else failed(reason, language, result.unreachable)
    }

    fun failed(reason: String?, language: VoiceLanguage, unreachable: Boolean = false): Refusal =
        Refusal(LocalTexts.failed(language, reason?.takeIf { isForDriver(it, language) }), VoiceRefusal.DISPATCH_FAILED, reason, unreachable)

    private fun held(block: BlockReason, reason: String?, language: VoiceLanguage): Refusal {
        val code = if (block in UNKNOWN_SPEED) VoiceRefusal.gate("speed_unknown") else VoiceRefusal.DISPATCH_FAILED
        return Refusal(LocalGateTexts.of(language, block), code, reason)
    }

    private fun dispatcherText(block: BlockReason): String? = runCatching { block.toText(context) }.getOrNull()

    /** The gate reads the speed itself, so the number may differ from any other reading. */
    private fun String.withoutSpeed(): String = filterNot(Char::isDigit)

    /** The dispatcher speaks the language of the screens; the class name of an exception is for no driver. */
    private fun isForDriver(reason: String, language: VoiceLanguage): Boolean {
        val screens = runCatching { LocalePreferences(context).getLanguage() }.getOrNull()
        return ' ' in reason.trim() && (screens.isNullOrEmpty() || screens == language.code)
    }

    private companion object {
        /** Speeds that bring out both refusals of a gate: unknown, and too high for any of them. */
        val SPEEDS = listOf(null, 999)
        val UNKNOWN_SPEED = setOf(
            BlockReason.SpeedUnknown, BlockReason.UnlockSpeedUnknown, BlockReason.FrunkSpeedUnknown,
            BlockReason.TrunkSpeedUnknown, BlockReason.DriveModeSpeedUnknown,
        )
    }
}
