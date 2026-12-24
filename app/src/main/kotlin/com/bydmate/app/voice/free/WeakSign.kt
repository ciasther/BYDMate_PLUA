package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack

/**
 * "daj", "chcę" or a bare name hardly say which way: next to a word nobody knows ("dajże pokój z klimą")
 * both ways are offered instead of "włączyć?". Pure.
 */
internal class WeakSign(private val lexicon: Lexicon) {
    private val polish = lexicon.pack == VoiceLangPack.PL

    fun both(said: Understanding, words: List<Word>, lexemes: List<Lexeme>): Understanding {
        val on = (said as? Understanding.Confirm)?.result as? ParseResult.Command ?: return said
        val opens = on.commands.any { CommandShape.frame(it)?.any("act.open", "act.ajar") == true }
        if (!Direction.starts(on, lexemes) || !doubtful(words, lexemes)) return said
        val off = Opposite.of(on) as? ParseResult.Command ?: return said
        val (yes, no) = if (opens) OPEN.getValue(polish) else SWITCH.getValue(polish)
        return Understanding.Which(listOf(ChoiceOption(yes, on.commands), ChoiceOption(no, off.commands)), said.via)
    }

    private fun doubtful(words: List<Word>, lexemes: List<Lexeme>): Boolean =
        lexemes.any { !it.known && !plays(words, it, BESIDE) } && lexemes.none { it.any("act.") && !plays(words, it, WEAK) }

    private fun plays(words: List<Word>, l: Lexeme, roles: Set<String>): Boolean = lexicon.named.at(words, l.from).any { it.id in roles }

    companion object {
        /** Whether [options] are the two ways of one thing: "włączyć" or "wyłączyć". */
        fun bothWays(options: List<ChoiceOption>): Boolean = options.map { it.labels } in WAYS

        private val WEAK = setOf("weak")
        private val BESIDE = setOf("wish", "noise", "polite")
        private val SWITCH = mapOf(
            true to (listOf("włączyć", "włącz") to listOf("wyłączyć", "wyłącz")),
            false to (listOf("увімкнути", "увімкни") to listOf("вимкнути", "вимкни")),
        )
        private val OPEN = mapOf(
            true to (listOf("otworzyć", "otwórz") to listOf("zamknąć", "zamknij")),
            false to (listOf("відкрити", "відкрий") to listOf("закрити", "закрий")),
        )
        private val WAYS = (SWITCH.values + OPEN.values).map { it.toList() }
    }
}
