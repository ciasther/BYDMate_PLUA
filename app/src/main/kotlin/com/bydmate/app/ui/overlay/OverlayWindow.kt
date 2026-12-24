package com.bydmate.app.ui.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

private const val TAG = "OverlayWindow"
// Distance from the top edge to the card; below the DiLink status bar so the card is not clipped.
private const val TOP_MARGIN_DP = 56
// Said outright: Android 10 squeezes a WRAP_CONTENT window to 580 dp.
private const val CARD_WIDTH_DP = 760
private const val SIDE_MARGIN_DP = 16
// SharedPreferences the persisted card position lives in (shared with the voice feature).
private const val PREFS_NAME = "voice"
private const val KEY_ORB_X_ABS = "orb_x_abs"
private const val KEY_ORB_Y = "orb_y"
// Sentinel for "no saved y yet": 0 is a legitimate saved value, so it cannot be the default.
private const val ORB_Y_UNSET = -1
// Sentinel for "no saved x yet". Int.MIN_VALUE can never be a legitimate saved left-edge offset.
private const val ORB_X_UNSET = Int.MIN_VALUE

/**
 * The card window: touchable, dragged by its header, anchored TOP|START so x is an absolute
 * left-edge offset. The driver's position is persisted on drag end; the card leaves it only while
 * it is too tall to fit there.
 */
internal class OverlayWindow(
    private val context: Context,
    private val card: @Composable (onDrag: (Int, Int) -> Unit, onDragEnd: () -> Unit) -> Unit,
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    // Read each time: the screen may turn, and the resources may swap the object they hand out.
    private val metrics get() = context.resources.displayMetrics
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val savedX = prefs.getInt(KEY_ORB_X_ABS, ORB_X_UNSET)
    private val savedY = prefs.getInt(KEY_ORB_Y, ORB_Y_UNSET)
    private var cardH = 0
    // Where the driver wants the card; params hold where it fits now.
    private var wantedX: Int? = savedX.takeIf { it != ORB_X_UNSET }  // null: in the middle
    private var wantedY = if (savedY == ORB_Y_UNSET) px(TOP_MARGIN_DP) else savedY
    private val params = WindowManager.LayoutParams(
        cardWidth(),
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }
    private lateinit var view: ComposeView

    init {
        place()
    }

    private fun cardWidth(): Int = minOf(px(CARD_WIDTH_DP), metrics.widthPixels - 2 * px(SIDE_MARGIN_DP))

    private fun px(dp: Int): Int = (dp * metrics.density).toInt()

    fun attach(): ListeningOverlay.OverlayHandle {
        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        view = ComposeView(context).apply {
            // Dispose tied to view detach, not the external OverlayLifecycleOwner: DisposeOnViewTreeLifecycleDestroyed
            // registers on the owner asynchronously, so a rapid show->hide could destroy the lifecycle first
            // and crash at DESTROYED.
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val screen = LocalConfiguration.current
                LaunchedEffect(screen.screenWidthDp, screen.screenHeightDp) { if (place()) push() }
                card(::drag, ::saveOnDragEnd)
            }
        }
        view.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> onCardLayout(v) }
        wm.addView(view, params)
        return ListeningOverlay.RealOverlayHandle(wm, view, owner)
    }

    private fun onCardLayout(v: View) {
        if (v.height == 0) return
        cardH = v.height
        if (place()) push()
    }

    private fun fitX(x: Int): Int = x.coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))

    private fun fitY(y: Int): Int = y.coerceIn(0, (metrics.heightPixels - cardH).coerceAtLeast(0))

    /** Puts the card at the wanted place, or as near as it fits on the screen of now; true when it moved or changed its width. */
    private fun place(): Boolean {
        val oldWidth = params.width
        params.width = cardWidth()
        val x = fitX(wantedX ?: ((metrics.widthPixels - params.width) / 2))
        val y = fitY(wantedY)
        val moved = params.width != oldWidth || x != params.x || y != params.y
        params.x = x
        params.y = y
        return moved
    }

    private fun push() {
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "updateViewLayout failed: ${it.message}") }
    }

    private fun drag(dx: Int, dy: Int) {
        // From where the card is seen, so a pushed-back card follows the finger at once.
        wantedX = fitX(params.x + dx)
        wantedY = fitY(params.y + dy)
        if (place()) push()
    }

    // Persist only on drag end (not per frame) to avoid a SharedPreferences write every gesture tick.
    private fun saveOnDragEnd() {
        val x = wantedX ?: return
        prefs.edit().putInt(KEY_ORB_X_ABS, x).putInt(KEY_ORB_Y, wantedY).apply()
    }
}
