package com.bydmate.app.ui.welcome

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.data.autoservice.AdbConnectFailure
import com.bydmate.app.data.autoservice.AdbOnDeviceClient
import com.bydmate.app.data.local.HistoryImporter
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.local.dao.FakeSettingsDao
import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.ui.widget.WidgetController
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class WelcomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val settingsRepository: SettingsRepository = mockk(relaxed = true)
    private val historyImporter: HistoryImporter = mockk(relaxed = true)
    private val adbClient: AdbOnDeviceClient = mockk(relaxed = true)
    private val productionRelocale = WidgetController.splitOverlayRelocaleAction
    private lateinit var ctx: Context
    private lateinit var localePreferences: LocalePreferences

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        // Keep the split overlay out of unit tests.
        WidgetController.splitOverlayRelocaleAction = {}
        ctx = ApplicationProvider.getApplicationContext()
        localePreferences = LocalePreferences(ctx)
        localePreferences.setLanguage("en")
        coEvery { historyImporter.hasTrips() } returns false
    }

    @After
    fun tearDown() {
        WidgetController.splitOverlayRelocaleAction = productionRelocale
        Dispatchers.resetMain()
    }

    private fun viewModel(repo: SettingsRepository = settingsRepository) =
        WelcomeViewModel(
            ctx, repo, localePreferences, historyImporter, adbClient, switcher(repo),
        )

    private fun switcher(repo: SettingsRepository): com.bydmate.app.data.settings.VoiceLanguageSwitcher {
        val asr = mockk<com.bydmate.app.voice.ContinuousAsr>(relaxed = true)
        val downloads = com.bydmate.app.voice.VoiceModelDownloads(
            tts = mockk(relaxed = true),
            gigaAm = mockk(relaxed = true),
            ruStressMarker = com.bydmate.app.voice.RuStressMarker { null },
            continuousAsr = asr,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()),
        )
        return com.bydmate.app.data.settings.VoiceLanguageSwitcher(ctx, repo, downloads, mockk(relaxed = true), asr)
    }

    @Test
    fun `steps start at 1, stop at TOTAL_STEPS and never go below 1`() {
        val vm = viewModel()
        assertEquals(1, vm.uiState.value.step)
        vm.moveStep(-1)
        assertEquals(1, vm.uiState.value.step)
        repeat(WelcomeViewModel.TOTAL_STEPS + 2) { vm.moveStep(1) }
        assertEquals(4, vm.uiState.value.step)
        repeat(WelcomeViewModel.TOTAL_STEPS + 2) { vm.moveStep(-1) }
        assertEquals(1, vm.uiState.value.step)
    }

    @Test
    fun `moveStep clamps to the first and last step for any delta`() {
        val vm = viewModel()
        vm.moveStep(0)
        assertEquals(1, vm.uiState.value.step)
        vm.moveStep(-1)
        assertEquals(1, vm.uiState.value.step)
        vm.moveStep(-1_000)
        assertEquals(1, vm.uiState.value.step)
        vm.moveStep(2)
        assertEquals(3, vm.uiState.value.step)
        vm.moveStep(0)
        assertEquals(3, vm.uiState.value.step)
        vm.moveStep(1_000)
        assertEquals(WelcomeViewModel.TOTAL_STEPS, vm.uiState.value.step)
        vm.moveStep(Int.MAX_VALUE)
        assertEquals(WelcomeViewModel.TOTAL_STEPS, vm.uiState.value.step)
        vm.moveStep(Int.MIN_VALUE)
        assertEquals(1, vm.uiState.value.step)
    }

    @Test
    fun `wizard has four steps and the ADB step sits between tariffs and autostart`() {
        assertEquals(4, WelcomeViewModel.TOTAL_STEPS)
        val vm = viewModel()
        repeat(2) { vm.moveStep(1) }
        assertEquals(3, vm.uiState.value.step)
        vm.moveStep(1)
        assertEquals(4, vm.uiState.value.step)
        vm.moveStep(-1)
        assertEquals(3, vm.uiState.value.step)
    }

    @Test
    fun `checkAdb goes Checking then Ok on a successful connect`() = runTest(testDispatcher) {
        coEvery { adbClient.connect() } returns Result.success(Unit)
        val vm = viewModel()
        assertEquals(AdbCheck.NotChecked, vm.uiState.value.adbCheck)

        vm.checkAdb()
        assertEquals(AdbCheck.Checking, vm.uiState.value.adbCheck)
        advanceUntilIdle()
        assertEquals(AdbCheck.Ok, vm.uiState.value.adbCheck)
    }

    @Test
    fun `checkAdb goes Checking then Failed on a refused connect`() = runTest(testDispatcher) {
        coEvery { adbClient.connect() } returns Result.failure(java.io.IOException("ADB connect refused"))
        every { adbClient.lastConnectFailure() } returns AdbConnectFailure.UNREACHABLE
        val vm = viewModel()

        vm.checkAdb()
        assertEquals(AdbCheck.Checking, vm.uiState.value.adbCheck)
        advanceUntilIdle()
        assertEquals(AdbCheck.Failed, vm.uiState.value.adbCheck)
    }

    @Test
    fun `checkAdb is ignored while a check is running`() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Result<Unit>>()
        coEvery { adbClient.connect() } coAnswers { gate.await() }
        val vm = viewModel()

        vm.checkAdb()
        advanceUntilIdle()
        vm.checkAdb()
        advanceUntilIdle()
        gate.complete(Result.success(Unit))
        advanceUntilIdle()

        coVerify(exactly = 1) { adbClient.connect() }
        assertEquals(AdbCheck.Ok, vm.uiState.value.adbCheck)
    }

    @Test
    fun `setLanguage persists app_language and updates state`() {
        val vm = viewModel()
        vm.setLanguage("pl")
        assertEquals("pl", localePreferences.getLanguage())
        assertEquals(
            "pl",
            ctx.getSharedPreferences(LocalePreferences.FILE, Context.MODE_PRIVATE)
                .getString(LocalePreferences.KEY_LANG, null)
        )
        assertEquals("pl", vm.uiState.value.language)
    }

    @Test
    fun `choosing Chinese switches wizard currency to CNY`() {
        val vm = viewModel()
        vm.setLanguage("zh")
        assertEquals("CNY", vm.uiState.value.currency)
    }

    @Test
    fun `switching from Chinese back to English restores the default currency`() {
        val vm = viewModel()
        vm.setLanguage("zh")
        vm.setLanguage("en")
        assertEquals(SettingsRepository.DEFAULT_CURRENCY, vm.uiState.value.currency)
    }

    @Test
    fun `currency picked by the user is not overridden by a language change`() {
        val vm = viewModel()
        vm.setCurrency("USD")
        vm.setLanguage("zh")
        assertEquals("USD", vm.uiState.value.currency)
        assertEquals("$", vm.uiState.value.currencySymbol)
    }

    @Test
    fun `initial currency follows the stored language`() {
        localePreferences.setLanguage("zh")
        val state = viewModel().uiState.value
        assertEquals("zh", state.language)
        assertEquals("CNY", state.currency)
        assertEquals("¥", state.currencySymbol)
    }

    @Test
    fun `startBydMate saves capacity, currency and tariffs but not the trip cost tariff`() = runTest(testDispatcher) {
        val vm = viewModel()
        vm.setBatteryCapacity("31.8")
        vm.setCurrency("RUB")
        vm.setHomeTariff("5.5")
        vm.setDcTariff("20")

        vm.startBydMate()
        advanceUntilIdle()

        coVerify { settingsRepository.setString(SettingsRepository.KEY_BATTERY_CAPACITY, "31.8") }
        coVerify { settingsRepository.setString(SettingsRepository.KEY_CURRENCY, "RUB") }
        coVerify { settingsRepository.setString(SettingsRepository.KEY_HOME_TARIFF, "5.5") }
        coVerify { settingsRepository.setString(SettingsRepository.KEY_DC_TARIFF, "20") }
        coVerify(exactly = 0) { settingsRepository.setString(SettingsRepository.KEY_TRIP_COST_TARIFF, any()) }
        assertTrue(vm.uiState.value.isComplete)
    }

    // --- Step 4c: custom currency ---

    @Test
    fun `setCustomCurrency sets custom code, symbol and currencyTouched, and survives setLanguage`() {
        val vm = viewModel()
        vm.setCustomCurrency("сомони")

        assertEquals(SettingsRepository.CUSTOM_CURRENCY_CODE, vm.uiState.value.currency)
        assertEquals("сомони", vm.uiState.value.currencySymbol)
        assertTrue(vm.uiState.value.currencyTouched)

        vm.setLanguage("zh")

        assertEquals(SettingsRepository.CUSTOM_CURRENCY_CODE, vm.uiState.value.currency)
        assertEquals("сомони", vm.uiState.value.currencySymbol)
        assertTrue(vm.uiState.value.currencyTouched)
    }

    @Test
    fun `startBydMate saves custom currency symbol so repository getCurrency returns it`() = runTest(testDispatcher) {
        val realRepo = SettingsRepository(FakeSettingsDao(), localePreferences)
        val vm = viewModel(realRepo)
        vm.setCustomCurrency("сомони")

        vm.startBydMate()
        advanceUntilIdle()

        assertEquals(
            SettingsRepository.Currency(SettingsRepository.CUSTOM_CURRENCY_CODE, "сомони"),
            realRepo.getCurrency(),
        )
    }

    @Test
    fun `setCustomCurrency ignores blank input and leaves state unchanged`() {
        val vm = viewModel()
        val before = vm.uiState.value

        vm.setCustomCurrency("  ")

        assertEquals(before, vm.uiState.value)
    }

    // --- Regional preset (pl / uk) ---

    private val voicePrefs get() = ctx.getSharedPreferences("voice", Context.MODE_PRIVATE)

    private fun realRepo(dao: FakeSettingsDao = FakeSettingsDao()) = SettingsRepository(dao, localePreferences)

    @Test
    fun `choosing Polish sets PLN, Polish prices, km, bar and the Polish assistant at once`() = runTest(testDispatcher) {
        val dao = FakeSettingsDao(mapOf(
            SettingsRepository.KEY_UNITS to "miles", SettingsRepository.KEY_PRESSURE_UNIT to "psi",
        ))
        val vm = viewModel(realRepo(dao))

        vm.setLanguage("pl")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("PLN", state.currency)
        assertEquals("zł", state.currencySymbol)
        assertEquals("1.00", state.homeTariff)
        assertEquals("2.69", state.dcTariff)
        assertEquals("km", dao.map[SettingsRepository.KEY_UNITS])
        assertEquals("bar", dao.map[SettingsRepository.KEY_PRESSURE_UNIT])
        assertEquals("pl", voicePrefs.getString("voice_language", null))
    }

    @Test
    fun `choosing Ukrainian sets UAH, Ukrainian prices, km, bar and the Ukrainian assistant at once`() = runTest(testDispatcher) {
        val dao = FakeSettingsDao(mapOf(SettingsRepository.KEY_UNITS to "miles"))
        val vm = viewModel(realRepo(dao))

        vm.setLanguage("uk")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("UAH", state.currency)
        assertEquals("₴", state.currencySymbol)
        assertEquals("4.32", state.homeTariff)
        assertEquals("25.00", state.dcTariff)
        assertEquals("km", dao.map[SettingsRepository.KEY_UNITS])
        assertEquals("bar", dao.map[SettingsRepository.KEY_PRESSURE_UNIT])
        assertEquals("uk", voicePrefs.getString("voice_language", null))
    }

    @Test
    fun `choosing Polish switches a previously enabled cloud agent off`() = runTest(testDispatcher) {
        val dao = FakeSettingsDao(mapOf(SettingsRepository.KEY_AGENT_ENABLED to "true"))
        voicePrefs.edit().clear().putString("voice_language", "ru")
            .putBoolean(com.bydmate.app.data.settings.VoiceLanguageSwitcher.PREF_AGENT_ON_FOR_LANGUAGE, true).commit()
        val vm = viewModel(realRepo(dao))

        vm.setLanguage("pl")
        advanceUntilIdle()

        assertEquals("false", dao.map[SettingsRepository.KEY_AGENT_ENABLED])
        assertFalse(voicePrefs.contains(com.bydmate.app.data.settings.VoiceLanguageSwitcher.PREF_AGENT_ON_FOR_LANGUAGE))
        assertEquals("pl", voicePrefs.getString("voice_language", null))
    }

    @Test
    fun `the currency and prices of the region are what the last step stores`() = runTest(testDispatcher) {
        val dao = FakeSettingsDao()
        val vm = viewModel(realRepo(dao))
        vm.setLanguage("uk")

        vm.startBydMate()
        advanceUntilIdle()

        assertEquals("UAH", dao.map[SettingsRepository.KEY_CURRENCY])
        assertEquals("4.32", dao.map[SettingsRepository.KEY_HOME_TARIFF])
        assertEquals("25.00", dao.map[SettingsRepository.KEY_DC_TARIFF])
        assertEquals("uk", voicePrefs.getString("voice_language", null))
    }

    @Test
    fun `any other language has no region and nothing is written`() = runTest(testDispatcher) {
        for (lang in listOf("ru", "en", "zh", "be", "es", "pt", "PL", "pl-PL")) {
            val dao = FakeSettingsDao(mapOf(SettingsRepository.KEY_UNITS to "miles"))
            voicePrefs.edit().clear().commit()
            localePreferences.setLanguage("en")
            val vm = viewModel(realRepo(dao))

            vm.setLanguage(lang)
            advanceUntilIdle()

            assertEquals("[$lang] home price", SettingsRepository.DEFAULT_HOME_TARIFF, vm.uiState.value.homeTariff)
            assertEquals("[$lang] settings", mapOf(SettingsRepository.KEY_UNITS to "miles"), dao.map)
            assertNull("[$lang] voice language", voicePrefs.getString("voice_language", null))
        }
    }

    @Test
    fun `choosing the same language twice changes nothing the second time`() = runTest(testDispatcher) {
        val dao = FakeSettingsDao()
        val vm = viewModel(realRepo(dao))
        vm.setLanguage("pl")
        advanceUntilIdle()
        val stateAfterFirst = vm.uiState.value
        val storedAfterFirst = dao.map.toMap()
        val voiceAfterFirst = voicePrefs.all.toMap()

        vm.setLanguage("pl")
        advanceUntilIdle()

        assertEquals(stateAfterFirst, vm.uiState.value)
        assertEquals(storedAfterFirst, dao.map)
        assertEquals(voiceAfterFirst, voicePrefs.all)
    }

    @Test
    fun `leaving Ukrainian for English brings the default currency, prices and assistant back`() = runTest(testDispatcher) {
        val vm = viewModel(realRepo())
        vm.setLanguage("pl")
        advanceUntilIdle()
        vm.setLanguage("uk")
        advanceUntilIdle()
        assertEquals("uk", voicePrefs.getString("voice_language", null))

        vm.setLanguage("en")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(SettingsRepository.DEFAULT_CURRENCY, state.currency)
        assertEquals(SettingsRepository.DEFAULT_HOME_TARIFF, state.homeTariff)
        assertEquals(SettingsRepository.DEFAULT_DC_TARIFF, state.dcTariff)
        assertEquals("ru", voicePrefs.getString("voice_language", null))
    }

    @Test
    fun `quick taps through the languages end with the last one`() = runTest(testDispatcher) {
        val vm = viewModel(realRepo())
        listOf("pl", "en", "uk", "pl", "uk").forEach(vm::setLanguage)
        advanceUntilIdle()

        assertEquals("UAH", vm.uiState.value.currency)
        assertEquals("uk", voicePrefs.getString("voice_language", null))
    }

    @Test
    fun `a currency and a price the user set stay when the region changes`() = runTest(testDispatcher) {
        val dao = FakeSettingsDao()
        val vm = viewModel(realRepo(dao))
        vm.setCurrency("USD")
        vm.setHomeTariff("0.15")

        vm.setLanguage("pl")
        vm.setLanguage("uk")
        vm.startBydMate()
        advanceUntilIdle()

        assertEquals("USD", dao.map[SettingsRepository.KEY_CURRENCY])
        assertEquals("0.15", dao.map[SettingsRepository.KEY_HOME_TARIFF])
    }

    @Test
    fun `wizard currency follows Polish and Ukrainian until the user picks one`() {
        val vm = viewModel()
        vm.setLanguage("pl")
        assertEquals("PLN", vm.uiState.value.currency)
        vm.setLanguage("uk")
        assertEquals("UAH", vm.uiState.value.currency)
        vm.setLanguage("zh")
        assertEquals("CNY", vm.uiState.value.currency)
        vm.setLanguage("en")
        assertEquals(SettingsRepository.DEFAULT_CURRENCY, vm.uiState.value.currency)
        vm.setLanguage("ru")
        assertEquals(SettingsRepository.DEFAULT_CURRENCY, vm.uiState.value.currency)
    }

    @Test
    fun `initial currency follows a stored Polish or Ukrainian language`() {
        localePreferences.setLanguage("pl")
        assertEquals("PLN", viewModel().uiState.value.currency)
        localePreferences.setLanguage("uk")
        assertEquals("UAH", viewModel().uiState.value.currency)
    }
}
