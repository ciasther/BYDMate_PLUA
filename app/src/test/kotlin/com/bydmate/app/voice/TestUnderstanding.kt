package com.bydmate.app.voice

import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.free.LocalUnderstanding
import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.free.Understanding

/** What the assistant makes of a sentence, told apart the way tests need it: done at once, or only asked about. */
internal object TestUnderstanding {

    fun of(text: String, language: VoiceLanguage, memory: TurnMemory? = null, names: KnownNames = KnownNames.NONE): Understanding =
        LocalUnderstanding { names }.understand(text, language, memory)

    /** What runs without asking; [ParseResult.Unrecognized] when nothing does. */
    fun ran(text: String, language: VoiceLanguage): ParseResult = ran(of(text, language))

    fun ran(u: Understanding): ParseResult = (u as? Understanding.Run)?.result ?: ParseResult.Unrecognized

    /** What a question offers, several options as a [ParseResult.Choice]; null when nothing is asked. */
    fun asked(text: String, language: VoiceLanguage): ParseResult? = asked(of(text, language))

    fun asked(u: Understanding): ParseResult? = when (u) {
        is Understanding.Confirm -> u.result
        is Understanding.Which -> ParseResult.Choice(u.options)
        else -> null
    }

    /** Every vehicle command of [result], those of its options included. */
    fun commands(result: ParseResult?): List<String> = when (result) {
        is ParseResult.Command -> result.commands
        is ParseResult.Choice -> result.options.flatMap { it.commands }
        is ParseResult.Sequence -> result.parts.flatMap(::commands)
        else -> emptyList()
    }

    /** Runs nothing: refused, asked about, or only a question or a courtesy answered. */
    fun doesNothing(u: Understanding): Boolean = u !is Understanding.Run || onlySays(u.result)

    private fun onlySays(r: ParseResult): Boolean =
        r is ParseResult.Ask || r is ParseResult.Unsupported || r is ParseResult.Courtesy || (r is ParseResult.Sequence && r.parts.all(::onlySays))
}
