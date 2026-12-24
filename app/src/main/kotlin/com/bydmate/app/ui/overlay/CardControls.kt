package com.bydmate.app.ui.overlay

import com.bydmate.app.voice.MicPhase
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceUiState

private const val NUMBER_LABEL = 2
private const val SHORT_LABEL = 4
private const val MEDIUM_LABEL = 10

/** The microphone strip: driven by [mic], [state] only picks the wording. */
internal fun micBar(state: VoiceUiState, mic: MicStatus, texts: CardTexts): MicBar {
    if (state is VoiceUiState.Closing) return MicBar(MicBarKind.OFF, texts[CardText.MIC_OFF])
    val speaking = if (state is VoiceUiState.Asking) CardText.MIC_SOON else CardText.MIC_SPEAKING
    return when (mic.phase) {
        MicPhase.OPEN -> MicBar(MicBarKind.OPEN, texts[openLabel(state)], mic.level, mic.closesAtMs, mic.windowMs)
        MicPhase.HEARING -> MicBar(MicBarKind.OPEN, texts[CardText.MIC_ON], mic.level)
        MicPhase.OPENING -> MicBar(MicBarKind.PAUSED, texts[CardText.MIC_OPENING])
        MicPhase.BUSY -> MicBar(MicBarKind.PAUSED, texts[CardText.MIC_PAUSED])
        MicPhase.SPEAKING -> MicBar(MicBarKind.PAUSED, texts[speaking])
        MicPhase.CLOSED ->
            if (state == VoiceUiState.Preparing) {
                MicBar(MicBarKind.PAUSED, texts[CardText.MIC_OPENING])
            } else {
                MicBar(MicBarKind.OFF, texts[CardText.MIC_OFF])
            }
    }
}

private fun openLabel(state: VoiceUiState): CardText = when {
    state is VoiceUiState.Asking -> CardText.MIC_ANSWER
    state is VoiceUiState.NotUnderstood -> CardText.MIC_AGAIN
    isResult(state) -> CardText.MIC_MORE
    else -> CardText.MIC_ON
}

/** "Undo" always takes the left half and "interrupt" the right one, so neither moves when the other comes or goes. */
internal fun buttonRows(state: VoiceUiState, phase: MicPhase, texts: CardTexts): List<List<CardButton?>> {
    if (state is VoiceUiState.Asking) return questionRows(state.question)
    if (needsSetup(state)) return listOf(listOf(CardButton(texts[CardText.BUTTON_SETUP], CardAction.Setup, ButtonTone.GO)))
    if (state is VoiceUiState.Closing) return emptyList()
    val undo = CardButton(texts[CardText.BUTTON_UNDO], CardAction.Undo, ButtonTone.NEUTRAL)
        .takeIf { state is VoiceUiState.Done && state.canUndo }
    val interrupt = CardButton(texts[CardText.BUTTON_INTERRUPT], CardAction.Interrupt, ButtonTone.GO)
        .takeIf { phase == MicPhase.SPEAKING }
    return if (undo == null && interrupt == null) emptyList() else listOf(listOf(undo, interrupt))
}

private fun questionRows(question: VoiceQuestion): List<List<CardButton?>> {
    if (question.options.isEmpty()) return emptyList()
    val confirm = question.kind == VoiceQuestion.Kind.CONFIRM
    val buttons = question.options.mapIndexed { index, label ->
        val tone = when {
            question.kind == VoiceQuestion.Kind.OFFER && index == question.options.lastIndex -> ButtonTone.NEUTRAL
            !confirm -> ButtonTone.OPTION
            index == 0 -> ButtonTone.GO
            else -> ButtonTone.NEUTRAL
        }
        CardButton(label, CardAction.Answer(question.id, index), tone)
    }
    val columns = if (confirm) 2 else columnsFor(question.options)
    return buttons.chunked(columns).map { row -> row + List(columns - row.size) { null } }
}

/** Up to seven numbers go in one row, long names two. */
private fun columnsFor(labels: List<String>): Int {
    val longest = labels.maxOf { it.length }
    val limit = when {
        longest <= NUMBER_LABEL -> 7
        longest <= SHORT_LABEL -> 6
        longest <= MEDIUM_LABEL -> 3
        else -> 2
    }
    return labels.size.coerceIn(2, limit)
}
