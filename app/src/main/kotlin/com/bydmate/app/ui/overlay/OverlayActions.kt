package com.bydmate.app.ui.overlay

/** What the driver can do by touching the assistant card. Called on the main thread. */
interface OverlayActions {
    fun end()
    fun interrupt()
    fun answer(questionId: Long, index: Int)
    fun undo()
}
