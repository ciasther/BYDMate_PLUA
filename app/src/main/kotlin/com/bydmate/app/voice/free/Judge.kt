package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** What plain words come to, with the verbs put as commands and what was misheard put right. Pure. */
internal class Judge(lexicon: Lexicon, private val reader: WordReader, private val mishearing: Mishearing, private val forms: VerbForms, private val exit: Exit) {
    private val pack: VoiceLangPack = lexicon.pack
    private val asSaid = AsSaid(lexicon, forms.plea, reader)
    val slips = VerbSlips(pack, mishearing::known)

    fun of(told: List<String>): Understanding {
        val spoken = AskedFor.infinitive(Cooling.asAir(forms.plea.able(told), pack, reader), pack, reader::orders, reader::names)
        val tokens = forms.plain(spoken)
        val said = asSaid.kept(heard(tokens), told)
        // "niech się otworzy" is no order as plain as "otwórz".
        return if (tokens != spoken && reader.opens(tokens) && !reader.opens(spoken)) Exit.asked(said) else said
    }

    private fun heard(tokens: List<String>): Understanding {
        if (tokens.isEmpty() || tokens.size > MAX_WORDS) return Understanding.None
        mishearing.told(tokens)?.let(exit::settle)?.takeIf { it is Understanding.Run }?.let { return Exit.asked(it) }
        val said = exit.settle(tokens)
        if (said is Understanding.Run && said.via != Via.NEAR) return said
        if (said !is Understanding.Run) slips.mended(tokens)?.let(exit::settle)?.takeIf { it != Understanding.None }?.let { return Exit.asked(it) }
        return mishearing.mended(tokens).takeIf { it != tokens }?.let(exit::settle)?.takeIf { it != Understanding.None && Exit.calledAs(it, tokens) }?.let(Caution::mended) ?: said
    }

    private companion object {
        const val MAX_WORDS = 40
    }
}

private fun WordReader.names(word: String): Boolean = read(words(listOf(word))).any { it.any("obj.") }

/** "włącz ogrzewanie": something to do and to what. */
private fun WordReader.orders(tokens: List<String>): Boolean = read(words(tokens)).let { l -> l.any { it.any("act.") } && l.any { it.any("obj.") } }
