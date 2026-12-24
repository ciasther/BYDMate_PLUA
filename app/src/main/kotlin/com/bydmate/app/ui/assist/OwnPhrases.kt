package com.bydmate.app.ui.assist

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceOverlayText
import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.free.LocalUnderstanding
import com.bydmate.app.voice.free.Understanding

/**
 * Phrases with the driver's own names. Only those the assistant takes for exactly that automation or
 * place: a name like "Zamknij okna" may be heard as something else, so it is not offered.
 */
internal class OwnPhrases(private val names: KnownNames, private val language: VoiceLanguage) {
    private val understanding = LocalUnderstanding { names }

    fun rules(limit: Int = LIMIT): List<String> = offered(names.rules, RUN_RULE, limit) { name, result ->
        result == ParseResult.RunRule(name)
    }

    fun places(limit: Int = LIMIT): List<String> = offered(names.places, GO_TO, limit) { name, result ->
        result == ParseResult.Place(name) || isHomeOrWork(name, result)
    }

    /** The place called "Dom" is understood as home. */
    private fun isHomeOrWork(name: String, result: ParseResult): Boolean = result is ParseResult.Navigate &&
        VoiceOverlayText.homeWorkPlaceName(language, result.shortcut).equals(name, ignoreCase = true)

    private fun offered(
        from: List<String>,
        pattern: Map<VoiceLanguage, String>,
        limit: Int,
        fits: (String, ParseResult) -> Boolean,
    ): List<String> {
        val start = pattern[language] ?: return emptyList()
        return from.asSequence().filter { name ->
            val meaning = understanding.understand(start + name, language)
            meaning is Understanding.Run && fits(name, meaning.result)
        }.map { start + it }.take(limit).toList()
    }

    private companion object {
        const val LIMIT = 6
        val RUN_RULE = mapOf(VoiceLanguage.PL to "uruchom automatyzację ", VoiceLanguage.UK to "запусти автоматизацію ")

        // With a colon the name may stay as it was written, without a case ending.
        val GO_TO = mapOf(VoiceLanguage.PL to "nawiguj: ", VoiceLanguage.UK to "навігуй: ")
    }
}
