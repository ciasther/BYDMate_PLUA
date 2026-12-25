package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** "chłodzenie", "охолодження": the air conditioning, unless a seat, the fridge or anything else is named to be cooled. Pure. */
internal object Cooling {
    private val NAMED = Regex("(chłodzeni|охолодженн).*")
    private val OFFER = Regex("^(?:co powiesz na|co ty na|co sądzisz o|що скажеш про|що скажеш на|як щодо|як тобі) ")
    private val OTHER = listOf("obj.", "at.", "amt.", "cmp.", "unit.degree")
    private val PLAIN = setOf("obj.car", "obj.here", "at.me", "is.near")
    private val BOUND = setOf("is.not", "is.without", "is.except", "is.instead", "is.q", "is.if", "act.cool", "act.aim")

    fun asAir(tokens: List<String>, pack: VoiceLangPack, reader: WordReader): List<String> {
        val at = tokens.indexOfFirst(NAMED::matches)
        if (at < 0) return tokens
        val beside = reader.read(reader.words(tokens.filterIndexed { i, _ -> i != at }.drop(OFFER.find(tokens.joinToString(" "))?.value?.count { it == ' ' } ?: 0)))
        // "chłodzenie napojów": what the next word names is cooled.
        val next = tokens.getOrNull(at + 1)?.let { reader.read(reader.words(listOf(it))).first() }
        if (beside.any(::other) || next?.known == false) return tokens
        val air = if (pack == VoiceLangPack.PL) "klimatyzację" else "кондиціонер"
        return tokens.mapIndexed { i, t -> if (i == at) air else t }
    }

    private fun other(l: Lexeme): Boolean =
        l.number != null || l.any(BOUND) || (OTHER.any(l::any) && !l.any(PLAIN))
}
