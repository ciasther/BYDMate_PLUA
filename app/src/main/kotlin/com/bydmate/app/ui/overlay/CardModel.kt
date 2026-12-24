package com.bydmate.app.ui.overlay

import android.content.Context
import androidx.annotation.StringRes
import com.bydmate.app.R
import com.bydmate.app.ui.assist.TalkTone

internal enum class CardIcon { BUSY, MIC, VOICE, SPEAKING, CHECK, INFO, WARNING, QUESTION, ENDED, BELL }

internal sealed interface CardAction {
    data object End : CardAction
    data object Interrupt : CardAction
    data object Undo : CardAction
    /** Opens the assistant setup: something is missing that only the driver can add. */
    data object Setup : CardAction
    data class Answer(val questionId: Long, val index: Int) : CardAction
}

internal enum class ButtonTone { GO, NEUTRAL, OPTION }

internal data class CardButton(val label: String, val action: CardAction, val tone: ButtonTone)

internal enum class MicBarKind { OPEN, PAUSED, OFF }

/** The strip under the title: what the microphone really does. [closesAtMs] is set only while silence is being counted. */
internal data class MicBar(
    val kind: MicBarKind,
    val label: String,
    val level: Float = 0f,
    val closesAtMs: Long? = null,
    val windowMs: Long = 0L,
)

/**
 * Everything the card draws. [heard] is the quoted phrase of the driver, [body] the main text.
 * [buttonRows]: equal columns, null = an empty place that keeps the other buttons where they are.
 */
internal data class CardModel(
    val tone: TalkTone,
    val icon: CardIcon,
    val title: String,
    val heard: String?,
    val body: String?,
    val buttonRows: List<List<CardButton?>>,
    val mic: MicBar?,
    val endLabel: String,
)

/** Every fixed text of the card. */
internal enum class CardText(@StringRes val res: Int) {
    PREPARING(R.string.card_preparing),
    LISTENING(R.string.card_listening),
    HEARING(R.string.card_hearing),
    THINKING(R.string.card_thinking),
    WORKING(R.string.card_working),
    SPEAKING(R.string.card_speaking),
    QUESTION(R.string.card_question),
    WAITING(R.string.card_waiting),
    DONE(R.string.card_done),
    NO_DATA(R.string.card_no_data),
    BLOCKED(R.string.card_blocked),
    NOT_UNDERSTOOD(R.string.card_not_understood),
    ANSWER(R.string.card_answer),
    CLOSED(R.string.card_closed),
    MESSAGE(R.string.card_message),
    YOU(R.string.card_you),
    EXAMPLE(R.string.card_example),
    SAY_DIFFERENTLY(R.string.card_say_differently),
    CLOSE_SILENCE(R.string.card_close_silence),
    CLOSE_NO_ANSWER(R.string.card_close_no_answer),
    CLOSE_CALL(R.string.card_close_call),
    CLOSE_PROJECTION(R.string.card_close_projection),
    CLOSE_ERROR(R.string.card_close_error),
    CLOSE_NO_MIC(R.string.card_close_no_mic),
    NO_SPEECH(R.string.talk_reason_setup),
    MIC_OPENING(R.string.card_mic_opening),
    MIC_ON(R.string.card_mic_on),
    MIC_ANSWER(R.string.card_mic_answer),
    MIC_MORE(R.string.card_mic_more),
    MIC_AGAIN(R.string.card_mic_again),
    MIC_PAUSED(R.string.card_mic_paused),
    MIC_SOON(R.string.card_mic_soon),
    MIC_SPEAKING(R.string.card_mic_speaking),
    MIC_OFF(R.string.card_mic_off),
    BUTTON_END(R.string.card_button_end),
    BUTTON_CLOSE(R.string.card_button_close),
    BUTTON_UNDO(R.string.card_button_undo),
    BUTTON_INTERRUPT(R.string.card_button_interrupt),
    BUTTON_SETUP(R.string.card_button_setup),
}

/** The card texts in one language; a text missing from [byText] is empty. */
internal class CardTexts(private val byText: Map<CardText, String>) {
    operator fun get(text: CardText): String = byText[text].orEmpty()

    /** [text] with its one placeholder filled by [value]; null for a blank value. */
    fun fill(text: CardText, value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }?.let { get(text).replace("%1\$s", it) }

    companion object {
        val BLANK = CardTexts(emptyMap())

        /** [context] must already be in the app language. */
        fun from(context: Context) = CardTexts(CardText.entries.associateWith { context.getString(it.res) })
    }
}
