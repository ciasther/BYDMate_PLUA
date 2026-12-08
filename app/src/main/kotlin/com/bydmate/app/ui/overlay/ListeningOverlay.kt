package com.bydmate.app.ui.overlay

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import com.bydmate.app.R
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.util.appLocalizedContext
import com.bydmate.app.voice.AndroidPhoneSessionGuard
import com.bydmate.app.voice.PhoneSession
import com.bydmate.app.voice.VoiceUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/**
 * Persistent assistant card shown for the whole lifetime of a continuous voice session. It renders
 * the typed [VoiceUiState] (set through [setStatus]) as a colour + icon + title card, see
 * [overlayStatus]; a finished state falls back to listening after a dwell. A second NOT_TOUCHABLE
 * window below it shows the running dialog ("Ты: …" / "Агент: …"). Window mechanics and the
 * persisted position live in [OverlayWindows].
 */
object ListeningOverlay {

    private const val TAG = "ListeningOverlay"

    // Fallback title for callers outside the voice controller (and the warm-up before listening).
    private val textState = MutableStateFlow("")
    private val stateFlow = MutableStateFlow<Pair<VoiceUiState, String?>>(VoiceUiState.Idle to null)
    private val statusLabelsState = MutableStateFlow(OverlayLabels.BLANK)
    // What the card shows right now (after the dwell fall-back); the dialog leaves out rows it repeats.
    private val shownState = MutableStateFlow(OverlayStatus(OverlayKind.LISTENING, ""))
    private val heardState = MutableStateFlow<String?>(null)   // "Ты: …" row text (no label)
    private val answerState = MutableStateFlow<String?>(null)  // "Агент: …" row text (no label)
    // The "Ты:" / "Агент:" captions in the app language; set at attach and by [relocale].
    private val labelsState = MutableStateFlow("" to "")

    // Test-visible reads of the dialog state; the flows themselves stay private so only the three
    // mutators below can change them.
    internal val heardText: String? get() = heardState.value
    internal val answerText: String? get() = answerState.value
    internal val dialogLabels: Pair<String, String> get() = labelsState.value

    /** Re-reads the dialog captions in the app language (the application context keeps the system
     *  one). Called at every attach and after a language switch; harmless when not shown. */
    fun relocale(context: Context) {
        val lc = context.appLocalizedContext()
        labelsState.value = lc.getString(R.string.orb_you) to lc.getString(R.string.orb_agent)
        statusLabelsState.value = OverlayLabels.from(lc)
    }

    /** Sets the assistant state the card renders; [hint] is the "what can I say" line (PL/UK only).
     *  No-op-safe when not shown. */
    fun setStatus(state: VoiceUiState, hint: String?) {
        stateFlow.value = state to hint
    }

    /** Shows the recognized user phrase and clears any previous answer. No-op-safe when not shown --
     *  it only mutates state the dialog window observes, so calling it before [show] is harmless. */
    fun showHeard(text: String) {
        answerState.value = null
        heardState.value = text
    }

    /** Shows the agent's answer under the last heard phrase. No-op-safe when not shown. */
    fun showAnswer(text: String) {
        answerState.value = text
    }

    /** Clears both dialog rows (the block collapses to nothing). No-op-safe when not shown. */
    fun clearDialog() {
        heardState.value = null
        answerState.value = null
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

    /** Wraps the card and dialog handles so [hide]'s single-handle logic tears both windows down. */
    internal class CompositeOverlayHandle(private val handles: List<OverlayHandle>) : OverlayHandle {
        override fun destroy() {
            handles.forEach { it.destroy() }
        }
    }

    // The currently shown window, or null if none. Volatile: show() commits this on the main
    // thread (see show()'s withContext(Dispatchers.Main)) while hide() may run on any thread (the
    // continuous voice session's own coroutine dispatcher) -- a plain var would not guarantee hide()'s
    // synchronous null-out below is visible to a show() racing in on a different thread.
    @Volatile private var active: OverlayHandle? = null

    // Test seam: whether SYSTEM_ALERT_WINDOW is granted. Defaults to the real Settings check;
    // ListeningOverlayTest overrides this so attachWindow actually runs without a real Context.
    internal var permissionCheck: (Context) -> Boolean = { context -> canShow(context) }

    // Test seam: builds and attaches the real window in production. Tests substitute a fake that
    // returns a lightweight OverlayHandle without ever touching WindowManager/ComposeView, so this
    // object is JVM-testable without an Android runtime. Any exception here propagates out of
    // show()'s try block, which must not have committed `active` yet -- attachWindow only returns
    // once the window is actually attached (addView succeeds), so a thrown exception can never
    // leave a half-built handle behind.
    internal var attachWindow: (Context, String) -> OverlayHandle = { context, _ ->
        relocale(context)
        OverlayWindows(
            context,
            card = { onDrag, onDragEnd -> CardContent(onDrag, onDragEnd) },
            dialog = { DialogContent() },
        ).attach(LocalePreferences(context).getFontScale())
    }

    // Test seam: how hide()'s deferred teardown is scheduled. WindowManager.removeView must run on
    // the thread that owns the window, so production posts to the main looper; tests inject a
    // synchronous (or manually-fired) poster so no real Looper is needed.
    internal var poster: (Runnable) -> Unit = { r -> Handler(Looper.getMainLooper()).post(r) }

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** True while the card overlay is attached (a live voice session or another announcement owns it). */
    fun isShowing(): Boolean = active != null

    /** No-op if already shown -- a continuous session must never stack a second window. */
    suspend fun show(context: Context, initial: String) {
        if (active != null) return // cheap fast path; not authoritative, see recheck below
        if (AndroidPhoneSessionGuard(context).current() == PhoneSession.PROJECTION) return
        if (!permissionCheck(context)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW not granted -- cannot show overlay")
            return
        }
        withContext(Dispatchers.Main) {
            // Authoritative guard: two concurrent show() calls can both pass the check above
            // before either reaches this block (it runs on the caller's thread, before the
            // dispatch to Main). Rechecking here means both the check and the `active = ...`
            // commit run on the main thread, so they serialize and only one call can attach.
            if (active != null) return@withContext
            try {
                textState.value = initial
                // Commit `active` only after attachWindow returns successfully -- if it throws
                // (e.g. addView failure), `active` is never assigned and stays null, so the next
                // show() retries instead of silently no-op'ing forever.
                active = attachWindow(context, initial)
            } catch (e: Exception) {
                Log.e(TAG, "show failed: ${e.message}")
            }
        }
    }

    /** Sets the fallback card title (shown while the assistant state is idle); a no-op if not shown. */
    fun update(text: String) {
        textState.value = text
    }

    /** Tears the window down. Safe to call when not showing. Captures the current handle into a
     *  local and clears [active] synchronously so a show() racing in right after hide() builds a
     *  genuinely new window instead of no-op'ing against a handle that is about to be destroyed;
     *  the deferred destroy() below only ever touches the captured local [handle], never the
     *  [active] field, so it can never tear down that newer window. */
    fun hide() {
        val handle = active ?: return
        active = null
        poster(Runnable { handle.destroy() })
    }

    @Composable
    private fun CardContent(onDrag: (Int, Int) -> Unit, onDragEnd: () -> Unit) {
        val (state, hint) = stateFlow.collectAsState().value
        val labels by statusLabelsState.collectAsState()
        val text by textState.collectAsState()
        // Idle only exists outside a typed session (warm-up, automation announcements): show its text.
        val resolved = remember(state, hint, labels, text) {
            if (state == VoiceUiState.Idle) OverlayStatus(OverlayKind.RECOGNIZING, text) else overlayStatus(state, hint, labels)
        }
        var settled by remember { mutableStateOf(false) }
        LaunchedEffect(resolved) {
            shownState.value = resolved
            settled = true
            revertDelayMs(resolved)?.let {
                delay(it)
                shownState.value = overlayStatus(VoiceUiState.Listening, null, labels)
            }
        }
        val shown by shownState.collectAsState()
        OverlayCard(
            status = if (settled) shown else resolved,
            modifier = Modifier.pointerInput(Unit) {
                detectDragGestures(onDragEnd = { onDragEnd() }) { _, drag -> onDrag(drag.x.toInt(), drag.y.toInt()) }
            },
        )
    }

    @Composable
    private fun DialogContent() {
        val (youLabel, agentLabel) = labelsState.collectAsState().value
        val heard by heardState.collectAsState()
        val answer by answerState.collectAsState()
        val shown by shownState.collectAsState()
        OverlayDialog(youLabel, agentLabel, heard, answer, shown)
    }
}
