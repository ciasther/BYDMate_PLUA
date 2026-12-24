package com.bydmate.app.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** What network the car is on now: the big local models are not fetched over mobile data without asking. */
class NetworkCheck @Inject constructor(@ApplicationContext private val context: Context) {
    fun onWifi(): Boolean = capabilities()?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

    /** No data limit to use up; a phone's hotspot usually has one although it is Wi-Fi. */
    fun unmetered(): Boolean = capabilities()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true

    private fun capabilities(): NetworkCapabilities? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        return cm.activeNetwork?.let(cm::getNetworkCapabilities)
    }
}
