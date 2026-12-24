package com.bydmate.app.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkCheckTest {

    private fun check(wifi: Boolean, unmetered: Boolean, connected: Boolean = true, known: Boolean = true): NetworkCheck {
        val network = mockk<Network>()
        val capabilities = mockk<NetworkCapabilities> {
            every { hasTransport(NetworkCapabilities.TRANSPORT_WIFI) } returns wifi
            every { hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) } returns unmetered
        }
        val manager = mockk<ConnectivityManager> {
            every { activeNetwork } returns network.takeIf { connected }
            every { getNetworkCapabilities(network) } returns capabilities.takeIf { known }
        }
        return NetworkCheck(mockk<Context> { every { getSystemService(ConnectivityManager::class.java) } returns manager })
    }

    private fun assertNetwork(check: NetworkCheck, wifi: Boolean, unmetered: Boolean) {
        assertEquals("onWifi", wifi, check.onWifi())
        assertEquals("unmetered", unmetered, check.unmetered())
    }

    @Test fun `home wifi has no limit, a phone hotspot is wifi with one`() {
        assertNetwork(check(wifi = true, unmetered = true), wifi = true, unmetered = true)
        assertNetwork(check(wifi = true, unmetered = false), wifi = true, unmetered = false)
    }

    @Test fun `mobile data is neither, unless it has no limit`() {
        assertNetwork(check(wifi = false, unmetered = false), wifi = false, unmetered = false)
        assertNetwork(check(wifi = false, unmetered = true), wifi = false, unmetered = true)
    }

    @Test fun `no network, or one that just went away, is neither`() {
        assertNetwork(check(wifi = true, unmetered = true, connected = false), wifi = false, unmetered = false)
        assertNetwork(check(wifi = true, unmetered = true, known = false), wifi = false, unmetered = false)
        val noService = mockk<Context> { every { getSystemService(ConnectivityManager::class.java) } returns null }
        assertNetwork(NetworkCheck(noService), wifi = false, unmetered = false)
    }
}
