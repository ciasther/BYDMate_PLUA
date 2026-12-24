package com.bydmate.app.ui.overlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.ui.assist.AssistEntry
import com.bydmate.app.util.appLocalizedContext
import com.bydmate.app.voice.AndroidPhoneSessionGuard
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.PhoneSession
import com.bydmate.app.voice.VoiceUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

/**
 * The one assistant card on the car screen. A conversation drives it with [show], [setStatus],
 * [setMic], [showHeard] / [showAnswer] and [hide]; an automation message uses [announce] and
 * [endAnnouncement]. Everything but [show] / [announce] / [hide] only changes state, so it is safe
 * to call from any thread and before the card is up. The content is [cardModel], the window
 * [OverlayWindow].
 */
@Suppress("TooManyFunctions") // one small entry point per thing the voice stack tells the card
object ListeningOverlay {

    private const val TAG = "ListeningOverlay"

    /** Who acts on the card's buttons; set once by the voice controller. */
    @Volatile var actions: OverlayActions? = null

    // Test seam: the clock of the tap gate.
    internal var nowMs: () -> Long = { System.nanoTime() / 1_000_000L }

    private val card = OverlayCardState { nowMs() }

    // Test-visible reads; the flows themselves stay private so only the mutators below change them.
    internal val heardText: String? get() = card.heard.value
    internal val answerText: String? get() = card.answer.value
    internal val announcementText: String? get() = card.announcement.value
    internal val texts: CardTexts get() = card.texts.value
    internal val state: VoiceUiState get() = card.status.value.state
    internal val taps: CardTapGate get() = card.taps

    /** Re-reads the card texts in the app language (the application context keeps the system one).
     *  Called at every attach and after a language switch; harmless when not shown. */
    fun relocale(context: Context) {
        card.texts.value = CardTexts.from(context.appLocalizedContext())
    }

    /** Sets the state the card renders. [hint]: a bare example phrase for Listening, a whole sentence for
     *  NotUnderstood. Idle means "no conversation" and is ignored, so it cannot wipe the farewell. */
    fun setStatus(state: VoiceUiState, hint: String?) {
        if (state != VoiceUiState.Idle) card.status.value = OverlayCardState.Status(state, hint)
    }

    /** What the microphone really does; the strip under the title shows exactly this. */
    fun setMic(status: MicStatus) {
        card.mic.value = status
    }

    /** Sets the recognized phrase and clears the previous answer. */
    fun showHeard(text: String) {
        card.answer.value = null
        card.heard.value = text
    }

    /** Sets what the assistant says about the phrase; shown while it works or speaks. */
    fun showAnswer(text: String) {
        card.answer.value = text
    }

    fun clearDialog() {
        card.heard.value = null
        card.answer.value = null
    }

    /** Whatever is needed to tear a shown window down again. Kept behind an interface (rather than
     *  raw WindowManager/ComposeView fields) so [hide]'s deferred cleanup can capture a fully
     *  self-contained snapshot -- see [hide] -- and so this object is exercisable from a JVM unit
     *  test without a real Android view/window (ListeningOverlayTest fakes this). */
    internal interface OverlayHandle {
        fun destroy()
    }

    internal class RealOverlayHandle(
        private val wm: WindowManager,
        private val view: ComposeView,
        private val owner: OverlayLifecycleOwner,
    ) : OverlayHandle {
        override fun destroy() {
            try {
                wm.removeView(view)
            } catch (e: Exception) {
                Log.w(TAG, "hide failed: ${e.message}")
            }
            owner.onDestroy()
        }
    }

    // The currently shown window, or null if none. Volatile: attach() commits this on the main
    // thread while hide() may run on any thread (the voice session's own coroutine dispatcher) -- a
    // plain var would not guarantee hide()'s null-out is visible to a show() racing in elsewhere.
    @Volatile private var active: OverlayHandle? = null

    // A hidden window still showing the farewell; gone after its farewell time or with the next attach.
    private val farewell = AtomicReference<OverlayHandle?>(null)

    // Test seam: whether SYSTEM_ALERT_WINDOW is granted. Defaults to the real Settings check;
    // ListeningOverlayTest overrides this so attachWindow actually runs without a real Context.
    internal var permissionCheck: (Context) -> Boolean = { context -> canShow(context) }

    // Test seam: builds and attaches the real window in production. Tests substitute a fake that
    // returns a lightweight OverlayHandle without ever touching WindowManager/ComposeView, so this
    // object is JVM-testable without an Android runtime. An exception here propagates to attach(),
    // which commits `active` only after this returns, so it can never leave a half-built handle.
    internal var attachWindow: (Context) -> OverlayHandle = { context ->
        relocale(context)
        val textScale = LocalePreferences(context).getFontScale()
        val tapped = { action: CardAction -> onAction(action) { AssistEntry.openSetup(context) } }
        OverlayWindow(context) { onDrag, onDragEnd -> card.Content(textScale, tapped, onDrag, onDragEnd) }.attach()
    }

    // Test seam: how the teardown is scheduled, after a delay in ms. WindowManager.removeView must
    // run on the thread that owns the window, so production posts to the main looper; tests inject
    // a synchronous (or manually-fired) poster so no real Looper is needed.
    internal var poster: (Runnable, Long) -> Unit = { r, delayMs -> Handler(Looper.getMainLooper()).postDelayed(r, delayMs) }

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** True while the card is attached for a live conversation or an announcement. */
    fun isShowing(): Boolean = active != null

    /** Shows the card for a conversation. Never stacks a second window: a card already up (an
     *  announcement included) is taken over. */
    suspend fun show(context: Context) {
        attach(context, takeOver = true) { card.startConversation() }
    }

    /** Shows an automation message outside a conversation; false when the card is taken or cannot be shown. */
    suspend fun announce(context: Context, text: String): Boolean =
        attach(context, takeOver = false) { card.announcement.value = text }

    /** Takes the announcement down, unless a conversation has taken the card over meanwhile. */
    fun endAnnouncement() {
        if (card.announcement.value != null) hide()
    }

    private suspend fun attach(context: Context, takeOver: Boolean, prepare: () -> Unit): Boolean {
        if (active != null && !takeOver) return false // cheap fast path; not authoritative, see recheck below
        if (AndroidPhoneSessionGuard(context).current() == PhoneSession.PROJECTION) return false
        if (!permissionCheck(context)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW not granted -- cannot show overlay")
            return false
        }
        return withContext(Dispatchers.Main) {
            // Authoritative guard: two concurrent calls can both get here with nothing shown. The
            // check and the `active = ...` commit both run on the main thread, so they serialize
            // and only one call can attach.
            if (active != null && !takeOver) return@withContext false
            prepare()
            if (active != null) return@withContext true
            farewell.getAndSet(null)?.destroy()
            try {
                // Commit `active` only after attachWindow returns successfully -- if it throws
                // (e.g. addView failure), it stays null, so the next call retries instead of
                // silently no-op'ing forever.
                active = attachWindow(context)
                true
            } catch (e: Exception) {
                Log.e(TAG, "show failed: ${e.message}")
                false
            }
        }
    }

    /** Takes the card down; it stays for a moment when it tells why the conversation is over.
     *  Safe to call when not showing. Clears [active] synchronously, so a show() racing in right
     *  after builds a genuinely new window; the deferred teardown only touches the captured handle
     *  and can never tear down that newer window. */
    fun hide() {
        val handle = active ?: return
        val farewellMs = card.farewellMs()
        if (farewellMs > 0L) {
            farewell.set(handle)
            active = null
            poster(Runnable { if (farewell.compareAndSet(handle, null)) handle.destroy() }, farewellMs)
        } else {
            active = null
            poster(Runnable { handle.destroy() }, 0L)
        }
    }

    /** A button of the card was tapped. [openSetup] opens the assistant setup screen. Main thread. */
    internal fun onAction(action: CardAction, openSetup: () -> Unit = {}) {
        if (!card.taps.accept(action)) return
        when (action) {
            CardAction.End -> end()
            CardAction.Interrupt -> actions?.interrupt()
            CardAction.Undo -> actions?.undo()
            CardAction.Setup -> leaveForSetup(openSetup)
            is CardAction.Answer -> {
                val asked = (state as? VoiceUiState.Asking)?.question?.id
                if (asked == action.questionId) actions?.answer(action.questionId, action.index)
            }
        }
    }

    /** The card goes at once, without a farewell: it would cover the setup screen. */
    private fun leaveForSetup(openSetup: () -> Unit) {
        val shown = active
        active = null
        shown?.destroy()
        farewell.getAndSet(null)?.destroy()
        actions?.end()
        openSetup()
    }

    private fun end() {
        val over = farewell.getAndSet(null)
        if (over != null) {
            // The farewell card is no conversation any more: just put it away.
            over.destroy()
            return
        }
        actions?.end()
        endAnnouncement()
    }
}
