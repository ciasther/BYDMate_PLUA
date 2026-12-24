package com.bydmate.app.ui.overlay

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.textFault
import com.bydmate.app.ui.theme.BYDMateTheme
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The answers on the card in half of the screen: the driver must read the whole label before touching it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class AnswerButtonsTest {

    /** The width OverlayWindow gives the card in half of the screen. */
    private val cardWidth = (WindowSize.HALF.width - 2 * 16).dp

    private val slots = mapOf(
        "pl" to mapOf("{n}" to "28", "{deg}" to "28 stopni", "{pct}" to "28 procent", "{lvl}" to "28 poziomów", "{name}" to "Dom"),
        "uk" to mapOf("{n}" to "28", "{deg}" to "28 градусів", "{pct}" to "28 відсотків", "{lvl}" to "28 рівнів", "{name}" to "Дім"),
    )

    /** The questions and the button names of the speech table, as they stand on a button. */
    private fun labels(lang: String): List<String> {
        val table = checkNotNull(javaClass.classLoader?.getResource("voice/speech_$lang.tsv")).readText()
        return table.lines().filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }.flatMap { listOf(it[1], it[3]) }
            .map { slots.getValue(lang).entries.fold(it.replace("|", "")) { text, (slot, value) -> text.replace(slot, value) } }
            .distinct().sortedByDescending { it.length }
    }

    /** Every label as it is drawn on its button: [questions] one card under another. */
    private fun buttons(lang: String, questions: List<List<String>>, kind: VoiceQuestion.Kind): Map<String, TextLayoutResult> =
        showScreen(lang, WindowSize.HALF, {
            BYDMateTheme {
                Column(Modifier.verticalScroll(rememberScrollState()).width(cardWidth)) {
                    for (options in questions) {
                        val asking = VoiceUiState.Asking(VoiceQuestion(1, "?", kind, options))
                        AssistantCard(cardModel(CardInput(asking), CardTexts.from(LocalContext.current)), onAction = {})
                    }
                }
            }
        }) { screen ->
            val wanted = questions.flatten().toSet()
            screen.nodes().filter { screen.textOf(it) in wanted }.associate { screen.textOf(it).orEmpty() to screen.layoutOf(it) }
        }

    private fun sizeOf(label: TextLayoutResult): TextUnit = label.layoutInput.style.fontSize

    @Test fun `no answer of the speech table is cut in half of the screen`() {
        for (lang in listOf("pl", "uk")) {
            val labels = labels(lang)
            assertTrue("$lang: ${labels.size}", labels.size > 100)
            val shown = buttons(lang, labels.chunked(4), VoiceQuestion.Kind.CHOICE)
            assertEquals("every label is on a button", labels.toSet(), shown.keys)
            val faults = shown.mapNotNull { (text, label) -> textFault(label)?.let { "$text (${text.length}): $it at ${sizeOf(label)}" } }
            assertEquals("$lang\n" + faults.joinToString("\n"), 0, faults.size)
            assertTrue("$lang: the longest one is really made smaller", sizeOf(shown.getValue(labels.first())) < 26.sp)
        }
    }

    @Test fun `ordinary answers keep the largest text`() {
        val ordinary = mapOf(
            "pl" to listOf(listOf("Tak", "Nie"), listOf("okno kierowcy", "okno pasażera"), listOf("Zamknąć okno", "Anuluj")),
            "uk" to listOf(listOf("Так", "Ні"), listOf("вікно водія", "вікно пасажира"), listOf("Закрити вікно", "Скасувати")),
        )
        for ((lang, questions) in ordinary) {
            for (kind in listOf(VoiceQuestion.Kind.CONFIRM, VoiceQuestion.Kind.CHOICE)) {
                val shown = buttons(lang, questions, kind)
                assertEquals(questions.flatten().toSet(), shown.keys)
                for ((text, label) in shown) {
                    assertEquals("$lang $kind $text", 26.sp, sizeOf(label))
                    assertEquals("$lang $kind $text", null, textFault(label))
                }
            }
        }
    }
}
