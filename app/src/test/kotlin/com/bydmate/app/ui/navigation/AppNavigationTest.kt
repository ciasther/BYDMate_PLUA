package com.bydmate.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.lifecycle.ViewModel
import com.bydmate.app.cluster.ClusterEntryPoint
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.service.UpdateChecker
import com.bydmate.app.ui.EntryPointApp
import com.bydmate.app.ui.HiltHost
import com.bydmate.app.ui.ShownScreen
import com.bydmate.app.ui.WindowSize
import com.bydmate.app.ui.assist.AssistEntryPoint
import com.bydmate.app.ui.assist.TalkStatus
import com.bydmate.app.ui.charges.ChargesUiState
import com.bydmate.app.ui.charges.ChargesViewModel
import com.bydmate.app.ui.dashboard.DashboardUiState
import com.bydmate.app.ui.dashboard.DashboardViewModel
import com.bydmate.app.ui.dashboard.TalkCardState
import com.bydmate.app.ui.dashboard.TalkCardViewModel
import com.bydmate.app.ui.settings.DonationReminder
import com.bydmate.app.ui.settings.SettingsUiState
import com.bydmate.app.ui.settings.SettingsViewModel
import com.bydmate.app.ui.setup.AssistantSetupViewModel
import com.bydmate.app.ui.setup.KeyEntryViewModel
import com.bydmate.app.ui.setup.LocalSetupDownload
import com.bydmate.app.ui.setup.SetupMode
import com.bydmate.app.ui.setup.SetupStep
import com.bydmate.app.ui.setup.SetupUiState
import com.bydmate.app.ui.setup.stepsFor
import com.bydmate.app.ui.showScreen
import com.bydmate.app.ui.theme.BYDMateTheme
import com.bydmate.app.ui.voicehelp.VoiceHelpViewModel
import com.bydmate.app.ui.welcome.WelcomeUiState
import com.bydmate.app.ui.welcome.WelcomeViewModel
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceModelDownloads
import dagger.hilt.internal.GeneratedComponent
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.net.UnknownHostException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real navigation of the app with stand-in view models: what is on the screen after each step. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], application = EntryPointApp::class)
class AppNavigationTest {

    /** A screen by a text only it has. */
    private enum class Place(val mark: String) {
        WELCOME("Witamy w BYDMate"), DASHBOARD("Ostatnie przejazdy"), SETUP("Konfiguracja asystenta"),
        HELP("Mów po swojemu – to tylko przykłady. Dotknij zdania ze strzałką, żeby je wykonać."),
    }

    private companion object {
        const val HOME_TAB = "Główna"
        const val CHARGES_TAB = "Ładowania"
        const val UNDERSTOOD = "Rozumiem"
        const val HELP_BUTTON = "Co mogę powiedzieć"
    }

    private val welcome = MutableStateFlow(WelcomeUiState(step = 4, language = "pl"))
    private var route by mutableStateOf<String?>(null)
    private var handled = 0

    @Before fun standIns() {
        val app = RuntimeEnvironment.getApplication() as EntryPointApp
        app.entry = mockk<AssistEntryPoint>(
            relaxed = true, moreInterfaces = arrayOf(ClusterEntryPoint::class, GeneratedComponent::class),
        )
        // This version has been seen: no reminder after an installation, no request for support.
        val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
        UpdateChecker.setLastSeenVersion(app, version)
        DonationReminder.setOptedOut(app)
        HiltHost.models = mapOf<Class<out ViewModel>, ViewModel>(
            WelcomeViewModel::class.java to mockk<WelcomeViewModel>(relaxed = true) { every { uiState } returns welcome },
            DashboardViewModel::class.java to mockk<DashboardViewModel>(relaxed = true) {
                every { uiState } returns MutableStateFlow(DashboardUiState())
            },
            TalkCardViewModel::class.java to mockk<TalkCardViewModel>(relaxed = true) {
                every { state } returns MutableStateFlow(TalkCardState(ready = true))
                every { status } returns MutableStateFlow(TalkStatus.IDLE)
            },
            ChargesViewModel::class.java to mockk<ChargesViewModel>(relaxed = true) {
                every { uiState } returns MutableStateFlow(ChargesUiState())
            },
            VoiceHelpViewModel::class.java to mockk<VoiceHelpViewModel>(relaxed = true) {
                every { state } returns MutableStateFlow(VoiceHelpViewModel.UiState(VoiceLanguage.PL))
            },
        ) + setupModels()
    }

    private fun setupModels() = mapOf<Class<out ViewModel>, ViewModel>(
        SettingsViewModel::class.java to mockk<SettingsViewModel>(relaxed = true) {
            every { uiState } returns MutableStateFlow(SettingsUiState(voiceLanguage = "pl", loaded = true))
        },
        AssistantSetupViewModel::class.java to mockk<AssistantSetupViewModel>(relaxed = true) {
            val steps = stepsFor(SetupMode.OFFLINE, localOnly = true)
            val downloads = mockk<VoiceModelDownloads>(relaxed = true)
            every { downloads.state } returns MutableStateFlow(VoiceModelDownloads.State())
            every { state } returns MutableStateFlow(
                SetupUiState(language = "pl", mode = SetupMode.OFFLINE, steps = steps, step = SetupStep.LANGUAGE),
            )
            every { localDownload } returns LocalSetupDownload(downloads) { true }
        },
        KeyEntryViewModel::class.java to mockk<KeyEntryViewModel>(relaxed = true),
    )

    @After fun forgetModels() {
        HiltHost.models = emptyMap()
    }

    private fun app(
        setupCompleted: Boolean,
        size: WindowSize = WindowSize.FULL,
        textScale: Float = 1f,
        updates: UpdateChecker = mockk(relaxed = true),
        check: (ShownScreen) -> Unit,
    ) {
        val settings = mockk<SettingsRepository>(relaxed = true)
        coEvery { settings.isSetupCompleted() } returns setupCompleted
        showScreen("pl", size, {
            BYDMateTheme(textScale) {
                AppNavigation(settings, updates, route) { route = null; handled++ }
            }
        }, HiltHost::class.java, check)
    }

    /** The one screen on display once the change of screens has faded out. */
    private fun ShownScreen.place(): Place {
        repeat(3) { settle() }
        val texts = texts()
        return checkNotNull(Place.entries.singleOrNull { it.mark in texts }) { "$texts" }
    }

    private fun ShownScreen.touch(text: String) {
        repeat(3) { settle() }
        tap(text)
    }

    private fun ShownScreen.ask(wanted: String): Place {
        route = wanted
        return place()
    }

    @Test fun `a route asked for after the welcome opens in the same activity`() {
        for ((wanted, place) in mapOf(ExternalRoute.ASSISTANT_SETUP to Place.SETUP, ExternalRoute.VOICE_HELP to Place.HELP)) {
            handled = 0
            welcome.value = WelcomeUiState(step = 4, language = "pl")
            app(setupCompleted = false) { screen ->
                assertEquals(Place.WELCOME, screen.place())
                welcome.value = welcome.value.copy(isComplete = true)
                assertEquals(Place.DASHBOARD, screen.place())
                assertEquals(wanted, place, screen.ask(wanted))
                assertEquals(1, handled)
            }
        }
    }

    @Test fun `a route asked for during the welcome is dropped, also once the welcome is over`() {
        for (wanted in listOf(ExternalRoute.ASSISTANT_SETUP, ExternalRoute.VOICE_HELP)) {
            handled = 0
            welcome.value = WelcomeUiState(step = 4, language = "pl")
            app(setupCompleted = false) { screen ->
                assertEquals(Place.WELCOME, screen.ask(wanted))
                assertEquals(1, handled)
                welcome.value = welcome.value.copy(isComplete = true)
                assertEquals(Place.DASHBOARD, screen.place())
            }
        }
    }

    @Test fun `a route asked for at the start of a set up app opens`() {
        route = ExternalRoute.VOICE_HELP
        app(setupCompleted = true) { screen -> assertEquals(Place.HELP, screen.place()) }
    }

    @Test fun `the home tab leaves the help opened from the talk card`() {
        app(setupCompleted = true) { screen ->
            screen.touch(HELP_BUTTON)
            assertEquals(Place.HELP, screen.place())
            screen.touch(HOME_TAB)
            assertEquals(Place.DASHBOARD, screen.place())
        }
    }

    @Test fun `the help does not come back with the home tab after a visit to another one`() {
        app(setupCompleted = true) { screen ->
            screen.touch(HELP_BUTTON)
            assertEquals(Place.HELP, screen.place())
            screen.touch(CHARGES_TAB)
            repeat(3) { screen.settle() }
            assertEquals("on the charges", emptyList<Place>(), Place.entries.filter { it.mark in screen.texts() })
            screen.touch(HOME_TAB)
            assertEquals(Place.DASHBOARD, screen.place())
        }
    }

    @Test fun `another tab still comes back as it was left`() {
        app(setupCompleted = true) { screen ->
            screen.touch(CHARGES_TAB)
            assertEquals("the help is open over the charges", Place.HELP, screen.ask(ExternalRoute.VOICE_HELP))
            screen.touch(HOME_TAB)
            assertEquals(Place.DASHBOARD, screen.place())
            screen.touch(CHARGES_TAB)
            assertEquals(Place.HELP, screen.place())
        }
    }

    // --- the dialogs at the start ---

    @Test fun `a failed download after the start shows a plain text and can be tried again`() {
        val app = RuntimeEnvironment.getApplication()
        UpdateChecker.setAutoCheckEnabled(app, true)
        val errors = mapOf(
            IOException("RAW outer", UnknownHostException("RAW api.github.com")) to "Błąd: Brak internetu. Sprawdź połączenie i spróbuj ponownie.",
            IllegalStateException("RAW HTTP 500") to "Błąd: Nie udało się pobrać aktualizacji",
        )
        for ((error, shown) in errors) {
            val updates = mockk<UpdateChecker>(relaxed = true)
            coEvery { updates.checkForUpdate(any(), any()) } returns UpdateChecker.UpdateInfo("9.9.9", "https://example.invalid/a.apk", "")
            coEvery { updates.downloadAndInstall(any(), any(), any()) } throws error
            app(setupCompleted = true, updates = updates) { screen ->
                screen.touch("Pobierz i zainstaluj")
                assertTrue("${screen.texts()}", shown in screen.texts())
                assertEquals(emptyList<String>(), screen.texts().filter { "RAW" in it || "Exception" in it })
                screen.touch("Spróbuj ponownie")
                assertTrue("${screen.texts()}", shown in screen.texts())
                coVerify(exactly = 2) { updates.downloadAndInstall(any(), any(), any()) }
            }
        }
    }

    @Test fun `the button of the reminder after an update is on the screen, large enough and closes it for good`() {
        val app = RuntimeEnvironment.getApplication()
        UpdateChecker.setAutoCheckEnabled(app, false)
        val version = checkNotNull(UpdateChecker.getLastSeenVersion(app))
        for (size in listOf(WindowSize.THIRD, WindowSize.HALF, WindowSize.FULL)) for (scale in listOf(1f, 1.3f)) {
            UpdateChecker.setLastSeenVersion(app, "0.0.0")
            app(setupCompleted = true, size = size, textScale = scale) { screen ->
                val button = generateSequence(screen.withText(UNDERSTOOD)) { it.parent }.first { SemanticsActions.OnClick in it.config }
                val top = button.positionInRoot.y / WindowSize.PX_PER_DP
                val height = button.size.height / WindowSize.PX_PER_DP
                assertTrue("${size.width} dp $scale: $height dp high", height >= 56f)
                assertTrue("${size.width} dp $scale: from $top dp", top >= 0 && top + height <= size.height)
                screen.touch(UNDERSTOOD)
                assertEquals(version, UpdateChecker.getLastSeenVersion(app))
                assertTrue(UNDERSTOOD !in screen.texts())
            }
        }
    }
}
