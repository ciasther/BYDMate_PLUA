package com.bydmate.app.ui.automation

import android.content.Context
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.RuleEntity
import com.bydmate.app.data.local.entity.TriggerDef
import com.bydmate.app.data.vehicle.VehicleApi
import com.bydmate.app.ui.ShownScreen
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.textFault
import com.bydmate.app.ui.theme.BYDMateTheme
import com.bydmate.app.util.appLocalizedContext
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The rule editor of the real Automation tab in one column and in two; only the car and the database are stand-ins. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29])
class EditorLayoutTest {

    private companion object {
        const val SAVE = "Zapisz"
        const val CANCEL = "Anuluj"
        const val TEST_RUN = "Uruchomienie testowe"
        const val UNSAVED = "Zapisać zmiany?"
        const val DISCARD = "Nie zapisuj"
        val ONE_COLUMN = listOf(WindowSize.THIRD, WindowSize.HALF)
    }

    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val dispatcher = mockk<ActionDispatcher>(relaxed = true)

    @Before fun polish() = LocalePreferences(app).setLanguage("pl")

    private fun viewModel(rule: RuleEntity): AutomationViewModel {
        val car = mockk<VehicleApi>(relaxed = true)
        coEvery { car.rearSeatHeatSides() } returns emptySet()
        return AutomationViewModel(
            ruleDao = mockk(relaxed = true), ruleLogDao = mockk(relaxed = true), placeRepository = mockk(relaxed = true),
            vehicleApi = car, actionDispatcher = dispatcher, settingsRepository = mockk(relaxed = true), context = app,
        ).apply {
            ioDispatcher = Dispatchers.Main
            openEditRule(rule)
        }
    }

    private fun <T> editor(vm: AutomationViewModel, size: WindowSize, scale: Float = 1f, lang: String = "pl", check: (ShownScreen) -> T): T =
        showScreen(lang, size, { BYDMateTheme(scale) { AutomationScreen(vm) } }, check = check)

    private fun soc(value: String) = TriggerDef("SOC", "电量百分比", "<", value, "SOC")
    private fun outside(value: String) = TriggerDef("ExtTemp", "车外温度", "<", value, "ExtTemp")
    private val close = ActionDef("车窗关闭", "Zamknij okna")

    private fun rule(triggers: List<TriggerDef>, actions: List<ActionDef>) = RuleEntity(
        id = 9, name = "Zima", triggers = TriggerDef.listToJson(triggers), actions = ActionDef.listToJson(actions),
    )

    // --- what is on the screen ---

    private fun SemanticsNode.scrolled(): SemanticsNode? =
        generateSequence(parent) { it.parent }.firstOrNull { SemanticsProperties.VerticalScrollAxisRange in it.config }

    private fun SemanticsNode.place() = Rect(positionInRoot.x, positionInRoot.y, positionInRoot.x + size.width, positionInRoot.y + size.height)

    /** Whole inside the visible part of the column it scrolls in. */
    private fun SemanticsNode.isInSight(): Boolean {
        val window = checkNotNull(scrolled()) { "not in a scrolled column" }.place()
        return place().top >= window.top - 1 && place().bottom <= window.bottom + 1
    }

    /** Scrolls every column to its end. */
    private fun ShownScreen.toTheEnd() {
        nodes().filter { SemanticsProperties.VerticalScrollAxisRange in it.config }.forEach {
            it.config[SemanticsActions.ScrollBy].action?.invoke(0f, 100_000f)
        }
        repeat(3) { settle() }
    }

    private fun ShownScreen.touchCross() {
        val icons = nodes().filter { CANCEL in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        val button = generateSequence(icons.single()) { it.parent }.first { SemanticsActions.OnClick in it.config }
        checkNotNull(button.config[SemanticsActions.OnClick].action).invoke()
        settle()
    }

    private fun ShownScreen.fields(): List<SemanticsNode> = nodes().filter { SemanticsProperties.EditableText in it.config }

    private fun SemanticsNode.typed(): String = config[SemanticsProperties.EditableText].text

    private fun ShownScreen.type(old: String, new: String) {
        checkNotNull(fields().single { it.typed() == old }.config[SemanticsActions.SetText].action).invoke(AnnotatedString(new))
        settle()
    }

    // --- 1. the grey save ---

    @Test fun `the grey save brings a condition without its value into sight`() {
        for ((size, scale) in ONE_COLUMN.map { it to 1f } + (WindowSize.FULL to 1.3f)) {
            val vm = viewModel(rule(listOf(outside("")) + List(4) { soc("${it + 10}") }, List(12) { close }))
            editor(vm, size, scale) { screen ->
                val case = "${size.width} dp"
                fun missing() = screen.fields().single { it.typed().isEmpty() }
                screen.toTheEnd()
                assertFalse("$case: in sight from the start", missing().isInSight())
                screen.tap(SAVE)
                repeat(3) { screen.settle() }
                assertTrue("$case: ${missing().place()} of ${missing().scrolled()?.place()}", missing().isInSight())
                assertTrue("$case: still open", vm.uiState.value.showEditor)
            }
        }
    }

    @Test fun `the grey save brings an action without its app into sight`() {
        for (size in ONE_COLUMN + WindowSize.FULL) {
            val noApp = ActionDef("", "Uruchom", "app_launch", """{"packageName":"","appLabel":""}""")
            val vm = viewModel(rule(listOf(soc("15")), List(11) { close } + noApp))
            editor(vm, size) { screen ->
                val case = "${size.width} dp"
                // Only the actions are that many, so the number says which row it is.
                fun missing() = screen.withText("12")
                assertFalse("$case: in sight from the start", missing().isInSight())
                screen.tap(SAVE)
                repeat(3) { screen.settle() }
                assertTrue("$case: ${missing().place()} of ${missing().scrolled()?.place()}", missing().isInSight())
                assertTrue("$case: still open", vm.uiState.value.showEditor)
            }
        }
    }

    // --- 2. another width while editing ---

    /** The draft on the screen: the name, the values of the conditions, the time between runs and the actions. */
    private fun checkDraft(case: String, vm: AutomationViewModel, draft: EditingRule, screen: ShownScreen) {
        assertEquals(case, draft, vm.uiState.value.editing)
        assertEquals(case, listOf("Mroźny ranek", "-5", "20", "90"), screen.fields().map { it.typed() })
        for (action in draft.actions) assertTrue("$case: ${screen.texts()}", paramSelectedText(action, app) in screen.texts())
    }

    private fun draftOf(vm: AutomationViewModel, screen: ShownScreen): EditingRule {
        screen.type("Zima", "Mroźny ranek")
        screen.type("15", "20")
        screen.type("60", "90")
        return vm.uiState.value.editing
    }

    private val winter = rule(listOf(outside("-5"), soc("15")), listOf(close, ActionDef("后视镜加热", "Ogrzewanie")))

    @Test fun `the draft stays when the window gets narrow and wide again`() {
        val vm = viewModel(winter)
        editor(vm, WindowSize.FULL) { screen ->
            val draft = draftOf(vm, screen)
            for (size in listOf(WindowSize.THIRD, WindowSize.FULL)) {
                screen.resize(size)
                assertEquals("columns in ${size.width} dp", if (size == WindowSize.FULL) 2 else 1, screen.columns())
                checkDraft("${size.width} dp", vm, draft, screen)
            }
        }
    }

    @Test fun `the draft stays when the screen is made anew in another width`() {
        val vm = viewModel(winter)
        val draft = editor(vm, WindowSize.FULL) { draftOf(vm, it) }
        for (size in listOf(WindowSize.THIRD, WindowSize.FULL)) {
            editor(vm, size) { screen -> checkDraft("${size.width} dp", vm, draft, screen) }
        }
    }

    private fun ShownScreen.columns(): Int = nodes().count { SemanticsProperties.VerticalScrollAxisRange in it.config }

    // --- 3. the test run ---

    private fun ShownScreen.testRun(): SemanticsNode =
        generateSequence(withText(TEST_RUN)) { it.parent }.first { SemanticsActions.OnClick in it.config }

    private fun ShownScreen.canTest(): Boolean = SemanticsProperties.Disabled !in testRun().config

    @Test fun `the one test run button ends the single column and stands in the footer of two`() {
        for (size in ONE_COLUMN + WindowSize.FULL) for (scale in listOf(1f, 1.3f)) {
            editor(viewModel(winter), size, scale) { screen ->
                val case = "${size.width} dp $scale"
                assertEquals(case, 1, screen.texts().count { it == TEST_RUN })
                assertEquals("$case: scrolled", size != WindowSize.FULL, screen.testRun().scrolled() != null)
                if (size == WindowSize.FULL) return@editor
                screen.toTheEnd()
                assertTrue("$case: reached by scrolling", screen.testRun().isInSight())
            }
        }
    }

    @Test fun `the test run needs an action and no run under way, nothing else`() {
        for (size in ONE_COLUMN + WindowSize.FULL) {
            val case = "${size.width} dp"
            editor(viewModel(rule(listOf(soc("15")), emptyList())), size) { assertFalse("$case: no action", it.canTest()) }
            val sent = CompletableDeferred<DispatchResult>()
            coEvery { dispatcher.dispatch(any(), any()) } coAnswers { sent.await() }
            // No name and no condition: not to be saved yet, but it can be tried.
            val vm = viewModel(rule(emptyList(), listOf(close)).copy(name = ""))
            editor(vm, size) { screen ->
                assertTrue("$case: unfinished rule", screen.canTest())
                screen.tap(TEST_RUN)
                assertTrue(case, vm.uiState.value.testRunning)
                assertFalse("$case: while running", screen.canTest())
                sent.complete(DispatchResult(true))
                repeat(2) { screen.settle() }
                assertTrue("$case: after the run", screen.canTest())
            }
        }
    }

    // --- 4. an action with a level ---

    @Test fun `the temperature is named in full above a wide slider at the largest text`() {
        for (lang in listOf("ru", "be", "en", "es", "pl", "pt", "zh", "uk")) {
            LocalePreferences(app).setLanguage(lang)
            val action = ActionDef("设置温度22", "22")
            val name = paramSelectedText(action, app.appLocalizedContext())
            editor(viewModel(rule(listOf(soc("15")), listOf(action))), WindowSize.FULL, 1.3f, lang) { screen ->
                assertEquals("$lang: $name", null, textFault(screen.layoutOf(screen.withText(name))))
                val slider = screen.nodes().single { SemanticsActions.SetProgress in it.config }
                val width = slider.size.width / WindowSize.PX_PER_DP
                assertTrue("$lang: the slider is $width dp wide", width > 300)
            }
        }
    }

    // --- 5. leaving after the screen was made anew ---

    @Test fun `a changed draft asks before it is dropped, also once the screen was made anew`() {
        val vm = viewModel(winter)
        editor(vm, WindowSize.FULL) { it.type("Zima", "Mroźny ranek") }
        editor(vm, WindowSize.THIRD) { screen ->
            screen.touchCross()
            assertTrue("the draft was dropped without a question", vm.uiState.value.showEditor)
            assertTrue("${screen.texts()}", UNSAVED in screen.texts())
            screen.tap(CANCEL)
            assertEquals("Mroźny ranek", vm.uiState.value.editing.name)
            screen.touchCross()
            screen.tap(DISCARD)
            assertFalse(vm.uiState.value.showEditor)
        }
    }

    @Test fun `a draft without changes closes at once, also once the screen was made anew`() {
        val vm = viewModel(winter)
        editor(vm, WindowSize.FULL) { screen ->
            screen.type("Zima", "Mroźny ranek")
            screen.type("Mroźny ranek", "Zima")
        }
        editor(vm, WindowSize.THIRD) { screen ->
            screen.touchCross()
            assertFalse(vm.uiState.value.showEditor)
        }
    }
}
