package com.bydmate.app.ui.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import com.bydmate.app.data.nativestack.VehicleKind
import com.bydmate.app.data.remote.DynamicMetric
import com.bydmate.app.data.trips.TripAutoResetMode
import com.bydmate.app.data.trips.TripCounterUi
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.textFault
import com.bydmate.app.ui.theme.BYDMateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The TRIP, tip and fuel dialogs in a split window at the largest text of the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class DashboardDialogsTest {

    private fun state(lang: String): DashboardUiState {
        val uk = lang == "uk"
        val unit = if (uk) "кВт·год/100" else "kWh/100"
        return DashboardUiState(
            currencySymbol = if (uk) "₴" else "zł", insightTone = "warning", effectiveInsightTone = "warning", insightDate = "24.12.2026",
            insightDynamics = listOf(
                DynamicMetric(if (uk) "Витрата" else "Zużycie", "26.7 $unit", "25.4", 5.1, "bad", if (uk) "Поїздки" else "Przejazdy"),
                DynamicMetric(if (uk) "Поїздки" else "Przejazdy", "128", "114", -12.0, "good"),
            ),
            insightInsights = listOf(
                if (uk) "Короткі поїздки — 18 з 24, витрата 26.7 кВт·год/100 км" else "Krótkie przejazdy — 18 z 24, zużycie 26.7 kWh/100 km",
            ),
            vehicleKind = VehicleKind.HYBRID, fuelPercent = 86, fuelRangeKm = 1_050, evRangeKm = 112, engineRpm = 3_450,
            mileageHevKm = 118_432, mileageEvKm = 104_210, fuelTotalL = 8_432.5, fuelPricePerLiter = 58.99,
        )
    }

    private val trip = TripCounterUi(
        km = 18_432.5, kwh = 3_244.1, drivingKwh = 3_010.6, idleKwh = 233.5, cost = 14_014.51, tripCount = 1_284,
        drivingMs = 1_283_940_000L, resetTs = 1_760_000_000_000L,
    )

    private fun dialogs(lang: String): Map<String, @Composable () -> Unit> = mapOf(
        "trip" to @Composable { TripCounterDialog("TRIP 1", trip, state(lang).currencySymbol, TripAutoResetMode.FULL, {}, {}) },
        "tip" to @Composable { InsightDialog(state(lang), {}, {}) },
        "fuel" to @Composable { FuelDetailDialog(state(lang), {}, {}) },
        "engine off" to @Composable { FuelDetailDialog(state(lang).copy(engineRpm = 0), {}, {}) },
    )

    @Test fun `no text of the dialogs is cut or smaller than 14 sp in a split window`() {
        val faults = mutableListOf<String>()
        for (lang in listOf("pl", "uk")) for (size in listOf(WindowSize.THIRD, WindowSize.HALF)) for ((name, dialog) in dialogs(lang)) {
            showScreen(lang, size, { BYDMateTheme(1.3f) { dialog() } }) { screen ->
                val texts = screen.nodes().filter { SemanticsActions.GetTextLayoutResult in it.config }
                assertTrue("$name: ${texts.size}", texts.size >= 6)
                for (node in texts) {
                    val case = "$lang ${size.width} dp $name: ${screen.textOf(node)}"
                    val layout = screen.layoutOf(node)
                    textFault(layout)?.let { faults += "$case: $it" }
                    val input = layout.layoutInput
                    val sizes = input.text.spanStyles.map { it.item.fontSize }.filter { it.isSp } + input.style.fontSize
                    if (sizes.any { it.value < 14f }) faults += "$case: $sizes"
                    val right = node.positionInRoot.x + node.size.width
                    if (node.positionInRoot.x < 0 || right > size.widthPx) faults += "$case: outside the window"
                }
            }
        }
        assertEquals(faults.joinToString("\n"), 0, faults.size)
    }

    @Test fun `a long tip leaves 16 dp above and below the card`() {
        val long = List(30) { "Krótkie przejazdy — $it z 40, zużycie 26.7 kWh/100 km" }
        for (size in listOf(WindowSize.THIRD, WindowSize.HALF, WindowSize.FULL)) for (scale in listOf(1f, 1.3f)) {
            val state = state("pl").copy(insightInsights = long)
            showScreen("pl", size, { BYDMateTheme(scale) { InsightDialog(state, {}, {}) } }) { screen ->
                val case = "${size.width} dp $scale"
                val content = screen.nodes().single { SemanticsProperties.VerticalScrollAxisRange in it.config }
                assertTrue("$case: nothing to scroll", content.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0)
                val card = generateSequence(content) { it.parent }.first { SemanticsActions.OnClick in it.config }
                val top = card.positionInRoot.y / WindowSize.PX_PER_DP
                val below = size.height - top - card.size.height / WindowSize.PX_PER_DP
                assertTrue("$case: $top dp above, $below dp below", top >= 16f && below >= 16f)
            }
        }
    }

    @Test fun `the Ukrainian consumption stays in one line with its unit`() {
        val value = "17,6 кВт·год/100"
        val state = state("uk").let { it.copy(insightDynamics = listOf(it.insightDynamics.first().copy(current = value, previous = "15,2"))) }
        showScreen("uk", WindowSize.THIRD, { BYDMateTheme(1.3f) { InsightDialog(state, {}, {}) } }) { screen ->
            val layout = screen.layoutOf(screen.withText(value))
            assertEquals(value, 1, layout.lineCount)
            assertEquals(null, textFault(layout))
        }
    }
}
