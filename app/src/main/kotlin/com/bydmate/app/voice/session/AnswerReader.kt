package com.bydmate.app.voice.session

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.NumberAnswer
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceContext
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceText
import com.bydmate.app.voice.guess.Offer
import com.bydmate.app.voice.guess.OfferAnswers

/** What the driver's reply to a question means. */
internal sealed interface Reply {
    data object Yes : Reply
    data object No : Reply
    class Option(val option: ChoiceOption) : Reply
    class Number(val value: Int) : Reply
    /** The driver chose [offer] of the list [of]. */
    class Offered(val of: PendingKind.Offers, val offer: Offer) : Reply
    /** A number, but not one the car can be set to. */
    data object OutOfRange : Reply
    /** No answer: a correction, a new command or something not understood. */
    data object Other : Reply
}

/** Reads the replies to an [Asked] question, Polish and Ukrainian. Pure. */
internal object AnswerReader {
    private val NEGATIVE_START = setOf("nie", "ні", "нє", "нет", "не").map(VoiceText::fold).toSet()

    fun read(asked: Asked, text: String): Reply {
        val yes = VoiceContext.yesNo(text, asked.language)
        val named = when (val kind = asked.kind) {
            is PendingKind.Suggest -> if (yes == true) Reply.Yes else null
            is PendingKind.Choice -> VoiceContext.answerChoice(text, kind.options, asked.language)?.let { Reply.Option(it) }
            is PendingKind.Number -> number(VoiceContext.answerNumber(text, kind.slot, asked.language))
            is PendingKind.Offers -> offered(text, kind, yes)
        }
        return named ?: if (yes == false) Reply.No else Reply.Other
    }

    /** Yes answers a single offer only. */
    private fun offered(text: String, kind: PendingKind.Offers, yes: Boolean?): Reply? {
        if (yes == false || OfferAnswers.refused(text)) return Reply.No
        val offer = if (yes == true) kind.offers.singleOrNull() else OfferAnswers.chosen(text, kind)
        return offer?.let { Reply.Offered(kind, it) }
    }

    private fun number(answer: NumberAnswer): Reply? = when (answer) {
        is NumberAnswer.Value -> Reply.Number(answer.number)
        NumberAnswer.OutOfRange -> Reply.OutOfRange
        NumberAnswer.None -> null
    }

    /** What the button [index] of the question means; null when there is no such button. */
    fun touched(asked: Asked, index: Int): Reply? = when (val kind = asked.kind) {
        is PendingKind.Suggest -> when (index) {
            0 -> Reply.Yes
            1 -> Reply.No
            else -> null
        }
        is PendingKind.Choice -> kind.options.getOrNull(index)?.let { Reply.Option(it) }
        is PendingKind.Number -> asked.question.options.getOrNull(index)?.toIntOrNull()?.let { Reply.Number(it) }
        // The button after the last offer refuses them all.
        is PendingKind.Offers -> kind.offers.getOrNull(index)?.let { Reply.Offered(kind, it) } ?: Reply.No.takeIf { index == kind.offers.size }
    }

    /** "Nie, ..." with something more: whatever follows, the question itself was refused. */
    fun startsWithNo(text: String): Boolean =
        VoiceText.fold(text).split(' ').firstOrNull(String::isNotBlank) in NEGATIVE_START
}

/** The kind of buttons a question gets on the card. */
internal fun PendingKind.shown(): VoiceQuestion.Kind = when (this) {
    is PendingKind.Suggest -> VoiceQuestion.Kind.CONFIRM
    is PendingKind.Choice -> VoiceQuestion.Kind.CHOICE
    is PendingKind.Number -> VoiceQuestion.Kind.NUMBER
    is PendingKind.Offers -> if (offers.size == 1) VoiceQuestion.Kind.CONFIRM else VoiceQuestion.Kind.OFFER
}

/** The trace route of an answer. */
internal fun PendingKind.answerRoute(): String = when (this) {
    is PendingKind.Suggest -> "suggestion"
    is PendingKind.Choice -> "choice"
    is PendingKind.Number -> "number_answer"
    is PendingKind.Offers -> "offer"
}
