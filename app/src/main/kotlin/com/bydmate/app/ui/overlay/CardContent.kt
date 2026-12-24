package com.bydmate.app.ui.overlay

import com.bydmate.app.ui.assist.TalkTone
import com.bydmate.app.voice.CloseReason
import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceUiState

private const val EXAMPLE_AFTER_MS = 3_000L
private const val DWELL_MIN_MS = 2_500L
private const val DWELL_PER_CHAR_MS = 45L
private const val DWELL_MAX_MS = 12_000L

/**
 * What the card is made of. [hint]: an example phrase for Listening, a "say it like this" sentence
 * for NotUnderstood. [elapsed]: the [cardWaitMs] of this state has passed with the microphone open.
 * [announcement]: an automation message shown outside a conversation.
 */
internal data class CardInput(
    val state: VoiceUiState,
    val mic: MicStatus = MicStatus(),
    val hint: String? = null,
    val heard: String? = null,
    val answer: String? = null,
    val elapsed: Boolean = false,
    val announcement: String? = null,
)

private class Face(
    val tone: TalkTone,
    val icon: CardIcon,
    val title: CardText,
    val body: String? = null,
    val heard: String? = null,
)

/** Pure: the whole card from the conversation, the microphone and the texts. */
internal fun cardModel(input: CardInput, texts: CardTexts): CardModel {
    if (input.announcement != null) {
        val message = Face(TalkTone.ASSISTANT, CardIcon.BELL, CardText.MESSAGE, input.announcement)
        return model(message, emptyList(), null, texts, CardText.BUTTON_CLOSE)
    }
    val state = shownState(input)
    // The hint of a finished result is not an example phrase.
    val shown = if (state == input.state) input else input.copy(state = state, hint = null)
    val end = if (state is VoiceUiState.Closing || needsSetup(state)) CardText.BUTTON_CLOSE else CardText.BUTTON_END
    return model(face(shown, texts), buttonRows(state, input.mic.phase, texts), micBar(state, input.mic, texts), texts, end)
}

/** The conversation could not start, and only the assistant setup can help. */
internal fun needsSetup(state: VoiceUiState): Boolean =
    state == VoiceUiState.Closing(CloseReason.NO_MIC) || state is VoiceUiState.Blocked && state.needsSetup

private fun model(face: Face, rows: List<List<CardButton?>>, mic: MicBar?, texts: CardTexts, end: CardText) = CardModel(
    tone = face.tone,
    icon = face.icon,
    title = texts[face.title],
    heard = texts.fill(CardText.YOU, face.heard),
    body = face.body?.trim()?.takeIf { it.isNotEmpty() },
    buttonRows = rows,
    mic = mic,
    endLabel = texts[end],
)

/** What became of the last phrase: stays until the driver speaks again or has had the time to read it. */
internal fun isResult(state: VoiceUiState): Boolean = when (state) {
    is VoiceUiState.Done, is VoiceUiState.NoData, is VoiceUiState.Blocked, is VoiceUiState.NotUnderstood, is VoiceUiState.AgentAnswer -> true
    else -> false
}

private fun shownState(input: CardInput): VoiceUiState {
    val phase = input.mic.phase
    val over = phase == MicPhase.HEARING || (input.elapsed && phase == MicPhase.OPEN)
    return if (over && isResult(input.state)) VoiceUiState.Listening else input.state
}

/** How long the open microphone must stay silent before the card changes on its own; null = it does not. */
internal fun cardWaitMs(state: VoiceUiState, hint: String?): Long? {
    val chars = when (state) {
        VoiceUiState.Listening -> return EXAMPLE_AFTER_MS
        is VoiceUiState.Done -> state.transcript.length + (state.result?.length ?: 0)
        is VoiceUiState.NoData -> state.transcript.length + state.text.length
        is VoiceUiState.Blocked -> (state.transcript?.length ?: 0) + state.reason.length
        is VoiceUiState.NotUnderstood -> state.transcript.length + (hint?.length ?: 0)
        is VoiceUiState.AgentAnswer -> state.text.length
        else -> return null
    }
    return (DWELL_MIN_MS + chars * DWELL_PER_CHAR_MS).coerceAtMost(DWELL_MAX_MS)
}

private fun face(input: CardInput, texts: CardTexts): Face = when (val s = input.state) {
    VoiceUiState.Idle, VoiceUiState.Preparing -> Face(TalkTone.ASSISTANT, CardIcon.BUSY, CardText.PREPARING)
    VoiceUiState.Listening -> listeningFace(input, texts)
    VoiceUiState.Thinking -> Face(TalkTone.ASSISTANT, CardIcon.BUSY, CardText.THINKING)
    is VoiceUiState.Working -> Face(TalkTone.ASSISTANT, CardIcon.BUSY, CardText.WORKING, input.answer, s.transcript)
    is VoiceUiState.Asking -> askingFace(s.question, input)
    is VoiceUiState.Closing -> Face(TalkTone.OFF, CardIcon.ENDED, CardText.CLOSED, closeText(s.reason)?.let { texts[it] })
    is VoiceUiState.AgentAnswer -> Face(TalkTone.ASSISTANT, CardIcon.SPEAKING, CardText.ANSWER, s.text, input.heard)
    is VoiceUiState.Done -> Face(TalkTone.YOU, CardIcon.CHECK, CardText.DONE, s.result, s.transcript)
    is VoiceUiState.NoData -> Face(TalkTone.ASSISTANT, CardIcon.INFO, CardText.NO_DATA, s.text, s.transcript)
    is VoiceUiState.Blocked -> Face(
        TalkTone.FAILED, CardIcon.WARNING, CardText.BLOCKED,
        if (s.needsSetup) texts[CardText.NO_SPEECH] else s.reason, s.transcript,
    )
    is VoiceUiState.NotUnderstood -> Face(
        TalkTone.QUESTION, CardIcon.QUESTION, CardText.NOT_UNDERSTOOD,
        input.hint.orEmpty().ifBlank { texts[CardText.SAY_DIFFERENTLY] }, s.transcript,
    )
}

/** "Speak now" only while the microphone is really open; otherwise the title tells what keeps it shut. */
private fun listeningFace(input: CardInput, texts: CardTexts): Face = when (input.mic.phase) {
    MicPhase.CLOSED, MicPhase.OPENING -> Face(TalkTone.ASSISTANT, CardIcon.BUSY, CardText.PREPARING)
    MicPhase.OPEN -> Face(
        TalkTone.YOU, CardIcon.MIC, CardText.LISTENING,
        texts.fill(CardText.EXAMPLE, input.hint).takeIf { input.elapsed },
    )
    MicPhase.HEARING -> Face(TalkTone.YOU, CardIcon.VOICE, CardText.HEARING)
    MicPhase.BUSY -> Face(TalkTone.ASSISTANT, CardIcon.BUSY, CardText.THINKING)
    MicPhase.SPEAKING -> Face(TalkTone.ASSISTANT, CardIcon.SPEAKING, CardText.SPEAKING, input.answer, input.heard)
}

/** The question keeps its place while the driver answers: only the microphone strip follows the voice. */
private fun askingFace(question: VoiceQuestion, input: CardInput): Face {
    val waiting = when (input.mic.phase) {
        MicPhase.OPEN, MicPhase.HEARING, MicPhase.BUSY -> true
        MicPhase.CLOSED, MicPhase.OPENING, MicPhase.SPEAKING -> false
    }
    val title = if (waiting) CardText.WAITING else CardText.QUESTION
    return Face(TalkTone.QUESTION, CardIcon.QUESTION, title, question.text, input.heard)
}

private fun closeText(reason: CloseReason): CardText? = when (reason) {
    CloseReason.SILENCE -> CardText.CLOSE_SILENCE
    CloseReason.NO_ANSWER -> CardText.CLOSE_NO_ANSWER
    CloseReason.CALL -> CardText.CLOSE_CALL
    CloseReason.PROJECTION -> CardText.CLOSE_PROJECTION
    CloseReason.ERROR -> CardText.CLOSE_ERROR
    CloseReason.NO_MIC -> CardText.CLOSE_NO_MIC
    CloseReason.DONE, CloseReason.USER -> null
}
