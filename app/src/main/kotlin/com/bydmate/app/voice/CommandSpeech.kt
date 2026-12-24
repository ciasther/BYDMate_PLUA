package com.bydmate.app.voice

import android.util.Log
import com.bydmate.app.voice.speech.ResultKeys
import com.bydmate.app.voice.speech.SpeechJoiner
import com.bydmate.app.voice.speech.SpeechPart
import com.bydmate.app.voice.speech.SpeechRow
import com.bydmate.app.voice.speech.SpeechTable

/** What the assistant says about what it does, Polish and Ukrainian only. The present tense on purpose:
 *  the car takes the command, but nothing confirms that a window has reached its place. */
internal object CommandSpeech {
    private const val TAG = "CommandSpeech"

    private class Speech(val joiner: SpeechJoiner, language: VoiceLanguage) {
        val table: SpeechTable? by lazy {
            runCatching { SpeechTable.load(language) }
                .onFailure { Log.e(TAG, "wording failed to load (${language.code})", it) }
                .getOrNull()
        }
    }

    private val speeches = mapOf(
        VoiceLanguage.PL to Speech(SpeechJoiner(and = "i", then = "oraz", more = "jeszcze"), VoiceLanguage.PL),
        VoiceLanguage.UK to Speech(SpeechJoiner(and = "та", then = "і", more = "ще"), VoiceLanguage.UK),
    )

    /** "Uchylić okno pasażera?" / „Прочинити вікно пасажира?"; null when the result has no wording. */
    fun question(result: ParseResult, language: VoiceLanguage): String? = say(result, language) { it.question }?.let { "$it?" }

    /** The same as one of the things to choose from, vehicle questions included: "Podać zasięg" / „Сказати запас ходу". */
    fun offer(result: ParseResult, language: VoiceLanguage): String? =
        if (result is ParseResult.Ask) speeches[language]?.table?.row("ASK:${result.question.id}")?.question?.head
        else say(result, language) { it.question }

    /** "Otwieram okno pasażera" / „Відчиняю вікно пасажира"; null when the result has no wording. */
    fun doing(result: ParseResult, language: VoiceLanguage): String? = say(result, language) { it.doing }

    /** Short button label of one option: "okno kierowcy". */
    fun option(commands: List<String>, language: VoiceLanguage): String? {
        val speech = speeches[language] ?: return null
        val rows = speech.table?.rows(commands)?.takeIf { it.isNotEmpty() } ?: return null
        return speech.joiner.list(rows.map { it.option })
    }

    private fun say(result: ParseResult, language: VoiceLanguage, form: (SpeechRow) -> SpeechPart): String? {
        val speech = speeches[language] ?: return null
        val parts = parts(result, speech.table ?: return null, form)?.takeIf { it.isNotEmpty() } ?: return null
        return speech.joiner.join(parts)
    }

    /** Null when some action has no wording: a sentence that leaves one out would be a lie. A question asked
     *  along the way is answered, not announced, so it is skipped, as is a courtesy. */
    private fun parts(result: ParseResult, table: SpeechTable, form: (SpeechRow) -> SpeechPart): List<SpeechPart>? =
        when (result) {
            is ParseResult.Command -> table.rows(result.commands)?.map(form)
            is ParseResult.Sequence -> result.parts.filter { it !is ParseResult.Ask && it !is ParseResult.Courtesy }
                .map { parts(it, table, form) ?: return null }.flatten()
            else -> ResultKeys.of(result)?.let { k ->
                table.row(k.key)?.let(form)?.let { part -> listOf(k.name?.let(part::named) ?: part) }
            }
        }
}
