package com.bydmate.app.ui.settings

import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.data.vehicle.HelperClient
import com.bydmate.app.helper.offreport.OffWifiKeepAlive
import com.bydmate.app.helper.offreport.OffWifiStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OffWifiKeepAliveViewModelTest {

    private val settings = mockk<SettingsRepository>(relaxed = true)
    private val helper = mockk<HelperClient>(relaxed = true)
    private val enabled = MutableStateFlow<String?>(null)
    private val limit = MutableStateFlow<String?>(null)
    private val usb = MutableStateFlow<String?>(null)

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { settings.observeString(SettingsRepository.KEY_OFF_WIFI_ENABLED) } returns enabled
        every { settings.observeString(SettingsRepository.KEY_OFF_WIFI_LIMIT_MIN) } returns limit
        every { settings.observeString(SettingsRepository.KEY_OFF_USB_ENABLED) } returns usb
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun vm() = OffWifiKeepAliveViewModel(settings, helper)

    @Test fun `setters store the switch and the minutes as strings`() = runTest {
        val vm = vm()
        vm.setEnabled(true)
        vm.setLimit(480)
        coVerify { settings.setString(SettingsRepository.KEY_OFF_WIFI_ENABLED, "true") }
        coVerify { settings.setString(SettingsRepository.KEY_OFF_WIFI_LIMIT_MIN, "480") }
    }

    @Test fun `the usb switch is stored under its own key and leaves the wifi key alone`() = runTest {
        val vm = vm()
        vm.setUsbEnabled(true)
        vm.setUsbEnabled(false)
        coVerify(exactly = 1) { settings.setString(SettingsRepository.KEY_OFF_USB_ENABLED, "true") }
        coVerify(exactly = 1) { settings.setString(SettingsRepository.KEY_OFF_USB_ENABLED, "false") }
        coVerify(exactly = 0) { settings.setString(SettingsRepository.KEY_OFF_WIFI_ENABLED, any()) }
    }

    @Test fun `the usb switch reads missing or garbled as off and true as on`() = runTest {
        val vm = vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.usbEnabled.collect { } }
        assertEquals(false, vm.usbEnabled.value)
        usb.value = "yes"
        assertEquals(false, vm.usbEnabled.value)
        usb.value = "true"
        assertEquals(true, vm.usbEnabled.value)
        usb.value = null
        assertEquals(false, vm.usbEnabled.value)
    }

    @Test fun `a missing or garbled setting reads as off and no limit`() = runTest {
        val vm = vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.enabled.collect { } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.limitMin.collect { } }
        assertEquals(false, vm.enabled.value)
        assertEquals(0, vm.limitMin.value)
        enabled.value = "yes"
        limit.value = "abc"
        assertEquals(false, vm.enabled.value)
        assertEquals(0, vm.limitMin.value)
        enabled.value = "true"
        limit.value = "480"
        assertEquals(true, vm.enabled.value)
        assertEquals(480, vm.limitMin.value)
    }

    @Test fun `status follows the helper, and a helper without an answer clears it`() = runTest {
        val vm = vm()
        val s = OffWifiStatus(true, 12, 12_000, "")
        coEvery { helper.offWifiStatus() } returns s
        vm.refreshStatus()
        assertEquals(s, vm.status.value)
        coEvery { helper.offWifiStatus() } returns null
        vm.refreshStatus()
        assertNull(vm.status.value)
    }

    @Test fun `the limits the card offers are exactly the ones the daemon accepts`() {
        val f = Class.forName("com.bydmate.app.ui.settings.OffWifiKeepAliveCardKt")
            .getDeclaredField("OFF_WIFI_LIMITS").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val offered = f.get(null) as List<Int>
        assertEquals(OffWifiKeepAlive.LIMITS_MIN, offered.toSet())
        assertEquals(offered.size, offered.toSet().size)
    }
}
