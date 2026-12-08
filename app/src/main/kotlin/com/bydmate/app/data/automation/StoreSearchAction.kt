package com.bydmate.app.data.automation

import android.content.Intent
import android.net.Uri

/** Opens an app store's search for a query; the store installs nothing until the driver does. */
internal object StoreSearchAction {
    const val KIND = "store_search"
    const val AURORA_PACKAGE = "com.aurora.store"

    fun uri(query: String): String = "market://search?q=${Uri.encode(query)}&c=apps"

    /** Aurora Store when it is installed ([installed]), else any handler of `market://`. */
    fun intent(query: String, installed: (String) -> Boolean): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(uri(query)))
            .apply { if (installed(AURORA_PACKAGE)) setPackage(AURORA_PACKAGE) }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
