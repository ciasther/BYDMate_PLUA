package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack

/** What plain words come to, with the verbs put as commands and what was misheard put right. Pure. */
internal class Judge(lexicon: Lexicon, private val reader: WordReader, private val mishearing: Mishearing, private val forms: VerbForms, private val exit: Exit, private val whole: (List<String>) -> Boolean) {
    private val pack: VoiceLangPack = lexicon.pack
    private val asSaid = AsSaid(lexicon, forms.plea, reader)
    val slips = VerbSlips(pack, mishearing::known)

    fun of(told: List<String>): Understanding {
        val spoken = AskedFor.infinitive(Cooling.asAir(forms.plea.able(reader.placed(told)), pack, reader), pack, reader::orders, reader::names)
        val tokens = forms.plain(spoken)
        val said = asSaid.kept(heard(tokens), told)
        // "niech się otworzy" is no order as plain as "otwórz".
        return if (tokens != spoken && reader.opens(tokens) && !reader.opens(spoken)) Exit.asked(said) else said
    }

    /** "weź mi otwórz przedni bagażnik": what opens or drives is asked about when the words ahead of it are half a question. */
    fun sure(said: Understanding, told: List<String>): Understanding {
        val risky = said is Understanding.Run && Caution.risky(said.result)
        return if (risky && BEGS.containsMatchIn(told.joinToString(" ")) && of(told) != said) Exit.asked(said) else said
    }

    /** "zamknij okna, wcale": a word that only sounds like a known one adds nothing to a command that is whole without it. */
    private fun alone(tokens: List<String>, said: Understanding): Understanding {
        val result = Exit.result(said)?.takeUnless { called(said, it) } ?: return said
        val strange = strange(tokens, said)
        val rest = tokens.filterIndexed { i, _ -> i !in strange }.takeIf { it.size < tokens.size && reader.beside(tokens, strange) && whole(it) } ?: return said
        val bare = Exit.result(heard(rest))?.takeIf { it != result && !adds(it, result) } ?: return said
        val counts = counted(tokens, strange) ?: return said
        val short = said is Understanding.Run && strange.none { tokens[it].length >= LONG }
        val more = adds(result, bare) || strange.first() == 0
        return if (short || more || counts) Understanding.Confirm(bare, Via.NEAR) else said
    }

    /** Named by the driver's own words: an app, a song, a place. */
    private fun called(said: Understanding, result: ParseResult): Boolean =
        APPS.any { it.isInstance(result) } || Exit.titled(said) || Exit.goal(said) || Exit.ownName(said)

    /** Where the words nobody taught stand. */
    private fun strange(tokens: List<String>, said: Understanding): List<Int> {
        val unknown = reader.read(reader.words(tokens)).filterNot { it.known || it.number != null }.map { it.from }.filterNot { tokens[it] in VerbSlips.TORN }
        return unknown.filterNot { mishearing.known(tokens[it]) }.ifEmpty { unknown.takeIf { said is Understanding.Confirm }.orEmpty() }
    }

    /** [result] is [bare] and something more. */
    private fun adds(result: ParseResult, bare: ParseResult): Boolean = parts(result).let { all -> all.none { it is ParseResult.Ask } && all.size > parts(bare).size && all.containsAll(parts(bare)) }

    private fun parts(result: ParseResult): List<Any> = when (result) {
        is ParseResult.Command -> result.commands
        is ParseResult.Sequence -> result.parts.flatMap(::parts)
        else -> listOf(result)
    }

    /** "закрий вікна, мосту" is no "шосту": null when "na osiemnastkę" may well be a number. */
    private fun counted(tokens: List<String>, strange: List<Int>): Boolean? {
        val near = reader.read(reader.words(tokens), approx = true)
        val number = near.any { it.from in strange && it.number != null }
        return if (number && (near.any { it.any("unit.") } || strange.any { tokens.getOrNull(it - 1) in TO })) null else number
    }

    private fun heard(tokens: List<String>): Understanding {
        if (tokens.isEmpty() || tokens.size > MAX_WORDS) return Understanding.None
        mishearing.told(tokens)?.let(exit::settle)?.takeIf { it is Understanding.Run }?.let { return Exit.asked(it) }
        val said = exit.settle(tokens)
        if (said is Understanding.Run && said.via != Via.NEAR) return said
        if (said !is Understanding.Run) slips.mended(tokens)?.let(exit::settle)?.takeIf { it != Understanding.None }?.let { return Exit.asked(it) }
        val mended = mishearing.mended(tokens).takeIf { it != tokens }?.let(exit::settle)?.takeIf { it != Understanding.None && Exit.calledAs(it, tokens) }?.let(Caution::mended)
        return alone(tokens, mended ?: said)
    }

    private companion object {
        const val MAX_WORDS = 40
        val TO = setOf("do", "до")
        val APPS = listOf(ParseResult.AppLaunch::class.java, ParseResult.CloseApp::class.java, ParseResult.CloseNavigator::class.java)
        val BEGS = Regex("(?:^|weź |dawaj |давай )(?:mi|мені) (?=.)")

        /** So long a word is no other by chance. */
        const val LONG = 7
    }
}

private fun WordReader.names(word: String): Boolean = read(words(listOf(word))).any { it.any("obj.") }

/** "włącz ogrzewanie": something to do and to what. */
private fun WordReader.orders(tokens: List<String>): Boolean = read(words(tokens)).let { l -> l.any { it.any("act.") } && l.any { it.any("obj.") } }

/**
 * The words at [strange] stand at the edge of [tokens] and out of the command: right ahead of a verb with a thing of its
 * own, or behind a word that needs no other. "zamknij wszystkie okma" and "fotek podgrzej i włącz klimę" only misname the thing.
 */
private fun WordReader.beside(tokens: List<String>, strange: List<Int>): Boolean {
    val from = strange.first()
    if (strange.last() - from != strange.size - 1) return false
    val rest = tokens.filterIndexed { i, _ -> i !in strange }
    val said = read(words(rest))
    return when {
        rest.isEmpty() -> false
        from == 0 -> said[0].any("act.") && said.drop(1).takeWhile { "join" !in it && !it.any("act.") }.any { it.any("obj.") }
        else -> strange.last() == tokens.lastIndex && rest.last() !in LEADS && !said.last().run { any(OPEN) || any("act.") || any("at.") || any("amt.") }
    }
}

/** "ogrzewanie" of what? */
private val OPEN = setOf("join", "obj.heat", "obj.blow", "obj.massage")

/** What stands behind these is a part of the command. */
private val LEADS = (
    "i a oraz wszystkie wszystkich wszystko cały całą całe oba obie obydwa obydwie na w we do od z ze za pod nad przed przy po dla przez u o " +
        "і й та а всі усі всіх усіх все весь всю обидва обидві обоє у в до від із зі над перед при для через по біля о об"
    ).split(' ').toSet()
