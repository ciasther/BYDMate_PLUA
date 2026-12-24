package com.bydmate.app.voice.answers

import com.bydmate.app.data.autoservice.Pm25
import com.bydmate.app.data.carstatus.CarServiceStatus
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.data.telegram.LiveTrip
import com.bydmate.app.navdata.NavGuidanceHub
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceHistory
import com.bydmate.app.voice.VoiceLanguage
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The one entry of read questions: sources, their freshness, the time limit, failures and cancellation. */
@OptIn(ExperimentalCoroutinesApi::class)
class VehicleAnswersTest {

    private val pl = VoiceLanguage.PL

    private var snapshot: DiParsData? = diParsData(soc = 72, speed = 50)
    private var ageMs: Long? = 0
    private var range: Double? = 200.0
    private var electric = true
    private var service: suspend () -> CarServiceStatus? = { null }
    private var nav = NavGuidanceHub.Snapshot(active = true, totalDistMeters = 100_000)
    private var liveTrip: LiveTrip? = null

    private val gate = object : VoiceGate {
        override fun isEnabled() = true
        override fun ttsEnabled() = true
        override fun vehicleSnapshot() = snapshot
        override fun snapshotAgeMs() = ageMs
        override fun rangeKm() = range
    }
    private val car = object : CarReads {
        override suspend fun seats(d: DiParsData) = SeatLevels(0, 0, 0, 0)
        override suspend fun wheelHeat(): Int? = 2
        override suspend fun driveModeTarget(): Int? = null
        override suspend fun sohPercent(): Double? = 97.0
        override suspend fun service() = service.invoke()
        override suspend fun air(): Pm25? = null
        override fun lastScanCodes(): Int? = null
    }
    private val drive = object : DriveReads {
        override fun electricOnly() = electric
        override suspend fun capacityKwh(): Double? = 60.0
        override fun consumptionNow(): Double? = 16.0
        override suspend fun consumptionAvg(): Double? = 17.0
        override fun trip() = liveTrip
        override fun nav(nowMs: Long) = nav
        override fun playing(): NowPlaying? = null
    }
    private val history = mockk<VoiceHistory>()
    private val answers = VehicleAnswers(gate, history, car, drive).also { it.clock = { 0L } }

    private suspend fun ask(q: VehicleQuestion, language: VoiceLanguage = pl) = answers.answer(q, language)

    private fun text(s: String) = VehicleAnswer.Text(s)

    // --- freshness ---

    @Test fun `a snapshot counts up to 30 seconds, an older or undated one is no reading`() = runTest {
        ageMs = 30_000
        assertEquals(text("Poziom naładowania baterii to 72 procent."), ask(VehicleQuestion.SOC))
        for (old in listOf(30_001L, null)) {
            ageMs = old
            assertEquals("$old", VehicleAnswer.NoData, ask(VehicleQuestion.SOC))
            assertEquals("$old", VehicleAnswer.NoData, ask(VehicleQuestion.SPEED))
        }
    }

    @Test fun `no snapshot is no data, a recorded source still answers`() = runTest {
        snapshot = null
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.SPEED))
        assertEquals(text("Kondycja baterii: 97 procent."), ask(VehicleQuestion.BATTERY_HEALTH))
    }

    // --- the time limit ---

    @Test fun `a source that never answers gives up after 4 seconds`() = runTest {
        service = { awaitCancellation() }
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.FAULTS))
        assertEquals(4_000L, currentTime)
    }

    @Test fun `an answer just before the limit still counts`() = runTest {
        service = { delay(3_999); CarServiceStatus(0, null, null) }
        assertEquals(text("Auto nie zgłasza usterek."), ask(VehicleQuestion.FAULTS))
    }

    @Test fun `after a timeout the next question is answered`() = runTest {
        service = { awaitCancellation() }
        ask(VehicleQuestion.FAULTS)
        service = { CarServiceStatus(1, null, null) }
        assertEquals(text("Auto zgłasza 1 usterkę."), ask(VehicleQuestion.FAULTS))
    }

    // --- failures and cancellation ---

    @Test fun `a source that throws is no data and does not break the next question`() = runTest {
        service = { error("provider is gone") }
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.FAULTS))
        assertEquals(text("Prędkość 50 kilometrów na godzinę."), ask(VehicleQuestion.SPEED))
    }

    @Test fun `a source that cancels itself is no data, not a cancelled session`() = runTest {
        service = { throw CancellationException("inner") }
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.FAULTS))
    }

    @Test fun `cancelling the session stops the read and answers nothing`() = runTest {
        val stopped = CompletableDeferred<Unit>()
        service = { try { awaitCancellation() } finally { stopped.complete(Unit) } }
        var answered = false
        val asking = async { ask(VehicleQuestion.FAULTS).also { answered = true } }
        runCurrent()
        asking.cancel()
        runCurrent()
        assertTrue(asking.isCancelled)
        assertTrue("the read goes on after the session", stopped.isCompleted)
        assertTrue("an answer after the cancellation", !answered)
    }

    // --- sources ---

    @Test fun `history questions go to the history`() = runTest {
        coEvery { history.answer(VehicleQuestion.DISTANCE_TODAY, pl) } returns "Dziś 12 kilometrów."
        assertEquals(text("Dziś 12 kilometrów."), ask(VehicleQuestion.DISTANCE_TODAY))
    }

    @Test fun `the wheel, the seats and the drive mode are read from the car`() = runTest {
        assertEquals(text("Grzanie kierownicy jest włączone."), ask(VehicleQuestion.WHEEL_HEAT_STATE))
        assertEquals(text("Grzanie i wentylacja foteli nie są włączone."), ask(VehicleQuestion.SEATS_STATE))
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.DRIVE_MODE))
    }

    @Test fun `new questions have no answer outside Polish and Ukrainian`() = runTest {
        for (q in listOf(VehicleQuestion.CAN_REACH, VehicleQuestion.FAULTS, VehicleQuestion.SPEED, VehicleQuestion.CAR_REPORT)) {
            assertEquals("$q", VehicleAnswer.NoData, ask(q, VoiceLanguage.EN))
        }
    }

    // --- a hybrid ---

    @Test fun `a hybrid tells no consumption and leaves it out of the trip`() = runTest {
        liveTrip = LiveTrip(km = 20.0, kwh = 3.0, startedAtMs = 0)
        assertEquals(text("Ta trasa: 20 kilometrów, zużycie 15,0 kilowatogodziny na 100 kilometrów."), ask(VehicleQuestion.TRIP_NOW))
        electric = false
        assertEquals(text("Ta trasa: 20 kilometrów."), ask(VehicleQuestion.TRIP_NOW))
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.CONSUMPTION_NOW))
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.CONSUMPTION_AVG))
    }

    @Test fun `a hybrid reaches on fuel and battery together and needs both readings`() = runTest {
        electric = false
        snapshot = diParsData().copy(fuelRangeKm = 80, evRangeKm = 60)
        assertEquals(text("Tak. Do celu 100 kilometrów, zasięg 140 kilometrów."), ask(VehicleQuestion.CAN_REACH))
        snapshot = diParsData().copy(fuelRangeKm = 80, evRangeKm = null)
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.CAN_REACH))
        snapshot = diParsData().copy(fuelRangeKm = null, evRangeKm = 300)
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.CAN_REACH))
    }

    @Test fun `an electric car reaches on its range`() = runTest {
        assertEquals(text("Tak. Do celu 100 kilometrów, zasięg 200 kilometrów."), ask(VehicleQuestion.CAN_REACH))
        range = null
        assertEquals(VehicleAnswer.NoData, ask(VehicleQuestion.CAN_REACH))
    }
}
