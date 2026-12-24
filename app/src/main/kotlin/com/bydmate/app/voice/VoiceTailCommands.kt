package com.bydmate.app.voice

/**
 * PL/UK free text the dictionary cannot hold: an utterance that starts with exactly one known
 * prefix ([TailRules]) and goes on with 1..[MAX_TAIL_WORDS] words of literal text. Used only when
 * the exact dictionary match found nothing. Pure.
 */
internal object VoiceTailCommands {

    private const val MAX_TAIL_WORDS = 12
    private const val MAX_HEAD_TOKENS = 10

    // "dawaj/давай" opens more than twenty vehicle commands: a slip of it must never start a route.
    private val EXACT_ONLY = setOf("dawaj", "давай")

    /** [tokens]: [VoiceLangPack.tokens] of the utterance (diacritics kept, fillers still in).
     *  [vocabulary]: the command words of the language; a bare navigation verb ("prowadź") followed by one of them (4+ letters) is a garbled vehicle command, not a search.
     *  [approx]: the prefix may carry an ASR slip, see [nearPrefix]. */
    fun parse(tokens: List<String>, pack: VoiceLangPack, vocabulary: Set<String>, approx: Boolean = false): ParseResult? =
        goal(tokens, pack, vocabulary, approx) ?: turned(tokens, pack)?.let { goal(it, pack, vocabulary, approx = false) }

    /** "zainstaluj yanosika", only exact: tried after every other match has failed. */
    fun parseApp(tokens: List<String>, pack: VoiceLangPack, vocabulary: Set<String>): ParseResult? {
        val rules = pack.tail ?: return null
        val (prefix, used) = longestPrefix(tokens, pack, rules, TailKind.APP_INSTALL) ?: return null
        val name = spoken(tokens, used, pack).untilReason(rules.around)
        return if (name.size in 1..MAX_TAIL_WORDS && !refused(prefix, name, pack, vocabulary)) ParseResult.AppInstall(name.joinToString(" ")) else null
    }

    private fun goal(tokens: List<String>, pack: VoiceLangPack, vocabulary: Set<String>, approx: Boolean): ParseResult? {
        val rules = pack.tail ?: return null
        val (prefix, used) = (if (approx) nearPrefix(tokens, pack, rules) else longestPrefix(tokens, pack, rules, TailKind.NAVIGATE)) ?: return null
        val tail = spoken(tokens, used, pack).untilReason(rules.around).trimmed(rules.around)
        val asks = tail.any { it == "czy" || it == "чи" }
        if (tail.size !in 1..MAX_TAIL_WORDS || asks || refused(prefix, tail, pack, vocabulary)) return null
        val query = tail.joinToString(" ")
        return rules.homeWork[query]?.let { ParseResult.Navigate(it, prefix.go) } ?: ParseResult.NavigateSearch(query, prefix.go)
    }

    /** The words behind the prefix without politeness at the end. */
    private fun spoken(tokens: List<String>, used: Int, pack: VoiceLangPack): List<String> =
        pack.digits(tokens.drop(used)).dropLastWhile { pack.dropFillers(listOf(it)).isEmpty() }

    /** A bare verb followed by a vehicle word is a garbled command; "dawaj" also never takes a number ("dawaj na 22"). */
    private fun refused(prefix: TailPrefix, tail: List<String>, pack: VoiceLangPack, vocabulary: Set<String>): Boolean {
        val exactOnly = prefix.words[0] in EXACT_ONLY
        return ((prefix.words.size == 1 || exactOnly) && tail.any { isVehicleWord(it, pack, vocabulary) }) ||
            (exactOnly && tail.any { w -> w.any(Char::isDigit) })
    }

    /** The longest prefix the head of [tokens] equals once fillers are dropped, and how many tokens
     *  it spans (trailing fillers included, so they never leak into the text). */
    private fun longestPrefix(tokens: List<String>, pack: VoiceLangPack, rules: TailRules, kind: TailKind): Pair<TailPrefix, Int>? =
        longestHit(tokens, pack) { head -> rules.prefixes.firstOrNull { it.kind == kind && it.words == head } }

    /** Like [longestPrefix] for a head within the edit budget of navigation prefixes of the same word
     *  count (spaces cost nothing). */
    private fun nearPrefix(tokens: List<String>, pack: VoiceLangPack, rules: TailRules): Pair<TailPrefix, Int>? {
        val rows = EditRows()
        return longestHit(tokens, pack) { head ->
            val spoken = head.joinToString("")
            rules.prefixes.firstOrNull { it.kind == TailKind.NAVIGATE && it.words[0] !in EXACT_ONLY && it.words.size == head.size && it.isNear(spoken, rows) }
        }
    }

    private fun longestHit(
        tokens: List<String>,
        pack: VoiceLangPack,
        find: (List<String>) -> TailPrefix?,
    ): Pair<TailPrefix, Int>? {
        var best: Pair<TailPrefix, Int>? = null
        for (used in 1..minOf(tokens.size, MAX_HEAD_TOKENS)) {
            val hit = find(pack.dropFillers(tokens.take(used))) ?: continue
            if (best == null || hit.words.size >= best.first.words.size) best = hit to used
        }
        return best
    }

    private fun TailPrefix.isNear(spoken: String, rows: EditRows): Boolean {
        val own = words.joinToString("")
        val budget = FuzzyWords.phraseBudget(own.length)
        return rows.distance(spoken, own, budget) <= budget
    }
}

private const val MIN_VEHICLE_WORD_LENGTH = 4
private val GOAL = setOf("do", "na", "до", "на", "в", "у")

private fun isVehicleWord(word: String, pack: VoiceLangPack, vocabulary: Set<String>): Boolean =
    word.length >= MIN_VEHICLE_WORD_LENGTH && (word in vocabulary || word in pack.protectedWords)

/** "do Krakowa prowadź" with its verb in front; null when it does not close so. */
private fun turned(tokens: List<String>, pack: VoiceLangPack): List<String>? {
    val said = tokens.dropLastWhile { pack.dropFillers(listOf(it)).isEmpty() }
    val turns = said.size > 2 && said.first() in GOAL && pack.tail?.around?.closing?.contains(said.last()) == true
    return if (turns) listOf(said.last()) + said.dropLast(1) else null
}

/** "do przedszkola, bo zaraz zamykają": the name ends where the reason starts. */
private fun List<String>.untilReason(around: TailEdges): List<String> {
    val at = drop(1).indexOfFirst { it in around.reasons }
    return if (at < 0) this else take(at + 1)
}

/** "mi aptekę", "домі проклади": a pronoun before the name and a verb or "nearby" behind it are not a part of it. */
private fun List<String>.trimmed(around: TailEdges): List<String> =
    dropWhile { it in around.pronouns && size > 1 }.dropLastWhile { it in around.trailing && size > 1 }.ifEmpty { this }
