package com.bydmate.app.voice

/** What an utterance the dictionary does not know exactly is taken for ([near]). */
internal sealed interface Near {
    /** A safe near miss: run [result] without asking. */
    data class Run(val result: ParseResult) : Near

    /** Ask "did you mean [phrase]?": [phrase] is spelled with the numbers of the utterance; yes runs [result]. */
    data class Ask(val phrase: String, val result: ParseResult) : Near

    data object None : Near
}

private const val MIN_ASK_CHARS = 5
private const val ASK_PERCENT = 30
private const val ASK_MIN_EDITS = 2
private const val ASK_MAX_EDITS = 4
private const val MIN_NEGATED_REST = 3

/**
 * The ASR slip behind [words]: dictionary phrases are compared with the utterance by edit distance
 * over the letters alone (a glued or split word costs nothing, "#" stands for a number).
 * [Near.Run] needs a phrase within 1 edit (5-9 letters) or 2 (10+) with the same protected words
 * (verbs, sides) and no other phrase at least as near that does something else, and the result must
 * be fuzzy-safe. [Near.Ask] needs the nearest phrases (within 30 % of the letters, at most 4 edits) to
 * agree on one result that may be offered. A negation or a lone short word never matches.
 */
internal fun VoiceDictionary.near(words: List<String>, pack: VoiceLangPack): Near {
    if (!FuzzyWords.withinInputLimit(words) || rejected(words, pack, vocabulary)) return Near.None
    return NearSearch(this, words, pack).decide()
}

private fun rejected(words: List<String>, pack: VoiceLangPack, vocabulary: Set<String>): Boolean {
    if (words.size == 1 && words[0].length < MIN_ASK_CHARS) return true
    return words.any { word ->
        (words.size > 1 && word in pack.negations) ||
            pack.negations.any { n ->
                word.length - n.length >= MIN_NEGATED_REST && word.startsWith(n) && word.substring(n.length) in vocabulary
            }
    }
}

/** The results of the keys at one distance, and the first key (alphabetically) among them. */
private class Nearest {
    val results = HashSet<ParseResult>()
    var first: String? = null

    fun add(phrase: String, found: List<ParseResult>) {
        results.addAll(found)
        if (first.let { it == null || phrase < it }) first = phrase
    }
}

private class NearSearch(private val dict: VoiceDictionary, words: List<String>, private val pack: VoiceLangPack) {
    private val numbers = words.mapNotNull { VoiceNormalizer.number(it) }
    private val query = words.joinToString(" ") { if (VoiceNormalizer.number(it) != null) VoiceDictionary.NUM else it }
    private val letters = query.count { it != ' ' }
    private val spokenProtected = protectedIn(query)
    private val runBudget = FuzzyWords.phraseBudget(letters)
    private val askBand = if (letters < MIN_ASK_CHARS) 0 else (letters * ASK_PERCENT / 100).coerceIn(ASK_MIN_EDITS, ASK_MAX_EDITS)
    private val rows = EditRows().also { it.query(query) }
    private val at = Array(ASK_MAX_EDITS + 1) { Nearest() }
    private var bound = maxOf(runBudget, askBand)
    private var nearest = Int.MAX_VALUE
    private var safest = Int.MAX_VALUE

    fun decide(): Near {
        for ((key, phrases) in dict.byKey) {
            val d = rows.distanceTo(key, bound)
            if (d <= bound) visit(key, phrases, d)
        }
        return runResult()?.let { Near.Run(it) } ?: ask() ?: Near.None
    }

    private fun visit(key: String, phrases: List<DictPhrase>, d: Int) {
        if (key.count { it == '#' } != numbers.size) return
        val results = phrases.mapNotNull { it.resolve(numbers) }
        if (results.isEmpty()) return
        at[d].add(key, results)
        nearest = minOf(nearest, d)
        if (d <= runBudget && d < safest && protectedIn(key) == spokenProtected) safest = d
        bound = minOf(bound, maxOf(nearest, if (safest <= runBudget) safest else runBudget))
    }

    private fun protectedIn(text: String): List<String> = text.split(' ').filter { it in pack.protectedWords }.sorted()

    private fun runResult(): ParseResult? {
        if (safest > runBudget) return null
        val found = (0..safest).flatMapTo(HashSet()) { at[it].results }.singleOrNull()?.takeIf(::fuzzySafe)
        return if (found is ParseResult.Choice) found.copy(approx = true) else found
    }

    private fun ask(): Near.Ask? {
        if (letters < MIN_ASK_CHARS || nearest > askBand) return null
        val found = at[nearest]
        val result = found.results.singleOrNull()?.let(::suggestible) ?: return null
        return Near.Ask(dict.spell(requireNotNull(found.first), numbers), result)
    }
}

private fun fuzzySafe(result: ParseResult): Boolean = when (result) {
    is ParseResult.Ask, is ParseResult.RelativeTemp, is ParseResult.Volume -> true
    is ParseResult.Choice -> result.options.all { o -> o.commands.all { it in FUZZY_SAFE_COMMANDS } }
    is ParseResult.Command -> result.commands.all { it in FUZZY_SAFE_COMMANDS }
    else -> false
}

/** What a question may offer for [result], or null: a choice loses the options holding a never-suggested command. */
private fun suggestible(result: ParseResult): ParseResult? = when (result) {
    is ParseResult.Ask, is ParseResult.RelativeTemp, is ParseResult.Volume, is ParseResult.Media -> result
    is ParseResult.Choice -> offerable(result)
    is ParseResult.Command -> result.takeIf { r -> r.commands.none { it in NEVER_SUGGESTED_COMMANDS } }
    else -> null
}

private fun offerable(choice: ParseResult.Choice): ParseResult? {
    val kept = choice.options.filter { o -> o.commands.none { it in NEVER_SUGGESTED_COMMANDS } }
    return when (kept.size) {
        0 -> null
        1 -> ParseResult.Command(kept[0].commands)
        else -> choice.copy(options = kept)
    }
}
