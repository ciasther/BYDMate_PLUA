package com.bydmate.app.voice

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** An empty frame stands where sound was left out: speech before it and after it are two phrases. */
class GigaAmSpeechCutTest {

    /** Ends a phrase like Silero: after 0.8 s of pieces silent as a whole, counting every sample it is given. */
    private class CountingVad : VadHandle {
        private val heard = mutableListOf<Float>()
        private val queue = ArrayDeque<Pair<Long, FloatArray>>()
        private var start = -1
        private var end = 0

        override fun acceptWaveform(samples: FloatArray) {
            if (samples.any { it != 0f }) {
                if (start < 0) start = heard.size
                end = heard.size + samples.size
            }
            heard += samples.asList()
            if (start < 0 || heard.size - end < MIN_SILENCE) return
            if (end - start >= MIN_SPEECH) queue += start.toLong() to heard.subList(start, end).toFloatArray()
            start = -1
        }

        override fun isSpeechDetected() = start >= 0
        override fun empty() = queue.isEmpty()
        override fun front() = queue.first().second
        override fun frontWithStart() = queue.first()
        override fun pop() { queue.removeFirst() }
        override fun close() = Unit
    }

    private val decoded = mutableListOf<FloatArray>()

    private suspend fun events(preRollMs: Int, vararg pcm: List<ShortArray>): List<ContinuousAsrEvent> {
        val recognizer = object : RecognizerHandle {
            override fun decode(samples: FloatArray, hotwords: String): String {
                decoded += samples
                return "phrase ${decoded.size}"
            }
            override fun close() = Unit
        }
        val manager = mockk<GigaAmModelManager>(relaxed = true) { every { isReady() } returns true }
        val engine = GigaAmAsrEngine(manager, { recognizer }, { CountingVad() }, preRollMs = preRollMs)
        return engine.transcribe(pcm.toList().flatten().asFlow()).toList()
    }

    private fun speech(frames: Int, level: Int) = List(frames) { ShortArray(FRAME) { level.toShort() } }
    private fun silence(frames: Int) = speech(frames, 0)
    private val cut = listOf(ShortArray(0))

    private fun sound(frames: Int, level: Int) = FloatArray(frames * FRAME) { level / 32768f }
    private fun phrase(n: Int) = listOf(ContinuousAsrEvent.Decoding, ContinuousAsrEvent.Utterance("phrase $n"))

    @Test fun `speech cut in two gives two phrases and no silence tick, the second without the sound of the first`() = runTest {
        for (preRollMs in listOf(0, PRE_ROLL_MS)) {
            decoded.clear()
            val events = events(preRollMs, speech(3, FIRST), cut, speech(4, SECOND), cut)

            assertEquals(
                "$preRollMs",
                listOf(ContinuousAsrEvent.SpeechStart) + phrase(1) + ContinuousAsrEvent.SpeechStart + phrase(2),
                events,
            )
            assertArrayEquals("$preRollMs", sound(3, FIRST), decoded[0], 0f)
            // The pre-roll ends with the frame the speech was noticed in, so it adds the rest: silence of the cut.
            val before = if (preRollMs == 0) FloatArray(0) else sound(PRE_ROLL_MS / 100 - 1, 0)
            assertArrayEquals("$preRollMs", before + sound(4, SECOND), decoded[1], 0f)
        }
    }

    @Test fun `speech too short for a phrase before the cut does not hold back the next speech start`() = runTest {
        for (preRollMs in listOf(0, PRE_ROLL_MS)) {
            decoded.clear()
            val events = events(preRollMs, speech(1, FIRST), cut, speech(4, SECOND), cut)

            assertEquals("$preRollMs", listOf(ContinuousAsrEvent.SpeechStart, ContinuousAsrEvent.SpeechStart) + phrase(1), events)
            assertEquals("$preRollMs: nothing of the short speech", 0, decoded.single().count { it == FIRST / 32768f })
        }
    }

    @Test fun `a cut in silence sends nothing and its second is not counted as silence`() = runTest {
        for (preRollMs in listOf(0, PRE_ROLL_MS)) {
            assertEquals("$preRollMs", emptyList<ContinuousAsrEvent>(), events(preRollMs, cut, cut))
            assertEquals(
                "$preRollMs",
                listOf(ContinuousAsrEvent.SilenceTick(100L), ContinuousAsrEvent.SilenceTick(200L)),
                events(preRollMs, silence(1), cut, silence(1)),
            )
        }
        assertEquals(0, decoded.size)
    }

    private companion object {
        const val FRAME = 1_600
        const val PRE_ROLL_MS = 400
        const val MIN_SILENCE = 12_800
        const val MIN_SPEECH = 4_000
        const val FIRST = 1_000
        const val SECOND = 2_000
    }
}
