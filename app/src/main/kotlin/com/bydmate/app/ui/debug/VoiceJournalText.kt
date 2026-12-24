package com.bydmate.app.ui.debug

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.bydmate.app.R
import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.SocYellow
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceRefusal

/** What became of a phrase, in one word. */
internal enum class JournalVerdict(@StringRes val title: Int, val color: Color) {
    DONE(R.string.talk_verdict_done, AccentGreen),
    ASKED(R.string.talk_verdict_asked, SocYellow),
    NOT_UNDERSTOOD(R.string.talk_verdict_not_understood, SocYellow),
    FAILED(R.string.talk_verdict_failed, SocRed),
}

/** The line under the verdict: the assistant's own words, or a sentence of ours. Never a code. */
internal sealed interface JournalNote {
    data class Said(val text: String) : JournalNote
    data class Rule(val name: String) : JournalNote
    data class Reason(@StringRes val id: Int) : JournalNote

    @Composable
    fun text(): String = when (this) {
        is Said -> text
        is Rule -> stringResource(R.string.talk_note_rule, name)
        is Reason -> stringResource(id)
    }
}

internal fun journalVerdict(e: VoiceJournalEntry): JournalVerdict = when {
    e.refusal == VoiceRefusal.ASKED -> JournalVerdict.ASKED
    e.outcome == VoiceJournalEntry.Outcome.OK -> JournalVerdict.DONE
    e.outcome == VoiceJournalEntry.Outcome.NOT_UNDERSTOOD -> JournalVerdict.NOT_UNDERSTOOD
    else -> JournalVerdict.FAILED
}

internal fun journalNote(e: VoiceJournalEntry): JournalNote? {
    val answer = e.answer?.takeIf { it.isNotBlank() }
    return when {
        answer != null -> JournalNote.Said(answer)
        journalVerdict(e) == JournalVerdict.ASKED -> null
        e.outcome == VoiceJournalEntry.Outcome.OK ->
            e.command?.takeIf { e.route == VoiceJournalEntry.Route.AUTOMATION }?.let { JournalNote.Rule(it) }
        carSaysWhy(e.refusal) && !e.reason.isNullOrBlank() -> JournalNote.Said(e.reason)
        else -> JournalNote.Reason(reasonText(e.refusal))
    }
}

/** Only these refusals carry a sentence meant for the driver; other reasons are for the dump. */
private fun carSaysWhy(refusal: String?): Boolean =
    refusal == VoiceRefusal.DISPATCH_FAILED || refusal?.startsWith(UNSUPPORTED_PREFIX) == true

private val REASONS: Map<String, Int> = mapOf(
    VoiceRefusal.UNRECOGNIZED to R.string.talk_reason_unknown,
    VoiceRefusal.RULE_NOT_FOUND to R.string.talk_reason_unknown,
    VoiceRefusal.VALUE_UNKNOWN to R.string.talk_reason_no_value,
    VoiceRefusal.ASR_EMPTY to R.string.talk_reason_silence,
    VoiceRefusal.NO_SEGMENT to R.string.talk_reason_silence,
    VoiceRefusal.ASR_FAILED to R.string.talk_reason_recognition,
    VoiceRefusal.CLOUD_STT_FAILED to R.string.talk_reason_recognition,
    VoiceRefusal.MODEL_MISSING to R.string.talk_reason_setup,
    VoiceRefusal.ECHO to R.string.talk_reason_echo,
    VoiceRefusal.HARD_STOP to R.string.talk_reason_stopped,
    VoiceRefusal.DISPATCH_FAILED to R.string.talk_reason_car,
    VoiceRefusal.gate("speed_unknown") to R.string.talk_reason_speed,
    VoiceRefusal.gate("park_required") to R.string.talk_reason_park,
    VoiceRefusal.gate("ac_temp_unknown") to R.string.talk_reason_temperature,
)

@StringRes
private fun reasonText(refusal: String?): Int = when {
    refusal == null -> R.string.talk_reason_internal
    refusal.startsWith(UNSUPPORTED_PREFIX) || refusal.startsWith(VoiceRefusal.gate("")) && refusal !in REASONS ->
        R.string.talk_reason_car
    else -> REASONS[refusal] ?: R.string.talk_reason_internal
}

private const val UNSUPPORTED_PREFIX = "unsupported:"
