package com.bydmate.app.ui.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The DM-i energy-flow card shows three readings and derives nothing from them. */
class EnergyFlowUiTest {

    private fun ui(mode: Int? = null, power: Double? = null, rpm: Int? = null) = energyFlowUi(mode, power, rpm)

    @Test fun `work mode 0 to 3 maps to its mode and anything else is unknown`() {
        assertEquals(FlowMode.PARKED, ui(mode = 0).mode)
        assertEquals(FlowMode.EV, ui(mode = 1).mode)
        assertEquals(FlowMode.FORCED_EV, ui(mode = 2).mode)
        assertEquals(FlowMode.HEV, ui(mode = 3).mode)
        for (other in listOf(null, 4, -1, 99, Int.MAX_VALUE)) assertNull("$other", ui(mode = other).mode)
    }

    @Test fun `positive power is a draw, negative a charge, zero idle, no reading nothing`() {
        assertEquals(BatteryFlow.DRAW, ui(power = 1.0).batteryFlow)
        assertEquals(BatteryFlow.DRAW, ui(power = 12_345.0).batteryFlow)
        assertEquals(BatteryFlow.CHARGE, ui(power = -1.0).batteryFlow)
        assertEquals(BatteryFlow.CHARGE, ui(power = -50_000.0).batteryFlow)
        assertEquals(BatteryFlow.IDLE, ui(power = 0.0).batteryFlow)
        assertEquals(BatteryFlow.IDLE, ui(power = -0.0).batteryFlow)
        assertNull(ui(power = null).batteryFlow)
        assertNull(ui(power = null).batteryKw)
    }

    @Test fun `the kW value is the absolute power over 1000 without rounding`() {
        assertEquals(0.049, ui(power = 49.0).batteryKw!!, 1e-9)
        assertEquals(0.05, ui(power = 50.0).batteryKw!!, 1e-9)
        assertEquals(0.05, ui(power = -50.0).batteryKw!!, 1e-9)
        assertEquals(12.345, ui(power = -12_345.0).batteryKw!!, 1e-9)
        assertEquals(0.0, ui(power = 0.0).batteryKw!!, 0.0)
    }

    @Test fun `a power that is not a number is no reading at all`() {
        for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            val r = ui(power = bad)
            assertNull("$bad", r.batteryFlow)
            assertNull("$bad", r.batteryKw)
        }
    }

    @Test fun `the engine runs above 0 rpm only and an unknown rpm is unknown`() {
        assertEquals(true, ui(rpm = 1).engineRunning)
        assertEquals(true, ui(rpm = 4_200).engineRunning)
        assertEquals(false, ui(rpm = 0).engineRunning)
        assertEquals(false, ui(rpm = -1).engineRunning)
        assertEquals(false, ui(rpm = -300).engineRunning)
        assertNull(ui(rpm = null).engineRunning)
    }

    @Test fun `the readings are independent of each other`() {
        val r = ui(mode = 1, power = -8_000.0, rpm = 0)
        assertEquals(EnergyFlowUi(FlowMode.EV, false, BatteryFlow.CHARGE, 8.0), r)
        assertEquals(EnergyFlowUi(null, null, null, null), ui())
        assertEquals(EnergyFlowUi(FlowMode.HEV, true, null, null), ui(mode = 3, rpm = 2_000))
    }

    @Test fun `the card model holds no engine power`() {
        assertEquals(listOf("mode", "engineRunning", "batteryFlow", "batteryKw"),
            EnergyFlowUi::class.java.declaredFields.map { it.name }.filter { !it.startsWith("$") })
    }
}
