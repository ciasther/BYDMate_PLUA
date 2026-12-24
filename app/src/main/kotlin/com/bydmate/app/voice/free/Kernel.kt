package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VehicleQuestion

/**
 * The last try at a sentence nobody understood, or took for a question about the state: one plain verb, or words of
 * giving a thing up, with one known thing and any chatter around. Always a question. Pure.
 */
internal class Kernel(private val lexicon: Lexicon, val forms: VerbForms, private val read: (List<String>) -> Understanding) {

    fun over(said: Understanding, tokens: List<String>, words: List<Word>, lexemes: List<Lexeme>): Understanding {
        val question = asked(said)
        return when {
            said is Understanding.Confirm && forms.command(tokens) == null && givenUp(words) -> unwanted(said, tokens, words, lexemes)
            question == VehicleQuestion.DRIVE_MODE -> mode(lexemes)?.let { m -> read(listOf(forms.on) + raw(words, m)) } ?: said
            said != Understanding.None && !tellsState(said) -> said
            else -> found(tokens, words, lexemes) ?: if (question == VehicleQuestion.CABIN_TEMP && lexemes.any { it.any(LIGHTS) }) Understanding.None else said
        }
    }

    /** "jedziemy w zaspy, daj tryb śnieżny" names the mode and does not ask for it. */
    private fun mode(lexemes: List<Lexeme>): Lexeme? {
        val wanted = lexemes.any { "act.on" in it } && lexemes.none { it.any(BLOCKED) || "is.q" in it }
        val modes = lexemes.filter { it.any("mode.") }
        return modes.lastOrNull()?.takeIf { wanted && modes.flatMap { it.ids }.distinct().size == 1 }
    }

    /** What is given up is never offered to be switched on. */
    private fun unwanted(said: Understanding.Confirm, tokens: List<String>, words: List<Word>, lexemes: List<Lexeme>): Understanding =
        found(tokens, words, lexemes) ?: if ((said.result as? ParseResult.Command)?.let { Direction.starts(it, lexemes) } == true) Understanding.None else said

    private fun found(tokens: List<String>, words: List<Word>, lexemes: List<Lexeme>): Understanding? {
        val things = lexemes.filter(::thing)
        // "jak się ochłodzi, to zamknij okno" is for later.
        if (tokens.any { it in WHEN } || lexemes.any { ceases(words, it) }) return null
        val named = things.any { it.any("obj.") || it.any("mode.") }
        if (!named || lexemes.any { it.number != null || it.any(BLOCKED) }) return null
        val command = forms.command(tokens) ?: forms.off.takeIf { givenUp(words) } ?: return null
        val told = listOf(command) + things.filter { "at.me" !in it }.flatMap { raw(words, it) }
        return if (told == tokens) null else Exit.asked(read(told)).takeIf(::offered)
    }

    /** "przestań otwierać okna" asks for no opening. */
    private fun ceases(words: List<Word>, l: Lexeme): Boolean = l.any(CEASES) && forms.command(raw(words, l)) == null

    private fun offered(u: Understanding): Boolean =
        u is Understanding.Which || (u is Understanding.Confirm && !tellsState(u) && Results.commands(u.result).size <= MAX_PARTS)

    /** "po kiego nam X", "X możesz sobie odpuścić" */
    private fun givenUp(words: List<Word>): Boolean = words.indices.any { i -> lexicon.named.at(words, i).any { it.id == "giveup" } }

    private fun thing(l: Lexeme): Boolean = (l.any("obj.") || l.any("mode.") || l.any("at.")) && !l.any("act.")

    private fun tellsState(u: Understanding): Boolean = asked(u)?.let { it == VehicleQuestion.CABIN_TEMP || it.id.endsWith("_state") } == true

    private fun asked(u: Understanding): VehicleQuestion? =
        (((u as? Understanding.Run)?.result ?: (u as? Understanding.Confirm)?.result) as? ParseResult.Ask)?.question

    private companion object {
        val CEASES = setOf("act.quit", "act.stop")
        val WHEN = setOf("jak", "gdy", "kiedy", "jeśli", "jeżeli", "jakby", "gdyby", "як", "коли", "якщо", "якби")
        const val MAX_PARTS = 2
        val LIGHTS = setOf("obj.cabin", "obj.lamp", "obj.lights")
        val BLOCKED = setOf("is.not", "is.except", "is.instead", "is.tell", "is.cond", "is.third", "chat", "later")
    }
}

private fun raw(words: List<Word>, l: Lexeme): List<String> = (l.from until l.to).map { words[it].raw }
