package com.bydmate.app.voice.guess

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.CommandSpeech
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.session.QuestionWording
import com.bydmate.app.voice.session.shown

/** What the assistant says about offers and about the phrases it remembers from them. */
internal object OfferTexts {
    private fun uk(language: VoiceLanguage) = language == VoiceLanguage.UK

    /** The card names the offers on the buttons, the voice in the question. [yesNo]: the buttons of a single one. */
    fun question(kind: PendingKind.Offers, yesNo: List<String>): QuestionWording {
        val labels = kind.offers.map { it.label }
        labels.singleOrNull()?.let { return QuestionWording("$it?", kind.shown(), yesNo) }
        return whatToDo(kind, labels, kind.language, listOf(if (uk(kind.language)) "Жодне" else "Żadne"))
    }

    /** The two ways of one thing by their whole names: "Włączyć klimatyzację", "Wyłączyć klimatyzację". Null when one has no wording. */
    fun bothWays(options: List<ChoiceOption>, language: VoiceLanguage): List<String>? =
        options.map { CommandSpeech.offer(ParseResult.Command(it.commands), language) ?: return null }

    fun whatToDo(kind: PendingKind, labels: List<String>, language: VoiceLanguage, more: List<String> = emptyList()): QuestionWording {
        val (asking, or) = if (uk(language)) "Що зробити" to "чи" else "Co zrobić" to "czy"
        val named = labels.map { it.replaceFirstChar(Char::lowercase) }
        val spoken = "$asking: ${named.dropLast(1).joinToString(", ")} $or ${named.last()}?"
        return QuestionWording("$asking?", kind.shown(), labels + more, spoken)
    }

    /** How to answer a list of [count] offers. */
    fun sayWhich(count: Int, language: VoiceLanguage): String =
        if (uk(language)) listOf("перше", "друге", "третє").take(count).joinToString(", ", "Скажіть: ", " або жодне")
        else listOf("pierwsze", "drugie", "trzecie").take(count).joinToString(", ", "Powiedz: ", " albo żadne")

    fun declined(language: VoiceLanguage): String = if (uk(language)) "Гаразд. Скажіть інакше" else "Dobrze. Powiedz to inaczej"
    fun willRemember(language: VoiceLanguage): String = if (uk(language)) "Запам'ятаю це" else "Zapamiętam to"
    fun forgotten(language: VoiceLanguage): String = if (uk(language)) "Забуваю цю фразу" else "Zapominam ten zwrot"
}
