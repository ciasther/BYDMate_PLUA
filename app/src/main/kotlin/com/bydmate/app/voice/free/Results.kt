package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

internal object Results {
    /** Several results as one: vehicle commands in a row become a single command, a lone result stays itself. */
    fun join(results: List<ParseResult>): ParseResult {
        val out = ArrayList<ParseResult>()
        for (r in results.flatMap { if (it is ParseResult.Sequence) it.parts else listOf(it) }) {
            val last = out.lastOrNull()
            if (r is ParseResult.Command && last is ParseResult.Command) {
                out[out.lastIndex] = ParseResult.Command(last.commands + r.commands)
            } else {
                out.add(r)
            }
        }
        return out.map(::together).let { it.singleOrNull() ?: ParseResult.Sequence(it) }
    }

    /** "na nogi i na szybę" said apart is one direction of the air. */
    private fun together(result: ParseResult): ParseResult {
        val said = (result as? ParseResult.Command)?.commands ?: return result
        val glass = said.firstOrNull { it == "吹前挡" || it == "除霜" }
        return if (glass == null || "吹脚" !in said) result else ParseResult.Command(said.map { if (it == "吹脚") "吹脚除霜" else it } - glass)
    }

    /** The commands [result] sends to the car, in order. */
    fun commands(result: ParseResult): List<String> = when (result) {
        is ParseResult.Command -> result.commands
        is ParseResult.Sequence -> result.parts.flatMap(::commands)
        is ParseResult.Choice -> result.options.flatMap { it.commands }
        else -> emptyList()
    }

    /** Two of the commands move the same thing: the sentence contradicts itself. */
    fun clash(results: List<ParseResult>): Boolean {
        val targets = results.flatMap(::commands).map(CommandShape::target)
        return targets.size != targets.toSet().size
    }
}
