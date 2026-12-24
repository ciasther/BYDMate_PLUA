package com.bydmate.app.ui.navigation

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ExternalRouteTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun `an intent built for the help or the assistant setup is read back`() {
        for (route in listOf(ExternalRoute.VOICE_HELP, ExternalRoute.ASSISTANT_SETUP)) checkRoundTrip(route)
    }

    private fun checkRoundTrip(route: String) {
        val i = ExternalRoute.intent(context, route)
        assertEquals(MainActivity::class.java.name, i.component?.className)
        assertTrue(i.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals(route, ExternalRoute.routeFrom(i))
    }

    @Test fun `null intent and a missing extra give no route`() {
        assertNull(ExternalRoute.routeFrom(null))
        assertNull(ExternalRoute.routeFrom(Intent()))
    }

    @Test fun `an unknown, empty or differently cased route is ignored`() {
        for (r in listOf("settings", "", " voice_help", "VOICE_HELP", "voice_help ", "../voice_help")) {
            assertNull("\"$r\"", ExternalRoute.routeFrom(Intent().putExtra(ExternalRoute.EXTRA_ROUTE, r)))
        }
    }

    @Test fun `an extra of the wrong type is ignored`() {
        assertNull(ExternalRoute.routeFrom(Intent().putExtra(ExternalRoute.EXTRA_ROUTE, 7)))
        assertNull(ExternalRoute.routeFrom(Intent().putExtra("other", ExternalRoute.VOICE_HELP)))
    }
}
