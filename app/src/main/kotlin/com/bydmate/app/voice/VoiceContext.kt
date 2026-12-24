package com.bydmate.app.voice

import com.bydmate.app.voice.free.Answers
import com.bydmate.app.voice.guess.Offer

/** Where a number a command lacks goes: [command] is the dispatch command for it. */
internal enum class NumberSlot(val range: IntRange, private val prefix: String) {
    TEMP(16..33, "设置温度"),
    FAN(1..7, "风量");

    fun command(n: Int): String = "$prefix$n"
}

/** What a question waits for. */
internal sealed interface PendingKind {
    /** "Did you mean [phrase]?": yes runs [result]. */
    class Suggest(val phrase: String, val result: ParseResult, val language: VoiceLanguage) : PendingKind

    /** "Which: A or B?": naming one of [options] runs its commands. */
    class Choice(val options: List<ChoiceOption>, val language: VoiceLanguage) : PendingKind

    /** "How many degrees?": a bare number in [slot]'s range is the answer. */
    class Number(val slot: NumberSlot) : PendingKind

    /** "What shall I do: A, B or C?" about [heard], a phrase nobody understood: the chosen one of [offers]
     *  runs and is remembered. A single one is asked about with yes and no. */
    class Offers(val heard: String, val offers: List<Offer>, val language: VoiceLanguage) : PendingKind
}

/** What a reply to "how many?" holds. */
internal sealed interface NumberAnswer {
    data class Value(val number: Int) : NumberAnswer

    /** A number, but not one the car can be set to. */
    data object OutOfRange : NumberAnswer

    /** No number, or one that belongs to another request. */
    data object None : NumberAnswer
}

/** Reads the driver's reply to a question of the assistant, Polish and Ukrainian. Pure, never throws. */
internal object VoiceContext {
    /** Yes, no, or null when [text] is neither or says more ("nie, pasażera"). Both languages are
     *  understood whatever [language] is: a driver answers "tak" and "так" alike. */
    fun yesNo(text: String, language: VoiceLanguage): Boolean? =
        packs(language).firstNotNullOfOrNull { pack -> read(pack) { yesNo(text) } }

    /** The one of [options] that [text] names, places ("tył") or counts ("ten drugi"); null when none or several. */
    fun answerChoice(text: String, options: List<ChoiceOption>, language: VoiceLanguage): ChoiceOption? =
        packs(language).firstNotNullOfOrNull { pack -> read(pack) { choice(text, options) } }?.singleOrNull()

    fun answerNumber(text: String, slot: NumberSlot, language: VoiceLanguage): NumberAnswer =
        packs(language).firstNotNullOfOrNull { pack -> read(pack) { number(text, slot) }.takeIf { it != NumberAnswer.None } }
            ?: NumberAnswer.None

    private fun <T> read(pack: VoiceLangPack, reading: Answers.() -> T): T? =
        runCatching { Answers.of(pack)?.reading() }.getOrNull()

    private fun packs(language: VoiceLanguage): List<VoiceLangPack> =
        listOf(VoiceLangPack.PL, VoiceLangPack.UK).sortedByDescending { it.language == language }
}
