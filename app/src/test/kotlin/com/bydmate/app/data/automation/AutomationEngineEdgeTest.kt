package com.bydmate.app.data.automation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.data.local.dao.RuleDao
import com.bydmate.app.data.local.dao.RuleLogDao
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.local.entity.RuleEntity
import com.bydmate.app.data.local.entity.RuleLogEntity
import com.bydmate.app.data.local.entity.TriggerDef
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.data.repository.PlaceRepository
import com.bydmate.app.diagnostics.TraceRecorder
import com.bydmate.app.ui.overlay.OverlayNotificationManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.Runs
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Edge-semantics regressions from issue #51: rules firing right after the user
 * saves an edit, deferred fires after cooldown / park gating, and service_start
 * racing cold-start nulls in the very first poll tick.
 */
// SDK 33: on lower levels Robolectric rejects ContextCompat.registerReceiver
// (RECEIVER_NOT_EXPORTED permission fallback) thrown from the engine's init.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AutomationEngineEdgeTest {

    @get:Rule val trace = TraceRecorder()

    /** The engine's edge lines, without ids and padding. */
    private fun edgeLines() = trace.events()
        .map { it.replace(Regex(" #\\d+"), "").replace(Regex(" +"), " ") }
        .filter { it.startsWith("auto rule ") }

    private fun paramTrigger(param: String, op: String, value: String) = TriggerDef(
        param = param, chineseName = "", operator = op, value = value, displayName = param
    )

    private fun serviceStartTrigger() = TriggerDef(
        param = "", chineseName = "", operator = "", value = "",
        displayName = "start", kind = "service_start"
    )

    private fun rule(
        id: Long,
        triggers: List<TriggerDef>,
        logic: String = "AND",
        cooldown: Int = 0,
        requirePark: Boolean = false,
        lastTriggeredAt: Long? = null,
    ) = RuleEntity(
        id = id, name = "r$id",
        triggerLogic = logic,
        triggers = TriggerDef.listToJson(triggers),
        actions = ActionDef.listToJson(listOf(ActionDef("notify", "n", "notification"))),
        cooldownSeconds = cooldown,
        requirePark = requirePark,
        lastTriggeredAt = lastTriggeredAt,
    )

    private fun setup(
        context: Context = ApplicationProvider.getApplicationContext(),
        ruleLogDao: RuleLogDao = mockk<RuleLogDao>(relaxed = true),
        rulesProvider: () -> List<RuleEntity>,
    ): Pair<AutomationEngine, RuleDao> {
        val ruleDao = mockk<RuleDao>(relaxed = true) {
            coEvery { getEnabled() } answers { rulesProvider() }
        }
        val engine = AutomationEngine(
            ruleDao = ruleDao,
            ruleLogDao = ruleLogDao,
            actionDispatcher = mockk(relaxed = true),
            placeRepository = mockk<PlaceRepository> { coEvery { getAllSnapshot() } returns emptyList() },
            networkAvailableMonitor = mockk<NetworkAvailableMonitor> {
                every { lastAvailableAt } returns 0L
                every { probePending } returns false
            },
            context = context,
            appStrings = com.bydmate.app.util.AppStrings(ApplicationProvider.getApplicationContext()),
        )
        engine.interactiveProvider = { true }  // screen on unless a test says otherwise
        return engine to ruleDao
    }

    @Test fun `editing rule triggers reseeds edge state instead of firing`() = runBlocking {
        var current = rule(1, listOf(paramTrigger("Speed", ">", "40")))
        val (engine, ruleDao) = setup { listOf(current) }

        engine.evaluate(diParsData(speed = 10), null)  // seed: false under OLD triggers

        // User edits the rule: condition is now instantly true. Must reseed, not fire.
        current = current.copy(triggers = TriggerDef.listToJson(listOf(paramTrigger("ExtTemp", ">", "20"))))
        engine.evaluate(diParsData(exteriorTemp = 25), null)
        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }

        // A genuine front after the reseed still fires.
        engine.evaluate(diParsData(exteriorTemp = 10), null)
        engine.evaluate(diParsData(exteriorTemp = 25), null)
        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `front while park-gated is consumed, not deferred until parked`() = runBlocking {
        val r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), requirePark = true)
        val (engine, ruleDao) = setup { listOf(r) }

        engine.evaluate(diParsData(gear = 1, exteriorTemp = 10), null)  // parked, cold: seed false
        engine.evaluate(diParsData(gear = 4, exteriorTemp = 25), null)  // front happens while driving
        engine.evaluate(diParsData(gear = 1, exteriorTemp = 25), null)  // parked again, still hot

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `front during cooldown is consumed, not deferred until cooldown expires`() = runBlocking {
        var r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), cooldown = 600)
        val (engine, ruleDao) = setup { listOf(r) }

        engine.evaluate(diParsData(exteriorTemp = 10), null)  // seed false, no cooldown yet

        r = r.copy(lastTriggeredAt = System.currentTimeMillis())  // cooldown engaged
        engine.evaluate(diParsData(exteriorTemp = 25), null)      // front during cooldown

        r = r.copy(lastTriggeredAt = System.currentTimeMillis() - 700_000)  // cooldown over
        engine.evaluate(diParsData(exteriorTemp = 25), null)      // still true, no NEW front

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    // --- FuelPercent: the tank level is a param like SOC; no value means no match ---

    private fun fuelRule(cooldown: Int = 0, lastTriggeredAt: Long? = null) =
        rule(1, listOf(paramTrigger("FuelPercent", "<", "15")), cooldown = cooldown, lastTriggeredAt = lastTriggeredAt)

    @Test fun `FuelPercent below the threshold fires on the crossing from 16 to 14`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(fuelRule()) }

        engine.evaluate(diParsData(fuelPercent = 16), null)
        engine.evaluate(diParsData(fuelPercent = 14), null)

        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `FuelPercent exactly at the threshold is not below it`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(fuelRule()) }

        engine.evaluate(diParsData(fuelPercent = 16), null)
        engine.evaluate(diParsData(fuelPercent = 15), null)

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `FuelPercent without a value never matches`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(fuelRule()) }

        engine.evaluate(diParsData(fuelPercent = null), null)
        engine.evaluate(diParsData(fuelPercent = null), null)
        engine.evaluate(diParsData(fuelPercent = 16), null)
        engine.evaluate(diParsData(fuelPercent = null), null)

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `FuelPercent already below the threshold at the first sample is remembered, not fired`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(fuelRule()) }

        engine.evaluate(diParsData(fuelPercent = 10), null)
        engine.evaluate(diParsData(fuelPercent = 9), null)

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `FuelPercent crossing during the cooldown does not fire`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(fuelRule(cooldown = 1800, lastTriggeredAt = System.currentTimeMillis())) }

        engine.evaluate(diParsData(fuelPercent = 16), null)
        engine.evaluate(diParsData(fuelPercent = 14), null)

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    /** The first run is journalled and gone from the engine's running set, so it cannot gate the next fire. */
    private fun awaitRunsFinished(engine: AutomationEngine, ruleLogDao: RuleLogDao, runs: Int) {
        coVerify(timeout = 5_000, exactly = runs) { ruleLogDao.insert(any()) }
        val running = AutomationEngine::class.java.getDeclaredField("runningRuns")
            .apply { isAccessible = true }.get(engine) as java.util.concurrent.ConcurrentHashMap<*, *>
        val deadline = System.currentTimeMillis() + 5_000
        while (!running.isEmpty() && System.currentTimeMillis() < deadline) Thread.yield()
        assertEquals("a run is still going", true, running.isEmpty())
    }

    @Test fun `FuelPercent fires again after refuelling and a second drop once the first run has ended`() = runBlocking {
        val ruleLogDao = mockk<RuleLogDao>(relaxed = true)
        val (engine, ruleDao) = setup(ruleLogDao = ruleLogDao) { listOf(fuelRule()) }

        engine.evaluate(diParsData(fuelPercent = 16), null)
        engine.evaluate(diParsData(fuelPercent = 14), null)
        awaitRunsFinished(engine, ruleLogDao, 1)
        engine.evaluate(diParsData(fuelPercent = 60), null)
        engine.evaluate(diParsData(fuelPercent = 14), null)

        coVerify(exactly = 2) { ruleDao.updateLastTriggered(1, any()) }
    }

    // --- tire pressure: a reading of 0 or less is no value, never "below the threshold" ---

    private fun tireRule() = rule(1, listOf(paramTrigger("TirePressFL", "<", "200")))

    @Test fun `a tire pressure sample of 0 after 250 does not fire a below 200 alert`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(tireRule()) }

        engine.evaluate(diParsData(tirePressFL = 250), null)
        engine.evaluate(diParsData(tirePressFL = 0), null)
        engine.evaluate(diParsData(tirePressFL = 0), null)

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `a negative tire pressure is no value either`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(tireRule()) }

        engine.evaluate(diParsData(tirePressFL = 250), null)
        engine.evaluate(diParsData(tirePressFL = -1), null)

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `tire pressure falling from 250 to 190 fires once`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(tireRule()) }

        engine.evaluate(diParsData(tirePressFL = 250), null)
        engine.evaluate(diParsData(tirePressFL = 190), null)
        engine.evaluate(diParsData(tirePressFL = 180), null)

        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `tire pressure going 250, 0, 190 fires on the real low reading, the 0 was no state`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(tireRule()) }

        engine.evaluate(diParsData(tirePressFL = 250), null)
        engine.evaluate(diParsData(tirePressFL = 0), null)
        engine.evaluate(diParsData(tirePressFL = 190), null)

        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `a cold start with 0 then 190 fires, because 0 was not remembered as below the threshold`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(tireRule()) }

        engine.evaluate(diParsData(tirePressFL = 0), null)
        engine.evaluate(diParsData(tirePressFL = 190), null)

        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `a first real low reading is remembered, not fired`() = runBlocking {
        val (engine, ruleDao) = setup { listOf(tireRule()) }

        engine.evaluate(diParsData(tirePressFL = 190), null)
        engine.evaluate(diParsData(tirePressFL = 185), null)

        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `every wheel treats 0 as no value`() = runBlocking {
        for (wheel in listOf("TirePressFL", "TirePressFR", "TirePressRL", "TirePressRR")) {
            val (engine, ruleDao) = setup { listOf(rule(1, listOf(paramTrigger(wheel, "<", "200")))) }
            fun reading(kpa: Int) = when (wheel) {
                "TirePressFL" -> diParsData(tirePressFL = kpa)
                "TirePressFR" -> diParsData(tirePressFR = kpa)
                "TirePressRL" -> diParsData(tirePressRL = kpa)
                else -> diParsData(tirePressRR = kpa)
            }
            engine.evaluate(reading(250), null)
            engine.evaluate(reading(0), null)

            coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
        }
    }

    @Test fun `service_start AND-rule fires when param warms up on a later tick`() = runBlocking {
        val r = rule(1, listOf(serviceStartTrigger(), paramTrigger("ExtTemp", ">", "22")), logic = "AND")
        val (engine, ruleDao) = setup { listOf(r) }

        engine.evaluate(diParsData(exteriorTemp = null), null)  // first tick: data still cold
        engine.evaluate(diParsData(exteriorTemp = 25), null)    // within start window: must fire

        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `service_start fires exactly once per rule`() = runBlocking {
        val r = rule(1, listOf(serviceStartTrigger()))
        val (engine, ruleDao) = setup { listOf(r) }

        engine.evaluate(diParsData(soc = 50), null)
        engine.evaluate(diParsData(soc = 50), null)

        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `turn signal edge fires once on off to left transition`() = runBlocking {
        val r = rule(1, listOf(paramTrigger("TurnSignal", "==", "2")))
        val (engine, ruleDao) = setup { listOf(r) }

        engine.evaluate(diParsData(turnSignal = 1), null)  // seed: off
        engine.evaluate(diParsData(turnSignal = 2), null)  // front: left
        engine.evaluate(diParsData(turnSignal = 2), null)  // held on — no second front

        coVerify(exactly = 1) { ruleDao.updateLastTriggered(1, any()) }
    }

    @Test fun `rule with playSound plays chime once on fire`() = runBlocking {
        mockkObject(OverlayNotificationManager)
        try {
            every { OverlayNotificationManager.playNotificationSound(any()) } just Runs
            val r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23"))).copy(playSound = true)
            val (engine, _) = setup { listOf(r) }
            engine.evaluate(diParsData(exteriorTemp = 10), null)  // seed false
            engine.evaluate(diParsData(exteriorTemp = 25), null)  // front -> fire
            verify(timeout = 2000, exactly = 1) { OverlayNotificationManager.playNotificationSound(any()) }
        } finally {
            unmockkObject(OverlayNotificationManager)
        }
    }

    @Test fun `rule without playSound does not play chime`() = runBlocking {
        mockkObject(OverlayNotificationManager)
        try {
            every { OverlayNotificationManager.playNotificationSound(any()) } just Runs
            val r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")))
            val ruleLogDao = mockk<RuleLogDao>(relaxed = true)
            val ruleDao = mockk<RuleDao>(relaxed = true) {
                coEvery { getEnabled() } answers { listOf(r) }
            }
            val engine = AutomationEngine(
                ruleDao = ruleDao,
                ruleLogDao = ruleLogDao,
                actionDispatcher = mockk(relaxed = true),
                placeRepository = mockk<PlaceRepository> { coEvery { getAllSnapshot() } returns emptyList() },
                networkAvailableMonitor = mockk<NetworkAvailableMonitor> {
                    every { lastAvailableAt } returns 0L
                    every { probePending } returns false
                },
                context = ApplicationProvider.getApplicationContext<Context>(),
                appStrings = com.bydmate.app.util.AppStrings(ApplicationProvider.getApplicationContext()),
            )
            engine.evaluate(diParsData(exteriorTemp = 10), null)
            engine.evaluate(diParsData(exteriorTemp = 25), null)
            // Wait for the async executeAndLog to complete (its last step is the log insert),
            // then assert the chime never played.
            coVerify(timeout = 2000, exactly = 1) { ruleLogDao.insert(any()) }
            verify(exactly = 0) { OverlayNotificationManager.playNotificationSound(any()) }
        } finally {
            unmockkObject(OverlayNotificationManager)
        }
    }

    @Test fun `each edge is traced once with what the engine did, never per poll`() = runBlocking {
        var r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), cooldown = 600)
        val (engine, _) = setup { listOf(r) }

        engine.evaluate(diParsData(exteriorTemp = 25), null)  // already true at first sight
        engine.evaluate(diParsData(exteriorTemp = 25), null)  // held: no line
        engine.evaluate(diParsData(exteriorTemp = 10), null)
        r = r.copy(lastTriggeredAt = System.currentTimeMillis())
        engine.evaluate(diParsData(exteriorTemp = 25), null)  // front during cooldown
        engine.evaluate(diParsData(exteriorTemp = 10), null)
        r = r.copy(lastTriggeredAt = null)
        engine.evaluate(diParsData(exteriorTemp = 25), null)  // front that fires

        assertEquals(
            listOf(
                "auto rule id=1 edge=seed-first-check src=poll",
                "auto rule id=1 edge=skip:cooldown src=poll",
                "auto rule id=1 edge=fire src=poll",
            ),
            edgeLines(),
        )
    }

    private fun skipResults(entries: List<RuleLogEntity>) =
        entries.map { org.json.JSONArray(it.actionsResult).getJSONObject(0).getString("result") }

    private fun journalSetup(rules: () -> List<RuleEntity>): Triple<AutomationEngine, RuleDao, MutableList<RuleLogEntity>> {
        val entries = mutableListOf<RuleLogEntity>()
        val dao = mockk<RuleLogDao>(relaxed = true)
        coEvery { dao.insert(capture(entries)) } returns 1L
        val (engine, ruleDao) = setup(ruleLogDao = dao, rulesProvider = rules)
        return Triple(engine, ruleDao, entries)
    }

    @Test fun `a front blocked by cooldown writes one skip entry and leaves the counters alone`() = runBlocking {
        var r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), cooldown = 600)
        val (engine, ruleDao, entries) = journalSetup { listOf(r) }

        engine.evaluate(diParsData(exteriorTemp = 10), null)
        r = r.copy(lastTriggeredAt = System.currentTimeMillis())
        engine.evaluate(diParsData(exteriorTemp = 25), null)

        assertEquals(listOf("skipped:cooldown"), skipResults(entries))
        assertEquals(false, entries.single().success)
        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `a condition that stays true writes no further skip entries`() = runBlocking {
        var r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), cooldown = 600)
        val (engine, _, entries) = journalSetup { listOf(r) }
        engine.evaluate(diParsData(exteriorTemp = 10), null)
        r = r.copy(lastTriggeredAt = System.currentTimeMillis())

        repeat(5) { engine.evaluate(diParsData(exteriorTemp = 25), null) }

        assertEquals(1, entries.size)
    }

    @Test fun `a seed on first sight and a false condition write no skip entry`() = runBlocking {
        val r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), cooldown = 600,
            lastTriggeredAt = System.currentTimeMillis())
        val (engine, _, entries) = journalSetup { listOf(r) }

        engine.evaluate(diParsData(exteriorTemp = 25), null)
        engine.evaluate(diParsData(exteriorTemp = 10), null)
        engine.evaluate(diParsData(exteriorTemp = 11), null)

        assertEquals(emptyList<RuleLogEntity>(), entries)
    }

    @Test fun `repeated blocked fronts within the window write a single entry`() = runBlocking {
        var r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), cooldown = 600)
        val (engine, _, entries) = journalSetup { listOf(r) }
        engine.evaluate(diParsData(exteriorTemp = 10), null)
        r = r.copy(lastTriggeredAt = System.currentTimeMillis())

        repeat(3) {
            engine.evaluate(diParsData(exteriorTemp = 25), null)
            engine.evaluate(diParsData(exteriorTemp = 10), null)
        }

        assertEquals(1, entries.size)
    }

    @Test fun `a park-only front while driving writes a park skip entry`() = runBlocking {
        val r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")), requirePark = true)
        val (engine, ruleDao, entries) = journalSetup { listOf(r) }

        engine.evaluate(diParsData(gear = 4, exteriorTemp = 10), null)
        engine.evaluate(diParsData(gear = 4, exteriorTemp = 25), null)

        assertEquals(listOf("skipped:park"), skipResults(entries))
        coVerify(exactly = 0) { ruleDao.updateLastTriggered(any(), any()) }
    }

    @Test fun `a front that fires writes no skip entry`() = runBlocking {
        val r = rule(1, listOf(paramTrigger("ExtTemp", ">", "23")))
        val (engine, _, entries) = journalSetup { listOf(r) }

        engine.evaluate(diParsData(exteriorTemp = 10), null)
        engine.evaluate(diParsData(exteriorTemp = 25), null)
        assertEquals(false, entries.any { it.actionsResult.contains("skipped:") })
    }
}

