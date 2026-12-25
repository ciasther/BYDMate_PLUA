package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** "jedziemy do Krakowa, ile mam zasięgu": what is asked of the car behind something only told. Pure. */
internal class LastQuestion(private val reader: WordReader, private val putOff: PutOff, private val judged: (List<String>) -> Understanding) {

    /** The answer to what stands behind the last pause; null when it is no question, or something is ordered or asked before it. */
    fun behind(told: List<String>, paused: Set<String>): Understanding? {
        val at = told.indexOfLast { it in paused }.takeIf { it > 0 } ?: return null
        val question = judged(told.drop(at)).takeIf { it is Understanding.Run && it.result is ParseResult.Ask } ?: return null
        return question.takeIf { tells(told.take(at)) }
    }

    /** "mam mało prądu" only tells, "stan baterii" asks. */
    private fun tells(ahead: List<String>): Boolean =
        !putOff.orders(ahead) && (reader.read(reader.words(ahead)).any { it.any("sym.") } || !Exit.answers(judged(ahead)))
}
