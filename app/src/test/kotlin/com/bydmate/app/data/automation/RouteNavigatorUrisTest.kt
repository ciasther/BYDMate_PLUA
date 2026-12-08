package com.bydmate.app.data.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #190: the Yandex links must stay byte-for-byte what every released build sent, and the 2GIS
 * ones must carry the longitude first — the mistake this object exists to make impossible.
 * Robolectric because the query encoder is android.net.Uri.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RouteNavigatorUrisTest {

    @Test fun `unknown and missing values resolve to yandex`() {
        assertEquals(RouteNavigatorUris.YANDEX, RouteNavigatorUris.normalize(null))
        assertEquals(RouteNavigatorUris.YANDEX, RouteNavigatorUris.normalize(""))
        assertEquals(RouteNavigatorUris.YANDEX, RouteNavigatorUris.normalize("2gis"))
        assertEquals(RouteNavigatorUris.DGIS, RouteNavigatorUris.normalize("dgis"))
    }

    @Test fun `packages follow the selection`() {
        assertEquals("ru.yandex.yandexnavi", RouteNavigatorUris.packageOf(RouteNavigatorUris.YANDEX))
        assertEquals("ru.dublgis.dgismobile", RouteNavigatorUris.packageOf(RouteNavigatorUris.DGIS))
    }

    @Test fun `yandex links are unchanged`() {
        assertEquals(
            "yandexnavi://map_search?text=%D0%BA%D0%B0%D1%84%D0%B5",
            RouteNavigatorUris.search(RouteNavigatorUris.YANDEX, "кафе"),
        )
        assertEquals(
            "yandexnavi://show_point_on_map?lat=55.75&lon=37.62&zoom=14",
            RouteNavigatorUris.showPoint(RouteNavigatorUris.YANDEX, 55.75, 37.62, null),
        )
        assertEquals(
            "yandexnavi://show_point_on_map?lat=55.75&lon=37.62&zoom=14&desc=%D0%9A%D0%B0%D1%84%D0%B5",
            RouteNavigatorUris.showPoint(RouteNavigatorUris.YANDEX, 55.75, 37.62, "Кафе"),
        )
        assertEquals(
            "yandexnavi://build_route_on_map?lat_to=57.0&lon_to=36.0",
            RouteNavigatorUris.route(RouteNavigatorUris.YANDEX, 57.0, 36.0),
        )
    }

    @Test fun `2gis links take the longitude first`() {
        assertEquals(
            "dgis://2gis.ru/geo/37.62,55.75",
            RouteNavigatorUris.showPoint(RouteNavigatorUris.DGIS, 55.75, 37.62, "Кафе"),
        )
        assertEquals(
            "dgis://2gis.ru/routeSearch/rsType/car/to/36.0,57.0",
            RouteNavigatorUris.route(RouteNavigatorUris.DGIS, 57.0, 36.0),
        )
    }

    @Test fun `2gis search encodes spaces and cyrillic`() {
        assertEquals(
            "dgis://2gis.ru/search/%D0%BA%D0%B0%D1%84%D0%B5%20%D1%83%20%D0%B4%D0%BE%D0%BC%D0%B0",
            RouteNavigatorUris.search(RouteNavigatorUris.DGIS, "кафе у дома"),
        )
    }

    /** The pin caption is a Yandex-only parameter; the 2GIS geo link must not grow one. */
    @Test fun `2gis show point ignores the label`() {
        assertEquals(
            RouteNavigatorUris.showPoint(RouteNavigatorUris.DGIS, 55.75, 37.62, null),
            RouteNavigatorUris.showPoint(RouteNavigatorUris.DGIS, 55.75, 37.62, "Кафе"),
        )
    }

    /** #200: the Maps dialect is per-command and never reachable from the settings value. */
    @Test fun `maps links use the yandexmaps scheme`() {
        assertEquals("yandexmaps://maps.yandex.ru/?rtext=~55.75,37.62&rtt=auto",
            RouteNavigatorUris.mapsRoute(55.75, 37.62))
        assertEquals("yandexmaps://maps.yandex.ru/?pt=55.75,37.62&z=14",
            RouteNavigatorUris.mapsShowPoint(55.75, 37.62))
        assertEquals("yandexmaps://maps.yandex.ru/?text=%D0%BA%D0%B0%D1%84%D0%B5",
            RouteNavigatorUris.mapsSearch("кафе"))
    }

    /** #200: Maps grew into the third settings value, alongside its per-command app="maps" use. */
    @Test fun `maps is a valid settings selection`() {
        assertEquals(RouteNavigatorUris.MAPS, RouteNavigatorUris.normalize(RouteNavigatorUris.MAPS))
    }

    /** #305: Waze is the fourth settings value; its links put the latitude first. */
    @Test fun `waze is a valid settings selection with its own package`() {
        assertEquals("waze", RouteNavigatorUris.normalize("waze"))
        assertEquals("com.waze", RouteNavigatorUris.packageOf("waze"))
    }

    @Test fun `waze links take the latitude first`() {
        assertEquals("waze://?ll=57.0,36.0&navigate=yes", RouteNavigatorUris.route("waze", 57.0, 36.0))
        assertEquals("waze://?ll=55.75,37.62", RouteNavigatorUris.showPoint("waze", 55.75, 37.62, "Кафе"))
    }

    @Test fun `waze search encodes spaces and cyrillic`() {
        assertEquals(
            "waze://?q=%D0%BA%D0%B0%D1%84%D0%B5%20%D1%83%20%D0%B4%D0%BE%D0%BC%D0%B0",
            RouteNavigatorUris.search("waze", "кафе у дома"),
        )
    }

    @Test fun `waze search with go starts the route, without it only lists results`() {
        val q = "%D0%BA%D0%B0%D1%84%D0%B5"
        assertEquals("waze://?q=$q&navigate=yes", RouteNavigatorUris.search("waze", "кафе", go = true))
        assertEquals("waze://?q=$q", RouteNavigatorUris.search("waze", "кафе", go = false))
        assertEquals("waze://?q=$q", RouteNavigatorUris.search("waze", "кафе"))
    }

    @Test fun `go changes no other navigator link`() {
        for (nav in listOf(RouteNavigatorUris.YANDEX, RouteNavigatorUris.DGIS, "gmaps")) {
            assertEquals(nav, RouteNavigatorUris.search(nav, "кафе"), RouteNavigatorUris.search(nav, "кафе", go = true))
        }
    }

    private val gmapsPackage ="com.google.android.apps.maps"

    @Test fun `gmaps is a valid selection with its own package and stays pinned`() {
        assertEquals("gmaps", RouteNavigatorUris.normalize("gmaps"))
        assertEquals("gmaps", RouteNavigatorChoice.chosen("gmaps"))
        assertEquals(gmapsPackage, RouteNavigatorUris.packageOf("gmaps"))
        assertTrue(RouteNavigatorChoice.isPinned("gmaps"))
        assertEquals(listOf(gmapsPackage, "ru.yandex.yandexnavi"), RouteNavigatorUris.launchPackages("gmaps"))
    }

    @Test fun `near-miss values are not gmaps`() {
        for (bad in listOf("GMAPS", "Gmaps", "google", "gmaps ", " gmaps", "google_maps", "")) {
            assertEquals(bad, RouteNavigatorUris.YANDEX, RouteNavigatorUris.normalize(bad))
            assertNull(bad, RouteNavigatorChoice.chosen(bad))
            assertFalse(bad, RouteNavigatorChoice.isPinned(bad))
        }
        assertNull(RouteNavigatorChoice.chosen(null))
    }

    @Test fun `gmaps route and point links carry the coordinates as they are`() {
        assertEquals("google.navigation:q=57.0,36.0", RouteNavigatorUris.route("gmaps", 57.0, 36.0))
        assertEquals("google.navigation:q=-33.5,-70.6", RouteNavigatorUris.route("gmaps", -33.5, -70.6))
        assertEquals("geo:55.75,37.62?q=55.75,37.62", RouteNavigatorUris.showPoint("gmaps", 55.75, 37.62, "Кафе"))
        assertEquals(
            RouteNavigatorUris.showPoint("gmaps", 55.75, 37.62, null),
            RouteNavigatorUris.showPoint("gmaps", 55.75, 37.62, "Кафе & Co"),
        )
    }

    @Test fun `gmaps search encodes spaces, separators, polish letters and cyrillic`() {
        assertEquals("google.navigation:q=a%20b%26c%23d", RouteNavigatorUris.search("gmaps", "a b&c#d"))
        assertEquals(
            "google.navigation:q=%C5%BC%C3%B3%C5%82%C4%87",
            RouteNavigatorUris.search("gmaps", "żółć"),
        )
        assertEquals(
            "google.navigation:q=%D0%BA%D0%B0%D1%84%D0%B5",
            RouteNavigatorUris.search("gmaps", "кафе"),
        )
        val nasty = "ul. Długa 5/7 & \"x\" #1 ?a=b 100%"
        val encoded = RouteNavigatorUris.search("gmaps", nasty).removePrefix("google.navigation:q=")
        assertFalse(encoded, encoded.any { it in " &#?=\"" })
        assertEquals(nasty, android.net.Uri.decode(encoded))
    }

    @Test fun `local default is Waze, then Google Maps, then Yandex`() {
        val waze = "com.waze"
        assertEquals("waze", RouteNavigatorChoice.localDefault { true })
        assertEquals("waze", RouteNavigatorChoice.localDefault { it == waze })
        assertEquals("gmaps", RouteNavigatorChoice.localDefault { it == gmapsPackage })
        assertEquals("yandex", RouteNavigatorChoice.localDefault { false })
        assertEquals("yandex", RouteNavigatorChoice.localDefault { it == "ru.yandex.yandexnavi" || it == "ru.dublgis.dgismobile" })
    }

    @Test fun `a stored choice wins whatever the language and the installed apps`() {
        for (localOnly in listOf(true, false)) {
            for (stored in listOf(
                RouteNavigatorUris.YANDEX, RouteNavigatorUris.DGIS, RouteNavigatorUris.MAPS,
                RouteNavigatorUris.WAZE, RouteNavigatorUris.GMAPS,
            )) {
                assertEquals("$stored/$localOnly", stored, RouteNavigatorChoice.effective(stored, localOnly) { false })
                assertEquals("$stored/$localOnly installed", stored, RouteNavigatorChoice.effective(stored, localOnly) { true })
            }
        }
    }

    @Test fun `no choice with a local-only language follows the installed apps`() {
        assertEquals("waze", RouteNavigatorChoice.effective(null, true) { true })
        assertEquals("waze", RouteNavigatorChoice.effective(null, true) { it == "com.waze" })
        assertEquals("gmaps", RouteNavigatorChoice.effective(null, true) { it == gmapsPackage })
        assertEquals("yandex", RouteNavigatorChoice.effective(null, true) { false })
    }

    @Test fun `no choice without a local-only language is Yandex even with Waze and Google Maps installed`() {
        assertEquals("yandex", RouteNavigatorChoice.effective(null, false) { true })
        assertEquals("yandex", RouteNavigatorChoice.effective(null, false) { it == "com.waze" })
        assertEquals("yandex", RouteNavigatorChoice.effective("", false) { it == gmapsPackage })
    }

    @Test fun `an unknown stored value is no choice`() {
        for (junk in listOf("", " ", "Waze", "WAZE", "google", "navitel", "gmaps ")) {
            assertEquals("[$junk] local", "waze", RouteNavigatorChoice.effective(junk, true) { true })
            assertEquals("[$junk] ru", "yandex", RouteNavigatorChoice.effective(junk, false) { true })
        }
    }

    @Test fun `installed check asks for the package of the navigator`() {
        assertTrue(RouteNavigatorChoice.isInstalled("gmaps") { it == gmapsPackage })
        assertFalse(RouteNavigatorChoice.isInstalled("gmaps") { it == "com.waze" })
        assertTrue(RouteNavigatorChoice.isInstalled("waze") { it == "com.waze" })
        assertTrue(RouteNavigatorChoice.isInstalled("maps") { it == "ru.yandex.yandexmaps" })
        assertFalse(RouteNavigatorChoice.isInstalled("maps") { it == "ru.yandex.yandexnavi" })
    }
}
