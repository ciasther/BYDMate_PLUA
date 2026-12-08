package com.bydmate.app.ui.widget

import com.bydmate.app.data.camera.CameraStateMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetVisibilityLogicTest {

    @Test fun `camera always hides regardless of toggle`() {
        assertTrue(WidgetController.hideReason(
            cameraActive = true, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = null, hideInApps = emptySet()) != null)
    }

    @Test fun `youtube hides only when toggle is on`() {
        assertTrue(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = true, hideOnYoutube = true,
            foregroundPkg = null, hideInApps = emptySet()) != null)
        assertFalse(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = true, hideOnYoutube = false,
            foregroundPkg = null, hideInApps = emptySet()) != null)
    }

    @Test fun `nothing foreground shows widget`() {
        assertFalse(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = true,
            foregroundPkg = null, hideInApps = emptySet()) != null)
    }

    @Test fun `known youtube clients are recognized`() {
        assertTrue(CameraStateMonitor.isYoutubePackage("anddea.youtube"))
        assertTrue(CameraStateMonitor.isYoutubePackage("com.google.android.youtube"))
        assertTrue(CameraStateMonitor.isYoutubePackage("app.revanced.android.youtube"))
        assertFalse(CameraStateMonitor.isYoutubePackage("ru.yandex.yandexnavi"))
        assertFalse(CameraStateMonitor.isYoutubePackage(null))
    }

    @Test fun `foreground app on the hide list hides the widget`() {
        assertTrue(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "com.android.chrome", hideInApps = setOf("com.android.chrome")) != null)
    }

    @Test fun `foreground app outside the hide list keeps the widget`() {
        assertFalse(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "ru.yandex.yandexnavi", hideInApps = setOf("com.android.chrome")) != null)
    }

    @Test fun `empty hide list never hides`() {
        assertFalse(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "com.android.chrome", hideInApps = emptySet()) != null)
    }

    @Test fun `youtube toggle off still wins over an unrelated hide list`() {
        assertFalse(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = true, hideOnYoutube = false,
            foregroundPkg = "anddea.youtube", hideInApps = setOf("com.android.chrome")) != null)
    }

    @Test fun `car settings foreground hides the widget with an empty hide list`() {
        assertTrue(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "com.byd.carsettings", hideInApps = emptySet()) != null)
    }

    @Test fun `a different byd package does not hide the widget`() {
        assertFalse(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "com.byd.music", hideInApps = emptySet()) != null)
    }

    @Test fun `hideReason names which rule fired`() {
        assertEquals("camera", WidgetController.hideReason(
            cameraActive = true, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = null, hideInApps = emptySet()))
        assertEquals("car_settings", WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "com.byd.carsettings", hideInApps = emptySet()))
        assertEquals("youtube", WidgetController.hideReason(
            cameraActive = false, youtubeForeground = true, hideOnYoutube = true,
            foregroundPkg = null, hideInApps = emptySet()))
        assertEquals("app:com.android.chrome", WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "com.android.chrome", hideInApps = setOf("com.android.chrome")))
        assertNull(WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = null, hideInApps = emptySet()))
    }

    private val launcher = setOf("com.byd.launcher")

    private fun homeOnlyReason(
        foregroundPkg: String?,
        homeOnly: Boolean = true,
        homePackages: Set<String> = launcher,
        cameraActive: Boolean = false,
    ) = WidgetController.hideReason(
        cameraActive = cameraActive, youtubeForeground = false, hideOnYoutube = false,
        foregroundPkg = foregroundPkg, hideInApps = emptySet(),
        homeOnly = homeOnly, homePackages = homePackages)

    @Test fun `home-only off leaves another app visible`() {
        assertNull(homeOnlyReason("ru.yandex.yandexnavi", homeOnly = false))
    }

    @Test fun `home-only keeps the widget on the launcher`() {
        assertNull(homeOnlyReason("com.byd.launcher"))
    }

    @Test fun `home-only hides the widget in another app`() {
        assertEquals("not_home:ru.yandex.yandexnavi", homeOnlyReason("ru.yandex.yandexnavi"))
    }

    @Test fun `home-only keeps the widget when the foreground is unknown`() {
        assertNull(homeOnlyReason(null))
    }

    @Test fun `home-only keeps the widget when no launcher was resolved`() {
        assertNull(homeOnlyReason("ru.yandex.yandexnavi", homePackages = emptySet()))
    }

    @Test fun `camera still wins over home-only`() {
        assertEquals("camera", homeOnlyReason("com.byd.launcher", cameraActive = true))
    }

    @Test fun `hide list still names its own reason with home-only on`() {
        assertEquals("app:com.android.chrome", WidgetController.hideReason(
            cameraActive = false, youtubeForeground = false, hideOnYoutube = false,
            foregroundPkg = "com.android.chrome", hideInApps = setOf("com.android.chrome"),
            homeOnly = true, homePackages = launcher))
    }

    private val projection = setOf("com.shihab.diplay", "com.byd.carplay.ui")

    private data class Other(
        val cameraActive: Boolean = false,
        val youtubeForeground: Boolean = false,
        val hideOnYoutube: Boolean = false,
        val hideInApps: Set<String> = emptySet(),
        val homeOnly: Boolean = false,
        val homePackages: Set<String> = emptySet(),
    )

    private fun projectionReason(
        foregroundPkg: String?,
        projectionPackages: Set<String> = projection,
        other: Other = Other(),
    ) = WidgetController.hideReason(
        cameraActive = other.cameraActive, youtubeForeground = other.youtubeForeground,
        hideOnYoutube = other.hideOnYoutube, foregroundPkg = foregroundPkg, hideInApps = other.hideInApps,
        homeOnly = other.homeOnly, homePackages = other.homePackages, projectionPackages = projectionPackages)

    @Test fun `a projection app on top hides the widget and names its package`() {
        assertEquals("projection:com.shihab.diplay", projectionReason("com.shihab.diplay"))
        assertEquals("projection:com.byd.carplay.ui", projectionReason("com.byd.carplay.ui"))
    }

    @Test fun `an empty projection set changes no earlier result`() {
        assertNull(projectionReason("com.shihab.diplay", projectionPackages = emptySet()))
        assertEquals("car_settings", projectionReason("com.byd.carsettings", projectionPackages = emptySet()))
        assertEquals("app:com.android.chrome", projectionReason(
            "com.android.chrome", projectionPackages = emptySet(), other = Other(hideInApps = setOf("com.android.chrome"))))
        assertEquals("not_home:com.shihab.diplay", projectionReason(
            "com.shihab.diplay", projectionPackages = emptySet(), other = Other(homeOnly = true, homePackages = launcher)))
    }

    @Test fun `an unrelated, unknown or look-alike foreground is not a projection`() {
        assertNull(projectionReason(null))
        assertNull(projectionReason("ru.yandex.yandexnavi"))
        assertNull(projectionReason("com.shihab.diplay.extra"))
        assertNull(projectionReason("COM.SHIHAB.DIPLAY"))
        assertNull(projectionReason(""))
    }

    @Test fun `camera outranks a projection app`() {
        assertEquals("camera", projectionReason("com.shihab.diplay", other = Other(cameraActive = true)))
    }

    @Test fun `projection outranks car settings, youtube, the hide list and home-only`() {
        assertEquals("projection:com.byd.carsettings", projectionReason(
            "com.byd.carsettings", projectionPackages = setOf("com.byd.carsettings")))
        assertEquals("projection:anddea.youtube", projectionReason(
            "anddea.youtube", projectionPackages = setOf("anddea.youtube"),
            other = Other(youtubeForeground = true, hideOnYoutube = true)))
        assertEquals("projection:com.shihab.diplay", projectionReason(
            "com.shihab.diplay", other = Other(hideInApps = setOf("com.shihab.diplay"))))
        assertEquals("projection:com.shihab.diplay", projectionReason(
            "com.shihab.diplay", other = Other(homeOnly = true, homePackages = launcher)))
    }

    @Test fun `the projection reason is not mistaken for a suppression`() {
        assertFalse(projectionReason("com.shihab.diplay")!!.startsWith("suppressed:"))
    }
}
