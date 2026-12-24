package com.bydmate.app.voice.session

import com.bydmate.app.voice.CourtesyKind
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VoiceAutomationMatch
import com.bydmate.app.voice.free.Via

/** What one phrase comes to, resolved without side effects and carried out later. */
internal sealed interface Resolution {
    /** [via]: how the rules came to it; null when nobody may doubt it (another language, a phrase the driver taught). */
    data class Do(val result: ParseResult, val via: Via? = null) : Resolution

    /** Languages with the cloud agent: a dictionary question with the value known; [text] is said, nothing is dispatched. */
    data class Answer(val question: VehicleQuestion, val text: String) : Resolution

    /** The driver is asked first. [guess]: only a near miss, so it is no reply to an open question. */
    data class Ask(val kind: PendingKind, val guess: Boolean = false) : Resolution
    data class Auto(val match: VoiceAutomationMatch) : Resolution

    /** Nothing local claimed the phrase; [reason] is a VoiceRefusal code. */
    data class None(val reason: String) : Resolution

    /** Words to the assistant itself: no request, and no answer to an open question. */
    val isCourtesy: Boolean get() = this is Do && result is ParseResult.Courtesy

    /** The driver did not catch what was said and wants it again. */
    val isRepeat: Boolean get() = this is Do && result == ParseResult.Courtesy(CourtesyKind.REPEAT)

    /** Nothing in the phrase is sure enough to count as a new request while a question is open. */
    val isUnclear: Boolean get() = this is None || isCourtesy || (this is Ask && guess)

    /** The route code of the trace. */
    val route: String get() = when (this) {
        is Auto -> "automation"
        is None -> "agent"
        else -> "nlu"
    }
}
