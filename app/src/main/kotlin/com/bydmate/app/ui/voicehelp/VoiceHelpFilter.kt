package com.bydmate.app.ui.voicehelp

import com.bydmate.app.voice.HelpCategory
import com.bydmate.app.voice.VoiceText

/** Categories matching [query] by title or phrase, ignoring case and diacritics; a title hit keeps the whole category. */
internal fun filterHelp(categories: List<HelpCategory>, query: String): List<HelpCategory> {
    val needle = VoiceText.searchKey(query)
    if (needle.isEmpty()) return categories
    return categories.mapNotNull { category ->
        if (needle in VoiceText.searchKey(category.title)) return@mapNotNull category
        val phrases = category.phrases.filter { needle in VoiceText.searchKey(it) }
        if (phrases.isEmpty()) null else category.copy(phrases = phrases)
    }
}

/** At most [limit] example phrases containing [query], in help order; the first ones for a blank query. */
internal fun helpSuggestions(categories: List<HelpCategory>, query: String, limit: Int = SUGGESTION_LIMIT): List<String> {
    val needle = VoiceText.searchKey(query)
    return categories.asSequence()
        .flatMap { it.phrases.asSequence() }
        .filter { needle.isEmpty() || needle in VoiceText.searchKey(it) }
        .distinct()
        .take(limit)
        .toList()
}

private const val SUGGESTION_LIMIT = 8
