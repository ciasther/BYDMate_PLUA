package com.bydmate.app.voice.session

import com.bydmate.app.ui.overlay.OverlayActions
import com.bydmate.app.voice.VoiceController

/** The buttons of the assistant card, acted on by the voice session. */
internal class CardLink(private val controller: VoiceController) : OverlayActions {
    override fun end() = controller.endByTouch()
    override fun interrupt() = controller.interrupt()
    override fun answer(questionId: Long, index: Int) = controller.answerByTouch(questionId, index)
    override fun undo() = controller.undoByTouch()
}
