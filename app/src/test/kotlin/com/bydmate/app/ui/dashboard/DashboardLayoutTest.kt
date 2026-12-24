package com.bydmate.app.ui.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.bydmate.app.R
import com.bydmate.app.cluster.ClusterEntryPoint
import com.bydmate.app.data.local.entity.TripEntity
import com.bydmate.app.ui.EntryPointApp
import com.bydmate.app.ui.ShownScreen
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.assist.AssistEntryPoint
import com.bydmate.app.ui.assist.TalkStatus
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.textFault
import com.bydmate.app.ui.theme.BYDMateTheme
import com.bydmate.app.voice.MicStatus
import com.bydmate.app.voice.VoiceController
import com.bydmate.app.voice.VoiceUiState
import dagger.hilt.internal.GeneratedComponent
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The main screen in the windows of the car: the full screen, two thirds, a half and a third of it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], application = EntryPointApp::class)
class DashboardLayoutTest {

    private companion object {
        const val TRIPS = "Ostatnie przejazdy"
        const val DURATION = "dług."
        const val SUGGESTION = "podgrzej kierownicę"

        /** The bottom bar of the app takes this much of the height. */
        const val NAV_BAR_DP = 80
        val TRIP_TIME = Regex("""\d\d\.\d\d\s+\d\d:\d\d – """)
    }

    @Before fun entryPoints() {
        val voice = mockk<VoiceController>(relaxed = true)
        every { voice.state } returns MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
        every { voice.mic } returns MutableStateFlow(MicStatus())
        every { voice.listening } returns MutableStateFlow(false)
        val entry = mockk<AssistEntryPoint>(
            relaxed = true, moreInterfaces = arrayOf(ClusterEntryPoint::class, GeneratedComponent::class),
        )
        every { entry.voiceController() } returns voice
        (RuntimeEnvironment.getApplication() as EntryPointApp).entry = entry
    }

    /** The card takes its model from the screen's own store, so the ready one is put there first. */
    private fun storeWithTalk(): ViewModelStoreOwner {
        val talk = mockk<TalkCardViewModel>(relaxed = true)
        every { talk.state } returns MutableStateFlow(TalkCardState(ready = true, suggestions = listOf(SUGGESTION, "zimno mi", "puść muzykę")))
        every { talk.status } returns MutableStateFlow(TalkStatus.IDLE)
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = talk as T
        }
        ViewModelProvider(owner, factory)[TalkCardViewModel::class.java]
        return owner
    }

    private val week = DashboardUiState(
        soc = 72, odometer = 18_432.5, totalKm = 447.4, totalKwh = 78.9, avgConsumption = 17.6, totalCost = 67.1, tripCount = 7,
        recentTrips = List(7) { i ->
            val start = 1_760_000_000_000L - i * 18_000_000L
            TripEntity(
                id = i + 1L, startTs = start, endTs = start + 2_880_000L, distanceKm = 31.8, kwhConsumed = 4.8,
                kwhPer100km = 15.2, socStart = 78, socEnd = 74, cost = 4.1,
            )
        },
        isServiceRunning = true, currencySymbol = "zł", avgBatTemp = 14, voltage12v = 13.4, exteriorTemp = 3, insideTemp = 21,
        estimatedRangeKm = 318.0, currentSoh = 98f, consumption = 16.9,
    )

    private val shownState = MutableStateFlow(week)

    private fun <T> dashboard(size: WindowSize, textScale: Float = 1f, lang: String = "pl", check: (ShownScreen) -> T): T {
        val owner = storeWithTalk()
        val model = mockk<DashboardViewModel>(relaxed = true)
        every { model.uiState } returns shownState
        return showScreen(lang, size, {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                BYDMateTheme(textScale) {
                    Box(Modifier.padding(bottom = NAV_BAR_DP.dp)) { DashboardScreen({}, {}, {}, {}, {}, model) }
                }
            }
        }, check = check)
    }

    private fun ShownScreen.left(text: String) = withText(text).positionInRoot.x / WindowSize.PX_PER_DP

    /** Trips on the screen; rows measured only to be counted all lie at one place. */
    private fun ShownScreen.trips(): Int = nodes().filter { TRIP_TIME.containsMatchIn(textOf(it).orEmpty()) }
        .groupBy { it.positionInRoot.y }.count { it.value.size == 1 }

    @Test fun `only a third of the screen goes without the duration column`() {
        val shown = listOf(WindowSize.THIRD, WindowSize.HALF, WindowSize.TWO_THIRDS, WindowSize.FULL)
            .associate { size -> size.width to dashboard(size) { DURATION in it.texts() } }
        assertEquals(mapOf(427 to false, 640 to true, 853 to true, 1280 to true), shown)
    }

    @Test fun `the full screen has two columns, a part of it one`() {
        for (size in listOf(WindowSize.THIRD, WindowSize.HALF, WindowSize.TWO_THIRDS)) {
            dashboard(size) { screen ->
                assertTrue("$size: ${screen.left(TRIPS)}", screen.left(TRIPS) < 40)
                assertEquals("$size: every trip up to six, the rest by scrolling", 6, screen.trips())
            }
        }
        dashboard(WindowSize.FULL) { screen ->
            assertTrue("${screen.left(TRIPS)}", screen.left(TRIPS) > 0.35f * 1280)
            assertTrue("the assistant is in the same column", screen.left(SUGGESTION) > 0.35f * 1280)
        }
    }

    @Test fun `the full screen shows trips at the largest text too`() {
        val usual = dashboard(WindowSize.FULL) { it.trips() }
        val large = dashboard(WindowSize.FULL, textScale = 1.3f) { it.trips() }
        assertTrue("usual $usual, large $large", large in 2..usual)
    }

    /** Every tip the app writes by itself, title and short text, with a large number in it. */
    private fun tips(): List<Pair<String, String>> {
        val app = RuntimeEnvironment.getApplication()
        val names = R.string::class.java.fields.map { it.name }.filter { it.startsWith("local_insight_") }.toSet()
        val values = listOf(Regex("%(\\d+\\$)?\\.0f") to "114", Regex("%(\\d+\\$)?\\.1f") to "26.7", Regex("%(\\d+\\$)?d") to "85")
        fun text(name: String): String {
            val raw = app.resources.getText(app.resources.getIdentifier(name, "string", app.packageName)).toString()
            return values.fold(raw) { filled, (slot, value) -> filled.replace(slot, value) }.replace("%%", "%")
        }
        return names.filter { "_summary" in it }.flatMap { summary ->
            val title = summary.substringBefore("_summary") + "_title"
            listOf(title, title + "_month").filter { it in names }.map { text(it) to text(summary) }
        }
    }

    private val large = 1.3f

    /** Texts beside the screen; the row of phrases to try scrolls sideways on purpose. */
    private fun ShownScreen.outside(width: Int): List<String> = nodes().filter { node ->
        val edge = node.positionInRoot.x + node.size.width
        textOf(node) != null && (node.positionInRoot.x < -1 || edge > width * WindowSize.PX_PER_DP + 1) &&
            generateSequence(node) { it.parent }.none { SemanticsProperties.HorizontalScrollAxisRange in it.config }
    }.map { textOf(it).orEmpty() }

    @Test fun `the whole tip is shown at the largest text and in a third of the screen, nothing leaves the screen`() {
        val windows = listOf(WindowSize.FULL to large, WindowSize.THIRD to 1f, WindowSize.THIRD to large)
        val faults = mutableListOf<String>()
        for (lang in listOf("pl", "uk")) for ((size, scale) in windows) {
            shownState.value = week
            dashboard(size, scale, lang) { screen ->
                val all = tips()
                assertTrue("${all.size} tips: $all", all.size > 10 && all.none { (title, summary) -> "%1" in title + summary })
                for ((title, summary) in all) {
                    shownState.value = week.copy(insightTitle = title, insightSummary = summary)
                    screen.settle()
                    val case = "$lang ${size.width} dp $scale"
                    for (text in listOf(title, summary)) {
                        val node = screen.withText(text)
                        textFault(screen.layoutOf(node))?.let { faults += "$case: $text: $it" }
                        val bottom = (node.positionInRoot.y + node.size.height) / WindowSize.PX_PER_DP
                        if (size == WindowSize.FULL && bottom > size.height - NAV_BAR_DP) faults += "$case: $text ends at $bottom dp"
                    }
                    screen.outside(size.width).forEach { faults += "$case: outside: $it" }
                }
            }
        }
        assertEquals(faults.distinct().joinToString("\n"), 0, faults.size)
    }

    @Test fun `the odometer has Cyrillic kilometres in Ukrainian only`() {
        for (lang in listOf("pl", "uk", "ru", "be", "en", "es", "pt", "zh")) {
            val shown = dashboard(WindowSize.FULL, lang = lang) { screen -> screen.texts().filter { it.startsWith("18432") } }
            assertEquals("$lang: $shown", if (lang == "uk") "км" else "km", shown.single().substringAfter(' '))
        }
    }
}
