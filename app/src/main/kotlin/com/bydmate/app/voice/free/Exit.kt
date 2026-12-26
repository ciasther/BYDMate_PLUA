package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** The way out of [LocalUnderstanding]: lets [Brake] hold whatever [read] made of the words. [meant]: what a refusal itself asks for. */
internal class Exit(
    private val brake: Brake,
    private val weak: WeakSign,
    private val kernel: Kernel,
    private val meant: (List<Word>, List<Lexeme>) -> Understanding?,
    private val reader: WordReader,
    private val read: (List<String>) -> Understanding,
) {
    private val noMore = NoMore(kernel.forms, read)

    fun settle(tokens: List<String>): Understanding {
        val words = reader.words(tokens)
        val lexemes = reader.read(words)
        val said = weak.both(Rear.named(Direction.kept(read(tokens), lexemes, kernel.forms.way(tokens)), lexemes), words, lexemes)
        noMore.of(said, words, lexemes)?.let { return it }
        val hold = brake.of(words, lexemes) ?: return kernel.over(said, tokens, words, lexemes)
        return when (hold.why) {
            Held.REFUSED -> if (answers(said) || stops(said) || said == meant(words, lexemes)) said else Understanding.None
            Held.REMINDER -> if (answers(said) || named(said)) said else unsupported("reminder")
            Held.DOUBTED -> doubted(said, hold.rest)
            Held.LATER -> later(said, hold.rest)
        }
    }

    /** What is named after "jak" or "boję się" is offered, unless it opens or drives. */
    private fun doubted(said: Understanding, rest: List<String>): Understanding {
        if (goal(said)) return said
        val wish = read(rest).takeIf { it != Understanding.None } ?: said
        return if (answers(wish)) wish else offered(wish)
    }

    /** A clear wish for another time gets an honest "not then"; anything else is as unclear as it was. */
    private fun later(said: Understanding, rest: List<String>): Understanding {
        if (answers(said) || goal(said) || titled(said)) return said
        val wish = if (rest.isEmpty()) Understanding.None else read(rest)
        return if (wish == Understanding.None || answers(wish) || goal(wish)) offered(said) else unsupported("later")
    }

    /** "przypomnij" or "zapisz" with a place or a song of its own. */
    private fun named(u: Understanding): Boolean = u is Understanding.Run && (goal(u) || titled(u))

    companion object {
        /** [u] as a question, however sure it was. */
        fun asked(u: Understanding): Understanding = if (u is Understanding.Run && !answers(u)) Understanding.Confirm(u.result, u.via) else u

        /** [u] as a question, unless it opens or drives. */
        fun offered(u: Understanding): Understanding = when (u) {
            is Understanding.Run -> if (Caution.risky(u.result)) Understanding.None else asked(u)
            is Understanding.Confirm -> if (Caution.risky(u.result)) Understanding.None else u
            is Understanding.Which -> if (u.options.any { Caution.risky(ParseResult.Command(it.commands)) }) Understanding.None else u
            else -> u
        }

        fun unsupported(id: String) = Understanding.Run(ParseResult.Unsupported(id), Via.FREE)

        fun result(u: Understanding): ParseResult? = (u as? Understanding.Run)?.result ?: (u as? Understanding.Confirm)?.result

        fun answers(u: Understanding): Boolean = result(u).let { it is ParseResult.Ask || it is ParseResult.Unsupported }

        fun stops(u: Understanding): Boolean = result(u).let { it == ParseResult.Cancel || it == ParseResult.Undo || it == ParseResult.End || it == ParseResult.CloseNavigator || it is ParseResult.Courtesy }

        /** "jak dojechać do Krakowa" asks for the way itself. */
        fun goal(u: Understanding): Boolean = result(u).let { it is ParseResult.Navigate || it is ParseResult.NavigateSearch || it is ParseResult.Place || it == ParseResult.OpenNavigator }

        /** A song or a place is called what the driver said, not what sounds like it. */
        fun calledAs(u: Understanding, tokens: List<String>): Boolean {
            val name = result(u).let { (it as? ParseResult.PlayMusic)?.query ?: (it as? ParseResult.YouTube)?.query ?: (it as? ParseResult.NavigateSearch)?.query }
            return name == null || name.lowercase() in tokens.joinToString(" ")
        }

        /** Free text, or a name: whatever follows may belong to it. */
        fun titled(u: Understanding): Boolean = result(u).let { it is ParseResult.PlayMusic || it is ParseResult.YouTube || it is ParseResult.NavigateSearch }

        /** All the words are one name the driver gave. */
        fun ownName(u: Understanding): Boolean = u is Understanding.Run && u.result.let { it is ParseResult.RunRule || it is ParseResult.Place || it is ParseResult.SavePlace }
    }
}

/** It goes on with a name: a title, a goal, or what a place is called. */
internal fun Understanding.calls(): Boolean = Exit.titled(this) || Exit.goal(this) || Exit.result(this) is ParseResult.SavePlace
