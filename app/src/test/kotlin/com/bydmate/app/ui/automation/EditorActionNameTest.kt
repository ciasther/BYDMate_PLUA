package com.bydmate.app.ui.automation

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import com.bydmate.app.R
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.theme.BYDMateTheme
import com.bydmate.app.util.appLocalizedContext
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The chosen action in the closed field of the real rule editor, at the largest text of the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class EditorActionNameTest {

    private val languages = listOf("ru", "be", "en", "es", "pl", "pt", "zh", "uk")
    private val heat = mapOf("后视镜加热" to R.string.auto_act_mirror_heat_on, "关闭后视镜加热" to R.string.auto_act_mirror_heat_off)

    private fun isCut(name: TextLayoutResult): Boolean = name.size.width == 0 || name.multiParagraph.didExceedMaxLines ||
        (0 until name.lineCount).any { name.isLineEllipsized(it) }

    /** Lines the name takes in the same width when nothing limits them. */
    private fun linesNeeded(name: TextLayoutResult): Int {
        val input = name.layoutInput
        return TextMeasurer(input.fontFamilyResolver, input.density, input.layoutDirection)
            .measure(input.text, input.style, constraints = Constraints(maxWidth = input.constraints.maxWidth)).lineCount
    }

    /** The names that are cut in a window of [size], each with the room it has and the lines it would take. */
    private fun cutNames(size: WindowSize): List<String> = languages.flatMap { lang ->
        val app = RuntimeEnvironment.getApplication()
        LocalePreferences(app).setLanguage(lang)
        heat.mapNotNull { (command, label) ->
            val text = app.appLocalizedContext().getString(label)
            val rule = EditingRule(name = "x", actions = listOf(ActionDef(command, text)))
            showScreen(lang, size, {
                BYDMateTheme(1.3f) {
                    EditorDialog(rule, rule, emptyList(), false, null, null, {}, {}, {}, true, {}, false, {}, {})
                }
            }) { screen ->
                val name = screen.layoutOf(screen.withText(text))
                val room = name.layoutInput.constraints.maxWidth / WindowSize.PX_PER_DP
                val lines = if (room > 0) "${linesNeeded(name)} lines" else "no room"
                "${size.width} dp $lang: $text: $room dp, $lines".takeIf { isCut(name) }
            }
        }
    }

    @Test fun `the rear window and mirror heat is named in full in a third of the screen`() {
        val cut = cutNames(WindowSize.THIRD)
        val wider = if (cut.isEmpty()) emptyList() else listOf(WindowSize.HALF, WindowSize.TWO_THIRDS, WindowSize.FULL).flatMap { cutNames(it) }
        assertTrue((cut + "--- wider windows ---" + wider).joinToString("\n"), cut.isEmpty())
    }
}
