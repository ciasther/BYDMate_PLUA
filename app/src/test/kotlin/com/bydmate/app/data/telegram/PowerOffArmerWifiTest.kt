package com.bydmate.app.data.telegram

import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.vehicle.HelperClient
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

/** The Wi-Fi keep-alive on the app side: the loop keeps the daemon armed with the settings, and survives a helper that fails. */
@OptIn(ExperimentalCoroutinesApi::class)
class PowerOffArmerWifiTest {

    private val reporter = mockk<TelegramReporter>(relaxed = true)
    private val helper = mockk<HelperClient>(relaxed = true)
    private val settings = mockk<SettingsRepository>(relaxed = true)
    private val enabled = MutableStateFlow<String?>("false")
    private val usb = MutableStateFlow<String?>("false")
    private val limit = MutableStateFlow<String?>("0")
    private lateinit var armer: PowerOffArmer

    @Before fun setUp() {
        armer = PowerOffArmer(reporter, helper, settings, PowerOffArmState(helper))
        every { settings.observeString(any()) } returns MutableStateFlow(null)
        every { settings.observeString(SettingsRepository.KEY_OFF_WIFI_ENABLED) } returns enabled
        every { settings.observeString(SettingsRepository.KEY_OFF_USB_ENABLED) } returns usb
        every { settings.observeString(SettingsRepository.KEY_OFF_WIFI_LIMIT_MIN) } returns limit
        coEvery { settings.getString(SettingsRepository.KEY_OFF_WIFI_ENABLED, any()) } answers { enabled.value ?: "false" }
        coEvery { settings.getString(SettingsRepository.KEY_OFF_USB_ENABLED, any()) } answers { usb.value ?: "false" }
        coEvery { settings.getString(SettingsRepository.KEY_OFF_WIFI_LIMIT_MIN, any()) } answers { limit.value ?: "0" }
        coEvery { reporter.powerOffReport(any()) } returns null
        coEvery { helper.offReportDisarm() } returns true
        coEvery { helper.offWifiArm(any(), any(), any(), any()) } returns true
    }

    private fun TestScope.start(): Job {
        armer.clock = { 1_790_000_000_000L + testScheduler.currentTime }
        armer.bootstrapAttempted()
        val job = launch { armer.run() }
        runCurrent()
        return job
    }

    @Test fun `switched off, the first tick disarms once and it stays quiet`() = runTest {
        val job = start()
        advanceTimeBy(PowerOffArmer.REFRESH_MS * 3)
        coVerify(exactly = 1) { helper.offWifiArm(false, false, any(), any()) }
        coVerify(exactly = 0) { helper.offWifiArm(true, any(), any(), any()) }
        job.cancel()
    }

    @Test fun `switched on with a limit, armed with that limit and the 11800 threshold, again after a minute`() = runTest {
        enabled.value = "true"
        limit.value = "60"
        val job = start()
        coVerify(exactly = 1) { helper.offWifiArm(true, false, 60, 11_800) }
        advanceTimeBy(PowerOffArmer.REFRESH_MS * 2 + 1)
        coVerify(exactly = 1) { helper.offWifiArm(true, false, 60, 11_800) }
        advanceTimeBy(PowerOffArmer.REARM_MS)
        coVerify(exactly = 2) { helper.offWifiArm(true, false, 60, 11_800) }
        job.cancel()
    }

    @Test fun `switching on and changing the limit are sent at once`() = runTest {
        val job = start()
        enabled.value = "true"
        runCurrent()
        coVerify(exactly = 1) { helper.offWifiArm(true, false, 0, 11_800) }
        limit.value = "120"
        runCurrent()
        coVerify(exactly = 1) { helper.offWifiArm(true, false, 120, 11_800) }
        enabled.value = "false"
        runCurrent()
        coVerify(exactly = 2) { helper.offWifiArm(false, false, any(), any()) }
        job.cancel()
    }

    @Test fun `an arm the daemon did not confirm is tried again on the next tick`() = runTest {
        enabled.value = "true"
        coEvery { helper.offWifiArm(true, any(), any(), any()) } returns false
        val job = start()
        advanceTimeBy(PowerOffArmer.REFRESH_MS + 1)
        coVerify(exactly = 2) { helper.offWifiArm(true, false, 0, 11_800) }
        coEvery { helper.offWifiArm(true, any(), any(), any()) } returns true
        advanceTimeBy(PowerOffArmer.REFRESH_MS)
        coVerify(exactly = 3) { helper.offWifiArm(true, false, 0, 11_800) }
        advanceTimeBy(PowerOffArmer.REFRESH_MS)
        coVerify(exactly = 3) { helper.offWifiArm(true, false, 0, 11_800) }
        job.cancel()
    }

    @Test fun `a helper that throws does not stop the loop or the other steps`() = runTest {
        enabled.value = "true"
        coEvery { helper.offWifiArm(any(), any(), any(), any()) } throws IllegalStateException("binder died")
        val job = start()
        advanceTimeBy(PowerOffArmer.REFRESH_MS + 1)
        coVerify(atLeast = 2) { helper.offWifiArm(true, false, 0, 11_800) }
        coVerify(atLeast = 2) { reporter.drainOutbox(any()) }
        job.cancel()
    }

    @Test fun `each wifi and usb combination reaches the daemon as exactly those two flags`() = runTest {
        val cases = listOf("false" to "false", "false" to "true", "true" to "false", "true" to "true")
        cases.forEach { (w, u) ->
            clearMocks(helper, answers = false)
            armer = PowerOffArmer(reporter, helper, settings, PowerOffArmState(helper))
            enabled.value = w
            usb.value = u
            limit.value = "120"
            val job = start()
            coVerify(exactly = 1) { helper.offWifiArm(any(), any(), any(), any()) }
            coVerify(exactly = 1) { helper.offWifiArm(w == "true", u == "true", 120, 11_800) }
            job.cancel()
        }
    }

    @Test fun `a change of the usb switch alone is sent at once and off-off is a disarm`() = runTest {
        enabled.value = "true"
        val job = start()
        coVerify(exactly = 1) { helper.offWifiArm(true, false, 0, 11_800) }
        usb.value = "true"
        runCurrent()
        coVerify(exactly = 1) { helper.offWifiArm(true, true, 0, 11_800) }
        enabled.value = "false"
        runCurrent()
        coVerify(exactly = 1) { helper.offWifiArm(false, true, 0, 11_800) }
        usb.value = "false"
        runCurrent()
        coVerify(exactly = 1) { helper.offWifiArm(false, false, any(), any()) }
        job.cancel()
    }

    @Test fun `usb alone stays armed and is re-sent only after the re-arm interval`() = runTest {
        usb.value = "true"
        val job = start()
        advanceTimeBy(PowerOffArmer.REFRESH_MS * 2 + 1)
        coVerify(exactly = 1) { helper.offWifiArm(false, true, 0, 11_800) }
        advanceTimeBy(PowerOffArmer.REARM_MS)
        coVerify(exactly = 2) { helper.offWifiArm(false, true, 0, 11_800) }
        job.cancel()
    }
}
