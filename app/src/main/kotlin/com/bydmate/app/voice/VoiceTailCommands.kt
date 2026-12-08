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

    // "dawaj/давай" opens more than twenty vehicle commands: a slip of it must never start a route.
    private val EXACT_ONLY = setOf("dawaj", "давай")

    /** [tokens]: [VoiceLangPack.tokens] of the utterance (diacritics kept, fillers still in).
     *  [vocabulary]: the command words of the language; a bare music or navigation verb ("puść",
     *  "prowadź") followed by one of them (4+ letters) is a garbled vehicle command, not a search.
     *  [approx]: the prefix may carry an ASR slip, but only a navigation one (see [nearPrefix]). */
    fun parse(tokens: List<String>, pack: VoiceLangPack, vocabulary: Set<String>, approx: Boolean = false): ParseResult? =
        parseKind(tokens, pack, vocabulary, apps = false, approx = approx)

    /** The app prefixes ("uruchom", "zainstaluj"), only exact: tried after every other match has failed. */
    fun parseApp(tokens: List<String>, pack: VoiceLangPack, vocabulary: Set<String>): ParseResult? =
        parseKind(tokens, pack, vocabulary, apps = true, approx = false)

    private fun parseKind(
        tokens: List<String>,
        pack: VoiceLangPack,
        vocabulary: Set<String>,
        apps: Boolean,
        approx: Boolean,
    ): ParseResult? {
        val rules = pack.tail ?: return null
        val (prefix, used) = (if (approx) nearPrefix(tokens, pack, rules) else longestPrefix(tokens, pack, rules, apps))
            ?: return null
        val spoken = pack.digits(tokens.drop(used)).dropLastWhile { pack.dropFillers(listOf(it)).isEmpty() }
        val suffix = rules.appSuffixes.takeIf { prefix.kind == TailKind.MUSIC }?.firstOrNull { spoken.endsWithSeq(it.words) }
        val tail = spoken.dropLast(suffix?.words?.size ?: 0)
        val app = suffix?.app
        if (tail.isEmpty() || tail.size > MAX_TAIL_WORDS || refused(prefix, tail, pack, vocabulary)) return null
        val query = tail.joinToString(" ")
        return result(prefix, rules, query, app)
    }

    private fun result(prefix: TailPrefix, rules: TailRules, query: String, app: String?): ParseResult = when (prefix.kind) {
        TailKind.NAVIGATE -> rules.homeWork[query]?.let { ParseResult.Navigate(it, prefix.go) }
            ?: ParseResult.NavigateSearch(query, prefix.go)
        TailKind.MUSIC -> if (app == YOUTUBE_SUFFIX_APP) ParseResult.YouTube(query) else ParseResult.PlayMusic(query, app)
        TailKind.YOUTUBE -> ParseResult.YouTube(query)
        TailKind.APP_LAUNCH -> ParseResult.AppLaunch(query)
        TailKind.APP_INSTALL -> ParseResult.AppInstall(query)
    }

    /** A bare verb followed by a vehicle word is a garbled command; "dawaj" also never takes a number ("dawaj na 22"). */
    private fun refused(prefix: TailPrefix, tail: List<String>, pack: VoiceLangPack, vocabulary: Set<String>): Boolean {
        val exactOnly = prefix.words[0] in EXACT_ONLY
        return ((prefix.words.size == 1 || exactOnly) && tail.any { it.isVehicleWord(pack, vocabulary) }) ||
            (exactOnly && tail.any { w -> w.any(Char::isDigit) })
    }

    /** The longest prefix the head of [tokens] equals once fillers are dropped, and how many tokens
     *  it spans (trailing fillers included, so they never leak into the text). */
    private fun longestPrefix(tokens: List<String>, pack: VoiceLangPack, rules: TailRules, apps: Boolean): Pair<TailPrefix, Int>? =
        longestHit(tokens, pack) { head -> rules.prefixes.firstOrNull { it.kind.isApp == apps && it.words == head } }

    /** Like [longestPrefix] for a head within the edit budget of navigation prefixes of the same word
     *  count (spaces cost nothing); null when a music or YouTube prefix is as near as well. */
    private fun nearPrefix(tokens: List<String>, pack: VoiceLangPack, rules: TailRules): Pair<TailPrefix, Int>? {
        val rows = EditRows()
        return longestHit(tokens, pack) { head ->
            val spoken = head.joinToString("")
            rules.prefixes.filter { !it.kind.isApp && it.words[0] !in EXACT_ONLY && it.words.size == head.size && it.isNear(spoken, rows) }
                .takeIf { hits -> hits.all { it.kind == TailKind.NAVIGATE } }?.firstOrNull()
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

    private fun String.isVehicleWord(pack: VoiceLangPack, vocabulary: Set<String>): Boolean =
        length >= MIN_VEHICLE_WORD_LENGTH && (this in vocabulary || this in pack.protectedWords)
}

private fun List<String>.endsWithSeq(seq: List<String>): Boolean =
    size > seq.size && takeLast(seq.size) == seq
