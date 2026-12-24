package com.bydmate.app.ui.dashboard

import com.bydmate.app.ui.theme.AccentGreen
import com.bydmate.app.ui.theme.SocRed
import com.bydmate.app.ui.theme.SocYellow
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardTextTest {

    /** The pieces a line may break into: a plain space breaks, a no-break one does not. */
    private fun pieces(text: String) = breakAtSeparators(text).split(' ').map { it.replace('\u00A0', ' ') }

    @Test fun `a line breaks only after a dot or a plus, a number stays with its unit`() {
        assertEquals(listOf("17,2 kWh ·", "100 km ·", "2 h 5 min"), pieces("17,2 kWh · 100 km · 2 h 5 min"))
        assertEquals(listOf("12 kWh +", "3 l"), pieces("12 kWh + 3 l"))
        assertEquals(listOf("1 234 km"), pieces("1 234 km"))
    }

    @Test fun `the visible text does not change`() {
        for (text in listOf("", "31,8", "17,2 kWh · 100 km", "a+b")) {
            assertEquals(text, breakAtSeparators(text).replace('\u00A0', ' '))
        }
    }

    @Test fun `red is critical, yellow a warning, anything else is fine`() {
        assertEquals(SocRed, statusColor("critical"))
        assertEquals(SocYellow, statusColor("warning"))
        assertEquals(AccentGreen, statusColor("ok"))
        assertEquals(AccentGreen, statusColor("unknown"))
    }
}
