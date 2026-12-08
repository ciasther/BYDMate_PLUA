package com.bydmate.app.ui.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.bydmate.app.ui.theme.WithAppFontScale

private const val TAG = "OverlayWindows"
// Distance from the top edge to the card; below the DiLink status bar so the card is not clipped.
private const val TOP_MARGIN_DP = 56
// Gap between the card window and the dialog window below it.
private const val DIALOG_GAP_DP = 8
// Width guess until the first layout pass reports the real card width.
private const val CARD_ESTIMATE_DP = 480
// SharedPreferences the persisted card position lives in (shared with the voice feature).
private const val PREFS_NAME = "voice"
private const val KEY_ORB_X_ABS = "orb_x_abs"
private const val KEY_ORB_Y = "orb_y"
// Sentinel for "no saved y yet": 0 is a legitimate saved value, so it cannot be the default.
private const val ORB_Y_UNSET = -1
// Sentinel for "no saved x yet". Int.MIN_VALUE can never be a legitimate saved left-edge offset.
private const val ORB_X_UNSET = Int.MIN_VALUE

/**
 * The card window (touchable, draggable) and the dialog window under it (NOT_TOUCHABLE, so touches
 * pass through). Both are anchored TOP|START: x is an absolute left-edge offset that does not shift
 * when the content width changes. The dialog follows the card's x and sits below its measured
 * height; the position is kept on screen and persisted on drag end.
 */
internal class OverlayWindows(
    private val context: Context,
    private val card: @Composable (onDrag: (Int, Int) -> Unit, onDragEnd: () -> Unit) -> Unit,
    private val dialog: @Composable () -> Unit,
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val metrics = context.resources.displayMetrics
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gapPx = (DIALOG_GAP_DP * metrics.density).toInt()
    private val savedX = prefs.getInt(KEY_ORB_X_ABS, ORB_X_UNSET)
    private val savedY = prefs.getInt(KEY_ORB_Y, ORB_Y_UNSET)
    private val cardParams = params(touchable = true)
    private val dialogParams = params(touchable = false)
    private lateinit var cardView: ComposeView
    private lateinit var dialogView: ComposeView
    private var cardW = 0
    private var cardH = 0
    private var centerPending = savedX == ORB_X_UNSET

    init {
        cardParams.x = if (centerPending) (metrics.widthPixels - (CARD_ESTIMATE_DP * metrics.density).toInt()) / 2 else savedX
        cardParams.y = if (savedY == ORB_Y_UNSET) (TOP_MARGIN_DP * metrics.density).toInt() else savedY
        place()
    }

    fun attach(fontScale: Float): ListeningOverlay.OverlayHandle {
        val cardOwner = OverlayLifecycleOwner().also { it.onCreate() }
        val dialogOwner = OverlayLifecycleOwner().also { it.onCreate() }
        cardView = composeView(cardOwner) { card(::drag, ::saveOnDragEnd) }
        // Only the dialog text follows the in-app text size; the card keeps its fixed sizes.
        dialogView = composeView(dialogOwner) { WithAppFontScale(fontScale) { dialog() } }
        cardView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> onCardLayout(v) }
        wm.addView(cardView, cardParams)
        wm.addView(dialogView, dialogParams)
        return ListeningOverlay.CompositeOverlayHandle(
            listOf(
                ListeningOverlay.RealOverlayHandle(wm, cardView, cardOwner),
                ListeningOverlay.RealOverlayHandle(wm, dialogView, dialogOwner),
            ),
        )
    }

    private fun params(touchable: Boolean): WindowManager.LayoutParams {
        val touch = if (touchable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or touch or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
    }

    private fun composeView(owner: OverlayLifecycleOwner, content: @Composable () -> Unit) = ComposeView(context).apply {
        // Dispose tied to view detach, not the external OverlayLifecycleOwner: DisposeOnViewTreeLifecycleDestroyed
        // registers on the owner asynchronously, so a rapid show->hide could destroy the lifecycle first
        // and crash at DESTROYED.
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        setViewTreeLifecycleOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setContent(content)
    }

    private fun onCardLayout(v: View) {
        if (v.width == 0) return
        if (centerPending) {
            centerPending = false
            cardParams.x = (metrics.widthPixels - v.width) / 2
        }
        cardW = v.width
        cardH = v.height
        if (place()) push()
    }

    /** Keeps the card fully on screen and the dialog under it; true when any coordinate moved. */
    private fun place(): Boolean {
        val x = cardParams.x.coerceIn(0, (metrics.widthPixels - cardW).coerceAtLeast(0))
        val y = cardParams.y.coerceIn(0, (metrics.heightPixels - cardH).coerceAtLeast(0))
        val dialogY = y + cardH + gapPx
        val moved = x != cardParams.x || y != cardParams.y || x != dialogParams.x || dialogY != dialogParams.y
        cardParams.x = x
        cardParams.y = y
        dialogParams.x = x
        dialogParams.y = dialogY
        return moved
    }

    private fun push() {
        try {
            wm.updateViewLayout(cardView, cardParams)
            wm.updateViewLayout(dialogView, dialogParams)
        } catch (e: Exception) {
            Log.w(TAG, "updateViewLayout failed: ${e.message}")
        }
    }

    private fun drag(dx: Int, dy: Int) {
        cardParams.x += dx
        cardParams.y += dy
        place()
        push()
    }

    // Persist only on drag end (not per frame) to avoid a SharedPreferences write every gesture tick.
    private fun saveOnDragEnd() {
        prefs.edit().putInt(KEY_ORB_X_ABS, cardParams.x).putInt(KEY_ORB_Y, cardParams.y).apply()
    }
}
