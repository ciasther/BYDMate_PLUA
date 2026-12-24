package com.bydmate.app.data.automation

import com.bydmate.app.data.automation.RouteNavigatorUris.DGIS
import com.bydmate.app.data.automation.RouteNavigatorUris.GMAPS
import com.bydmate.app.data.automation.RouteNavigatorUris.GMAPS_PACKAGE
import com.bydmate.app.data.automation.RouteNavigatorUris.MAPS
import com.bydmate.app.data.automation.RouteNavigatorUris.WAZE
import com.bydmate.app.data.automation.RouteNavigatorUris.WAZE_PACKAGE
import com.bydmate.app.data.automation.RouteNavigatorUris.YANDEX
import com.bydmate.app.navdata.NavPackages

/** Which map app the `navigate` action uses: the stored choice, the PL/UK default and installed-app checks. */
object RouteNavigatorChoice {

    /** The stored value, or null when unset or unknown (normalize would say Yandex). */
    fun chosen(value: String?): String? = value?.takeIf { it in setOf(YANDEX, DGIS, MAPS, WAZE, GMAPS) }

    /** PL/UK default when nothing is chosen: Waze, else Google Maps, else Yandex. */
    fun localDefault(installed: (String) -> Boolean): String = when {
        installed(WAZE_PACKAGE) -> WAZE
        installed(GMAPS_PACKAGE) -> GMAPS
        else -> YANDEX
    }

    /** The navigator in use: the stored choice, else Waze/Google Maps/Yandex for PL/UK voice, else Yandex. */
    fun effective(stored: String?, localOnly: Boolean, installed: (String) -> Boolean): String =
        chosen(stored) ?: if (localOnly) localDefault(installed) else YANDEX

    /** Whether the app [navigator] needs is installed; [installed] answers per package. */
    fun isInstalled(navigator: String, installed: (String) -> Boolean): Boolean =
        if (navigator == MAPS) NavPackages.YANDEX_MAPS.any(installed) else installed(RouteNavigatorUris.packageOf(navigator))

    /** Every map app known here; the first is the one the PL/UK default prefers. */
    val KNOWN_PACKAGES: List<String> =
        listOf(WAZE_PACKAGE, GMAPS_PACKAGE) + NavPackages.YANDEX_NAVI + NavPackages.YANDEX_MAPS + RouteNavigatorUris.DGIS_PACKAGE

    /** Apps whose intents are pinned to their package. */
    fun isPinned(navigator: String): Boolean = navigator == DGIS || navigator == WAZE || navigator == GMAPS
}
