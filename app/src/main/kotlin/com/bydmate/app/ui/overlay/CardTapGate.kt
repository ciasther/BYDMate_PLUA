package com.bydmate.app.ui.overlay

private const val REPEAT_MS = 600L
private const val ARM_MS = 400L

/**
 * Lets a touch through only when the driver can have meant it: a second tap on the same button (or
 * on another answer of the same question) within [REPEAT_MS] is dropped, and a button that has just
 * appeared ignores touches for [ARM_MS], so a finger already on its way to the previous button
 * cannot confirm something new. Main thread only.
 */
internal class CardTapGate(private val nowMs: () -> Long) {
    private var shownSince: Map<CardAction, Long> = emptyMap()
    private var lastTapped: Any? = null
    private var lastAtMs = 0L

    /** The buttons now on the card, besides "end", which is always there. */
    fun shown(actions: Collection<CardAction>) {
        val now = nowMs()
        shownSince = actions.associateWith { shownSince[it] ?: now }
    }

    fun accept(action: CardAction): Boolean {
        val now = nowMs()
        if (action != CardAction.End) {
            val since = shownSince[action] ?: return false
            if (now - since < ARM_MS) return false
        }
        val tapped: Any = if (action is CardAction.Answer) action.questionId else action
        if (tapped == lastTapped && now - lastAtMs < REPEAT_MS) return false
        lastTapped = tapped
        lastAtMs = now
        return true
    }
}
