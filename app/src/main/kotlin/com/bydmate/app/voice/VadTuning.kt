package com.bydmate.app.voice

/** Speech detection settings that depend on the recognition model. */
internal data class VadTuning(
    /** Shortest sound taken for speech. */
    val minSpeechSec: Float = 0.25f,
    /** Speech kept before the VAD trigger: the first phoneme is lost without it. */
    val preRollMs: Int = 400,
    /**
     * After road noise ended a phrase: ignore the empty segment it can leave behind, and report the
     * next start of speech only once something louder than the noise is heard.
     */
    val quietAfterNoiseEnd: Boolean = false,
) {
    companion object {
        /** PL/UA answers are often one short word ("tak", "ні"), which the longer minimum drops. */
        private val TRANSDUCER = VadTuning(minSpeechSec = 0.10f, preRollMs = 600, quietAfterNoiseEnd = true)

        fun forKind(kind: AsrModelKind): VadTuning =
            if (kind == AsrModelKind.TRANSDUCER) TRANSDUCER else VadTuning()
    }
}
