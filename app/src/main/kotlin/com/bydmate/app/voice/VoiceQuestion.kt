package com.bydmate.app.voice

/** A question waiting for the driver. [options] are button labels: CONFIRM = [yes, no], NUMBER = a few offered numbers,
 *  OFFER = what the driver may have meant, then "none of these". */
data class VoiceQuestion(val id: Long, val text: String, val kind: Kind, val options: List<String>) {
    enum class Kind { CONFIRM, CHOICE, NUMBER, OFFER }
}
