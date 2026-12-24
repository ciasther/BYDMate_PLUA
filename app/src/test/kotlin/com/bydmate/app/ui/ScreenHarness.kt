package com.bydmate.app.ui

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.bydmate.app.R
import dagger.hilt.internal.GeneratedComponentManager
import java.time.Duration
import java.util.Locale
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.util.ReflectionHelpers

/** Stands in for the Hilt application: some screens ask it for their entry points. */
class EntryPointApp : Application(), GeneratedComponentManager<Any> {
    lateinit var entry: Any
    override fun generatedComponent(): Any = entry
}

/** A window of the car's screen, in dp; 1.5 px per dp as on the head unit. */
internal data class WindowSize(val width: Int, val height: Int = 720) {
    val widthPx get() = (width * PX_PER_DP).toInt()
    val heightPx get() = (height * PX_PER_DP).toInt()

    companion object {
        const val PX_PER_DP = 1.5f
        val FULL = WindowSize(1280)
        val TWO_THIRDS = WindowSize(853)
        val HALF = WindowSize(640)
        val THIRD = WindowSize(427)
    }
}

/**
 * Lays [content] out in an activity of [size] and hands what is on the screen to [check]. Real text measuring needs
 * @GraphicsMode(NATIVE) on the test class.
 */
internal fun <T> showScreen(
    lang: String,
    size: WindowSize,
    content: @Composable () -> Unit,
    host: Class<out ComponentActivity> = ComponentActivity::class.java,
    check: (ShownScreen) -> T,
): T {
    val before = Locale.getDefault()
    Locale.setDefault(Locale(lang))
    val turn = if (size.width > size.height) "land" else "port"
    RuntimeEnvironment.setQualifiers("$lang-w${size.width}dp-h${size.height}dp-$turn-hdpi")
    val controller = Robolectric.buildActivity(host)
    val activity = controller.get()
    activity.setTheme(R.style.Theme_BYDMate)
    controller.create()
    val frames = Frames()
    try {
        val view = ComposeView(activity)
        view.setParentCompositionContext(frames.recomposer)
        view.setContent(content)
        val fill = ViewGroup.LayoutParams.MATCH_PARENT
        activity.setContentView(view, ViewGroup.LayoutParams(fill, fill))
        controller.start().resume().visible()
        val screen = ShownScreen(view, activity.window.decorView, size, frames)
        screen.settle()
        return check(screen)
    } finally {
        frames.stop()
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        Locale.setDefault(before)
    }
}

/** What the driver sees: only placed nodes count, rows measured just to be counted do not. */
internal class ShownScreen(private val view: View, private val decor: View, private var size: WindowSize, private val frames: Frames) {

    @OptIn(ExperimentalComposeUiApi::class)
    fun settle() {
        frames.play(40)
        top().fit()
        frames.play(2)
        // A change inside the window waits for the next drawing, and nothing is drawn here.
        roots(top()).forEach { it.measureAndLayoutForTest() }
        frames.errors.firstOrNull()?.let { throw it }
    }

    /** Another width of the split window while the activity lives on, as its configChanges have it. */
    fun resize(to: WindowSize) {
        size = to
        val turn = if (to.width > to.height) "land" else "port"
        RuntimeEnvironment.setQualifiers("+w${to.width}dp-h${to.height}dp-$turn")
        val now = RuntimeEnvironment.getApplication().resources
        @Suppress("DEPRECATION")
        view.resources.updateConfiguration(now.configuration, now.displayMetrics)
        windows().forEach { it.dispatchConfigurationChanged(now.configuration) }
        settle()
    }

    /** Every node of the topmost window: of the dialog when one is open. */
    fun nodes(): List<SemanticsNode> = roots(top()).flatMap { all(it.semanticsOwner.unmergedRootSemanticsNode) }

    fun texts(): List<String> = nodes().mapNotNull { textOf(it) }

    fun withText(text: String): SemanticsNode = nodes().single { textOf(it) == text }

    fun textOf(node: SemanticsNode): String? = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }

    fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val found = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(found)
        return found.single()
    }

    /** Touches the innermost clickable thing that holds [text]. */
    fun tap(text: String) {
        val target = generateSequence(withText(text)) { it.parent }.first { SemanticsActions.OnClick in it.config }
        checkNotNull(target.config[SemanticsActions.OnClick].action).invoke()
        settle()
    }

    private fun top(): View = windows().lastOrNull { it !== decor } ?: view

    private fun View.fit() {
        measure(
            View.MeasureSpec.makeMeasureSpec(size.widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(size.heightPx, View.MeasureSpec.EXACTLY),
        )
        layout(0, 0, size.widthPx, size.heightPx)
    }

    private fun windows(): List<View> {
        val global = ReflectionHelpers.callStaticMethod<Any>(Class.forName("android.view.WindowManagerGlobal"), "getInstance")
        return ReflectionHelpers.getField<List<View>>(global, "mViews").toList()
    }

    private fun roots(view: View): List<ViewRootForTest> = when (view) {
        is ViewRootForTest -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { roots(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun all(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.filter { it.layoutInfo.isPlaced }.flatMap { all(it) }
}

/** What is wrong with a drawn text, null when all of it is there and no word is split. */
internal fun textFault(label: TextLayoutResult): String? {
    val text = label.layoutInput.text.text
    if (text.isEmpty()) return null
    val lines = 0 until label.lineCount
    return when {
        lines.any { label.isLineEllipsized(it) } || label.multiParagraph.didExceedMaxLines -> "cut"
        lines.any { label.getLineRight(it) - label.getLineLeft(it) > label.size.width + 1.5f } -> "too wide"
        label.getLineBottom(lines.last) > label.size.height + 1.5f -> "too tall"
        lines.drop(1).any { text[label.getLineStart(it) - 1].isLetterOrDigit() && text[label.getLineStart(it)].isLetterOrDigit() } -> "split word"
        else -> null
    }
}

/** Composition on its own clock: the one Compose shares between tests does not survive the first of them. */
internal class Frames {
    val errors = mutableListOf<Throwable>()
    private val clock = BroadcastFrameClock()
    private val job = Job()
    private val context = Dispatchers.Main + clock + job + CoroutineExceptionHandler { _, e -> errors += e }
    val recomposer = Recomposer(context)
    private var time = 0L

    init {
        CoroutineScope(context).launch { recomposer.runRecomposeAndApplyChanges() }
    }

    fun play(count: Int) = repeat(count) {
        time += FRAME_NS
        Snapshot.sendApplyNotifications()
        clock.sendFrame(time)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MS))
    }

    fun stop() {
        recomposer.cancel()
        job.cancel()
    }

    private companion object {
        const val FRAME_NS = 16_666_667L
        const val FRAME_MS = 16L
    }
}
