package com.bydmate.app.voice.session

import com.bydmate.app.voice.CloseReason
import com.bydmate.app.voice.CommandSpeech
import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.free.WeakSign
import com.bydmate.app.voice.guess.OfferTexts

/** A question as the driver sees it, and hears it when [spoken] says more than the card, where the buttons name the options. */
internal class QuestionWording(val text: String, val kind: VoiceQuestion.Kind, val options: List<String>, val spoken: String = text)

/** Short texts of the conversation itself, Polish and Ukrainian. */
internal object SessionTexts {
    private const val OFFERED_TEMPS = 5
    private const val DEFAULT_TEMP = 22

    private fun uk(language: VoiceLanguage) = language == VoiceLanguage.UK

    /** [temp]: the temperature set now, null when the car does not say. */
    fun question(kind: PendingKind, pack: VoiceLangPack, temp: Int?): QuestionWording = when (kind) {
        is PendingKind.Suggest -> QuestionWording(
            CommandSpeech.question(kind.result, kind.language) ?: kind.phrase, kind.shown(),
            yesNo(kind.language),
        )
        is PendingKind.Choice -> {
            val names = kind.options.map { it.labels.first() }
            val ways = kind.options.takeIf(WeakSign::bothWays)?.let { OfferTexts.bothWays(it, kind.language) }
            if (ways == null) QuestionWording(pack.choiceQuestion(names), kind.shown(), names) else OfferTexts.whatToDo(kind, ways, kind.language)
        }
        is PendingKind.Number -> QuestionWording(pack.numberQuestion(kind.slot), kind.shown(), offered(kind.slot, temp).map(Int::toString))
        is PendingKind.Offers -> OfferTexts.question(kind, yesNo(kind.language))
    }

    private fun yesNo(language: VoiceLanguage) = if (uk(language)) listOf("Так", "Ні") else listOf("Tak", "Nie")

    private fun offered(slot: NumberSlot, temp: Int?): List<Int> {
        if (slot != NumberSlot.TEMP) return slot.range.toList()
        val first = ((temp ?: DEFAULT_TEMP) - OFFERED_TEMPS / 2).coerceIn(slot.range.first, slot.range.last - OFFERED_TEMPS + 1)
        return List(OFFERED_TEMPS) { first + it }
    }

    /** What to say when the answer was not understood. */
    fun askAgain(asked: Asked): String = when (val kind = asked.kind) {
        is PendingKind.Suggest -> sayYesOrNo(asked.language)
        is PendingKind.Choice -> asked.question.options.joinToString(", ", if (uk(asked.language)) "Скажіть: " else "Powiedz: ")
        is PendingKind.Number -> range(kind.slot, asked.language)
        is PendingKind.Offers -> if (kind.offers.size == 1) sayYesOrNo(asked.language) else OfferTexts.sayWhich(kind.offers.size, asked.language)
    }

    private fun sayYesOrNo(language: VoiceLanguage) = if (uk(language)) "Скажіть: так або ні" else "Powiedz: tak albo nie"

    fun range(slot: NumberSlot, language: VoiceLanguage): String {
        val from = slot.range.first
        val to = slot.range.last
        return when {
            slot != NumberSlot.TEMP -> if (uk(language)) "Від $from до $to" else "Od $from do $to"
            uk(language) -> "Від $from до $to градусів"
            else -> "Od $from do $to stopni"
        }
    }

    fun declined(language: VoiceLanguage): String = if (uk(language)) "Гаразд, залишаю як є" else "Dobrze, zostawiam"

    /** An example phrase for the card while it listens. */
    fun example(language: VoiceLanguage): String? = when (language) {
        VoiceLanguage.PL -> "trochę cieplej"
        VoiceLanguage.UK -> "трохи тепліше"
        else -> null
    }
}

/** Journal reasons and names of actions: Russian for the Russian assistant only. */
internal object SessionLabels {
    /** Journal reasons; other languages read them from the refusal code. */
    fun echo(language: VoiceLanguage): String? = "Эхо своей речи".takeIf { language == VoiceLanguage.RU }
    fun noPhrase(language: VoiceLanguage): String? = "речь не выделена из шума".takeIf { language == VoiceLanguage.RU }
    fun tools(language: VoiceLanguage): String = if (language == VoiceLanguage.RU) "инструменты" else "tools"

    fun music(language: VoiceLanguage): String = named(language, "Музыка", "Muzyka", "Музика", "Music")
    fun navigation(language: VoiceLanguage): String = named(language, "Навигация", "Nawigacja", "Навігація", "Navigation")
    fun navigator(language: VoiceLanguage): String =
        named(language, "Запуск навигатора", "Otwieranie nawigacji", "Відкриття навігатора", "Open the navigator")

    private fun named(language: VoiceLanguage, ru: String, pl: String, uk: String, other: String): String = when (language) {
        VoiceLanguage.RU -> ru
        VoiceLanguage.PL -> pl
        VoiceLanguage.UK -> uk
        else -> other
    }
}

/** Why a session stops: the code of its trace line and what the card says. */
internal enum class SessionStop(val code: String, val reason: CloseReason) {
    SILENCE("silence", CloseReason.SILENCE),
    NO_ANSWER("no-answer", CloseReason.NO_ANSWER),
    KEY("ptt", CloseReason.USER),
    TOUCH("touch", CloseReason.USER),
    CALL("phone-call", CloseReason.CALL),
    PROJECTION("projection", CloseReason.PROJECTION),
    AFTER_COMMAND("auto-close", CloseReason.DONE),
    PLAY_MUSIC("play_music", CloseReason.DONE),
    ASKED_TO("user-stop", CloseReason.DONE),
}
