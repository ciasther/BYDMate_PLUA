package com.bydmate.app.voice

import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import com.bydmate.app.R
import com.bydmate.app.data.automation.testDispatcher
import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.data.vehicle.VehicleApi
import com.bydmate.app.data.vehicle.VehicleWriteError
import com.bydmate.app.util.appStringsOver
import com.bydmate.app.voice.answers.CarReads
import com.bydmate.app.voice.answers.SeatLevels
import com.bydmate.app.voice.run.DispatchRefusals
import com.bydmate.app.voice.run.LocalActions
import com.bydmate.app.voice.run.LocalClimate
import com.bydmate.app.voice.run.LocalGoals
import com.bydmate.app.voice.run.LocalLevelTexts
import com.bydmate.app.voice.run.LocalTexts
import com.bydmate.app.voice.run.Outcome
import com.bydmate.app.voice.session.CommandTools
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What reaches the car and the speaker for a PL/UK command and for its undo: the real dispatcher and
 *  the real ducking over a faked car and a faked audio service. */
class LocalWorkTest {
    private val pl = VoiceLanguage.PL
    private var snapshot: DiParsData = diParsData(speed = 0)
    private var ageMs: Long? = 1_000L

    /** What the car says of its seats when asked separately; null: the reading fails. */
    private var seats: SeatLevels? = SeatLevels(null, null, null, null)

    /** The commands the car was sent, in order, and those it does not carry out. */
    private val sent = mutableListOf<String>()
    private val broken = mutableMapOf<String, Throwable>()

    private var stream = 20
    private val audio = mockk<AudioManager>(relaxed = true) {
        every { isMusicActive } returns true
        every { getStreamMaxVolume(AudioManager.STREAM_MUSIC) } returns 40
        every { getStreamVolume(AudioManager.STREAM_MUSIC) } answers { stream }
        every { setStreamVolume(AudioManager.STREAM_MUSIC, any(), any()) } answers { stream = secondArg() }
    }
    private val capture = AudioCapture(audio, mockk<SharedPreferences>(relaxed = true))
    private val work = work()

    private fun work(): LocalWork {
        val context = mockk<Context>(relaxed = true) {
            every { getSystemService(Context.AUDIO_SERVICE) } returns audio
            every { getSystemService(Context.NOTIFICATION_SERVICE) } returns mockk<NotificationManager>(relaxed = true)
            every { getString(R.string.auto_err_not_supported) } returns NOT_SUPPORTED
            every { getString(R.string.auto_err_not_done) } returns NOT_DONE
            every { getString(R.string.auto_err_unreachable) } returns UNREACHABLE
        }
        val vehicle = mockk<VehicleApi>(relaxed = true) {
            coEvery { dispatch(any()) } answers {
                val command = firstArg<String>()
                sent += command
                broken[command]?.let { Result.failure(it) } ?: Result.success(Unit)
            }
        }
        val gate = mockk<VoiceGate>(relaxed = true) {
            every { vehicleSnapshot() } answers { snapshot }
            every { snapshotAgeMs() } answers { ageMs }
        }
        val car = mockk<CarReads> { coEvery { seats(any()) } answers { seats ?: error("no link") } }
        val dispatcher = testDispatcher(vehicle, context = context, audioCapture = capture, appStrings = appStringsOver(context))
        val tools = CommandTools(context, gate, dispatcher, mockk(), { mockk() }, mockk())
        val actions = LocalActions(gate, dispatcher, DispatchRefusals(context))
        val runner = LocalRunner(tools, actions, LocalClimate(gate, actions) { car }, LocalGoals(actions, tools) { null }, mockk()) { null }
        return LocalWork(runner, gate) { 0L }
    }

    private suspend fun run(result: ParseResult): List<Outcome> = work.run(result, pl, "", confirmed = false)

    private suspend fun assertCannotUndo() {
        val count = sent.size
        assertEquals(LocalTexts.cannotUndo(pl), work.undo(pl).single().text)
        assertEquals("nothing is sent", count, sent.size)
    }

    // --- seats of a car whose snapshot always says 0 (#441) ---

    private val zeroSeats = diParsData(speed = 0).copy(seatHeatDriver = 0, seatVentDriver = 0, seatHeatPassenger = 0, seatVentPassenger = 0)

    @Test fun `seat heating goes back to the level asked of the car, not to the 0 of the snapshot`() = runTest {
        snapshot = zeroSeats
        seats = SeatLevels(heatDriver = 1, ventDriver = null, heatPassenger = null, ventPassenger = null)
        run(ParseResult.Command(listOf("主驾座椅加热3档")))
        work.undo(pl)

        assertEquals(listOf("主驾座椅加热3档", "主驾座椅加热1档"), sent)
    }

    @Test fun `a seat level nobody knows is not undone, least of all by switching the seat off`() = runTest {
        snapshot = zeroSeats
        for (unknown in listOf(SeatLevels(null, null, null, null), null)) {
            seats = unknown
            for (command in listOf("主驾座椅加热3档", "副驾座椅加热3档", "主驾座椅通风3档", "副驾座椅通风3档")) {
                run(ParseResult.Command(listOf(command)))
                assertCannotUndo()
            }
        }
    }

    // --- a step more, a step less ---

    @Test fun `warmer at a setpoint of 0 or outside the scale says the temperature is unknown`() = runTest {
        for (acTemp in listOf(null, 0, 15, 34)) {
            snapshot = diParsData(speed = 0, acTemp = acTemp)
            for (change in listOf(1, -1)) {
                val told = run(ParseResult.RelativeTemp(change)).single()
                assertTrue("$acTemp", told is Outcome.Refused)
                assertEquals("$acTemp", VoiceOverlayText.tempUnknown(pl), told.text)
            }
        }
        assertEquals(emptyList<String>(), sent)
    }

    @Test fun `a seat level that cannot be read is said to be unknown, the 0 of the snapshot is not taken for it`() = runTest {
        snapshot = zeroSeats
        val seatTargets = StepTarget.entries - setOf(StepTarget.FAN, StepTarget.WHEEL_HEAT)
        for (unknown in listOf(null, SeatLevels(null, null, null, null))) {
            seats = unknown
            for (target in seatTargets) for (delta in listOf(1, -1)) {
                val told = run(ParseResult.Step(target, delta)).single()
                assertTrue("$target $delta $unknown", told is Outcome.Refused)
                assertEquals("$target $delta $unknown", LocalLevelTexts.levelUnknown(pl, target), told.text)
            }
        }
        assertEquals(emptyList<String>(), sent)
    }

    private val steps = listOf(
        ParseResult.RelativeTemp(1) to "设置温度23",
        ParseResult.Step(StepTarget.FAN, 1) to "风量4",
        ParseResult.Step(StepTarget.SEAT_HEAT_DRIVER, 1) to "主驾座椅加热2档",
    )

    @Test fun `a step goes on from a reading of up to 30 s, an older one or of unknown age sends nothing`() = runTest {
        snapshot = diParsData(speed = 0, acTemp = 22, fanLevel = 3).copy(seatHeatDriver = 1)
        seats = SeatLevels(heatDriver = 1, ventDriver = 0, heatPassenger = 0, ventPassenger = 0)
        for (stale in listOf(30_001L, null)) {
            ageMs = stale
            for ((step, _) in steps) assertTrue("$stale $step", run(step).single() is Outcome.Refused)
            assertEquals("$stale", emptyList<String>(), sent)
        }
        ageMs = 30_000L
        for ((step, _) in steps) run(step)
        assertEquals(steps.map { it.second }, sent)
    }

    @Test fun `a fan that is off is not turned down, and goes up to 1`() = runTest {
        snapshot = diParsData(speed = 0, fanLevel = 0)
        val told = run(ParseResult.Step(StepTarget.FAN, -1)).single()
        assertEquals(LocalLevelTexts.alreadyOff(pl, StepTarget.FAN), told.text)
        assertEquals(emptyList<String>(), sent)

        run(ParseResult.Step(StepTarget.FAN, 1))
        assertEquals(listOf("风量1"), sent)
    }

    // --- several commands ---

    private val three = listOf("自动空调", "主驾座椅加热3档", "内循环")

    private fun List<Outcome>.done() = filterIsInstance<Outcome.Done>().map { it.did }
    private fun List<Outcome>.reasons() = filterIsInstance<Outcome.Refused>().map { it.label to it.reason }

    @Test fun `a command the car does not have stops none of the others`() = runTest {
        broken[three[1]] = VehicleWriteError.AllowlistMiss("seat")
        val outcomes = run(ParseResult.Command(three))

        assertEquals(three, sent)
        assertEquals(listOf<ParseResult>(ParseResult.Command(listOf(three[0], three[2]))), outcomes.done())
        assertEquals(listOf(VoiceCommandLabels.of(listOf(three[1])) to NOT_SUPPORTED), outcomes.reasons())
    }

    @Test fun `each refused command is told with its own reason`() = runTest {
        broken[three[0]] = VehicleWriteError.AllowlistMiss("climate")
        broken[three[1]] = VehicleWriteError.ReadbackMismatch("seat", "log line")
        val outcomes = run(ParseResult.Command(three))

        assertEquals(three, sent)
        assertEquals(listOf<ParseResult>(ParseResult.Command(listOf(three[2]))), outcomes.done())
        assertEquals(
            listOf(VoiceCommandLabels.of(listOf(three[0])) to NOT_SUPPORTED, VoiceCommandLabels.of(listOf(three[1])) to NOT_DONE),
            outcomes.reasons(),
        )
        val texts = outcomes.filterIsInstance<Outcome.Refused>().map { it.text.orEmpty() }
        assertTrue("$texts", NOT_SUPPORTED in texts[0] && NOT_DONE in texts[1])
    }

    @Test fun `once the car does not answer the rest is not sent`() = runTest {
        broken[three[1]] = VehicleWriteError.HelperUnreachable("seat", "binder dead")
        val outcomes = run(ParseResult.Command(three))

        assertEquals(three.take(2), sent)
        assertEquals(listOf<ParseResult>(ParseResult.Command(three.take(1))), outcomes.done())
        assertEquals("the unsent one is told too", listOf(VoiceCommandLabels.of(three.drop(1)) to UNREACHABLE), outcomes.reasons())
    }

    // --- volume ---

    @Test fun `louder by 5 at 38 of 40 is undone to 38, also while the music is ducked`() = runTest {
        for (ducked in listOf(false, true)) assertVolumeUndone(from = 38, "+5", expected = 40, ducked)
    }

    @Test fun `a volume in percent is undone to the level heard before, also while the music is ducked`() = runTest {
        for (ducked in listOf(false, true)) assertVolumeUndone(from = 20, "30%", expected = 12, ducked)
    }

    /** With [ducked] the levels are those the conversation gives back when it ends. */
    private suspend fun assertVolumeUndone(from: Int, payload: String, expected: Int, ducked: Boolean) {
        fun heard() = capture.pendingRestoreVolume() ?: stream
        stream = from
        val saved = if (ducked) capture.duckMusic() else null
        assertEquals("ducked=$ducked", if (ducked) from else null, saved)

        run(ParseResult.Volume(payload))
        assertEquals("ducked=$ducked", expected, heard())
        assertTrue(work.undo(pl).single() is Outcome.Done)

        assertEquals("ducked=$ducked", from, heard())
        capture.restoreMusic(saved)
        assertEquals("after the conversation, ducked=$ducked", from, stream)
    }

    private companion object {
        const val NOT_SUPPORTED = "auto tego nie ma"
        const val NOT_DONE = "auto tego nie zrobiło"
        const val UNREACHABLE = "auto nie odpowiada"
    }
}
