package com.bydmate.app.voice

/**
 * PL/UK free text the dictionary cannot hold: an utterance that starts with exactly one known
 * prefix ([TailRules]) and goes on with 1..[MAX_TAIL_WORDS] words of literal text. Used only when
 * the exact dictionary match found nothing. Pure.
 */
internal object VoiceTailCommands {

    private const val MAX_TAIL_WORDS = 12
    private const val MAX_HEAD_TOKENS = 10
    private const val MIN_VEHICLE_WORD_LENGTH = 4

    /** [tokens]: [VoiceLangPack.tokens] of the utterance (diacritics kept, fillers still in).
     *  [vocabulary]: the command words of the language; a bare music verb ("puść") followed by one
     *  of them (4+ letters) is a garbled vehicle command, not a search. */
    fun parse(tokens: List<String>, pack: VoiceLangPack, vocabulary: Set<String>): ParseResult? {
        val rules = pack.tail ?: return null
        val (prefix, used) = longestPrefix(tokens, pack, rules) ?: return null
        val spoken = pack.digits(tokens.drop(used)).dropLastWhile { pack.dropFillers(listOf(it)).isEmpty() }
        val suffix = rules.appSuffixes.takeIf { prefix.kind == TailKind.MUSIC }?.firstOrNull { spoken.endsWithSeq(it.words) }
        val tail = spoken.dropLast(suffix?.words?.size ?: 0)
        val app = suffix?.app
        if (tail.isEmpty() || tail.size > MAX_TAIL_WORDS) return null
        if (prefix.isBareMusicVerb() && tail.any { it.isVehicleWord(pack, vocabulary) }) return null
        val query = tail.joinToString(" ")
        return when (prefix.kind) {
            TailKind.NAVIGATE -> if (query in rules.homeWork) null else ParseResult.NavigateSearch(query)
            TailKind.MUSIC -> ParseResult.PlayMusic(query, app)
            TailKind.YOUTUBE -> ParseResult.YouTube(query)
        }
    }

    /** The longest prefix the head of [tokens] equals once fillers are dropped, and how many tokens
     *  it spans (trailing fillers included, so they never leak into the text). */
    private fun longestPrefix(tokens: List<String>, pack: VoiceLangPack, rules: TailRules): Pair<TailPrefix, Int>? {
        var best: Pair<TailPrefix, Int>? = null
        for (used in 1..minOf(tokens.size, MAX_HEAD_TOKENS)) {
            val head = pack.dropFillers(tokens.take(used))
            val hit = rules.prefixes.firstOrNull { it.words == head } ?: continue
            if (best == null || hit.words.size >= best.first.words.size) best = hit to used
        }
        return best
    }

    private fun String.isVehicleWord(pack: VoiceLangPack, vocabulary: Set<String>): Boolean =
        length >= MIN_VEHICLE_WORD_LENGTH && (this in vocabulary || this in pack.protectedWords)

    private fun TailPrefix.isBareMusicVerb() = kind == TailKind.MUSIC && words.size == 1

    private fun List<String>.endsWithSeq(seq: List<String>): Boolean =
        size > seq.size && takeLast(seq.size) == seq
}
