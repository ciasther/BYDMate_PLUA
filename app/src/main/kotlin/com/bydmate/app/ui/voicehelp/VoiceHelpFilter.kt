package com.bydmate.app.ui.voicehelp

import com.bydmate.app.voice.HelpCategory
import com.bydmate.app.voice.VoiceText

/** Categories with every word of [query] in the title or in a phrase, see [queryStems]; a title hit keeps the whole category. */
internal fun filterHelp(categories: List<HelpCategory>, query: String): List<HelpCategory> {
    val stems = queryStems(query)
    if (stems.isEmpty()) return categories
    return categories.mapNotNull { category ->
        if (hasAll(category.title, stems)) return@mapNotNull category
        val phrases = category.phrases.filter { hasAll(it, stems) }
        if (phrases.isEmpty()) null else category.copy(phrases = phrases)
    }
}

/** At most [limit] phrases that work on their own and contain every word of [query], in help order; the first ones for a blank query. */
internal fun helpSuggestions(categories: List<HelpCategory>, query: String, limit: Int = SUGGESTION_LIMIT): List<String> {
    val stems = queryStems(query)
    return categories.asSequence()
        .flatMap { category -> category.phrases.asSequence().filter { it !in category.examples } }
        .filter { hasAll(it, stems) }
        .distinct()
        .take(limit)
        .toList()
}

/** The words to look for, without case and diacritics; a longer one loses its final vowel, so "okno" also finds "okna". */
private fun queryStems(query: String): List<String> =
    VoiceText.searchKey(query).split(' ').filter { it.isNotEmpty() }
        .map { if (it.length >= STEM_MIN_LENGTH && it.last() in VOWELS) it.dropLast(1) else it }

private fun hasAll(text: String, stems: List<String>): Boolean {
    val key = VoiceText.searchKey(text)
    return stems.all { it in key }
}

private const val STEM_MIN_LENGTH = 4
private const val VOWELS = "aeiouyаеєиіїоуюя"
private const val SUGGESTION_LIMIT = 8
