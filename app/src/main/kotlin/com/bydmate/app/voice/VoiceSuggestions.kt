package com.bydmate.app.voice

/**
 * The dictionary phrase nearest to [words] by edit distance over the whole phrase, for a
 * confirmation question; protected words do not apply. Null when too short, too far (30 % of the
 * utterance, at least 2 edits), the nearest is not a question, step, volume or command in
 * [SUGGESTABLE_COMMANDS], or a phrase with another output is less than 2 edits behind it.
 */
internal fun VoiceDictionary.suggest(words: List<String>): VoiceDictionary.Suggestion? {
    val numbers = words.mapNotNull { VoiceNormalizer.number(it) }
    val query = words.joinToString(" ") { if (VoiceNormalizer.number(it) != null) VoiceDictionary.NUM else it }
    val size = words.joinToString(" ").length
    if (words.size < 2 || size < 6 || !FuzzyWords.withinInputLimit(words)) return null
    val (bestD, near) = nearPhrases(query, words.size, maxOf(2, size * 3 / 10), numbers)
    val best = near.filter { it.first == bestD }.minByOrNull { it.second } ?: return null
    val rival = near.any { it.first < bestD + 2 && it.third != best.third }
    if (rival || !suggestible(best.third)) return null
    return VoiceDictionary.Suggestion(spell(best.second, numbers), best.third)
}

/** Best distance and every (distance, key, result) within the bound of [query]; the bound narrows to best + 1 as nearer keys appear. */
private fun VoiceDictionary.nearPhrases(
    query: String,
    wordCount: Int,
    startBound: Int,
    numbers: List<Int>,
): Pair<Int, List<Triple<Int, String, ParseResult>>> {
    var bound = startBound
    var bestD = Int.MAX_VALUE
    val near = ArrayList<Triple<Int, String, ParseResult>>()
    val rows = EditRows()
    for (count in wordCount - 1..wordCount + 1) for (key in keysByWordCount[count].orEmpty()) {
        val d = boundedDistance(rows, query, key, bound) ?: continue
        byKey.getValue(key).mapNotNull { it.resolve(numbers) }.distinct().forEach { near.add(Triple(d, key, it)) }
        if (d < bestD) {
            bestD = d
            bound = minOf(bound, d + 1)
        }
    }
    return bestD to near
}

private fun boundedDistance(rows: EditRows, query: String, key: String, bound: Int): Int? {
    if (Math.abs(key.length - query.length) > bound) return null
    return rows.distance(query, key, bound).takeIf { it <= bound }
}

private fun suggestible(result: ParseResult): Boolean = when (result) {
    is ParseResult.Ask, is ParseResult.RelativeTemp, is ParseResult.Volume -> true
    is ParseResult.Command -> result.commands.all { it in SUGGESTABLE_COMMANDS }
    else -> false
}
