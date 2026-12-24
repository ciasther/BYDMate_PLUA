package com.bydmate.app.voice

import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File

/** Takes the place of the native recognizer and keeps the settings it was asked for. */
@Implements(OfflineRecognizer::class)
class ShadowOfflineRecognizer {
    @Implementation
    fun newFromFile(config: OfflineRecognizerConfig): Long {
        built = config
        return 1L
    }

    companion object {
        var built: OfflineRecognizerConfig? = null

        /** The real one loads the native library. */
        @JvmStatic
        @Implementation
        @Suppress("FunctionNaming", "unused") // the name Robolectric looks for
        fun __staticInitializer__() = Unit
    }
}

/** The word-piece vocabulary on disk and the recognizer settings that depend on it: a bad path ends the whole app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowOfflineRecognizer::class], instrumentedPackages = ["com.k2fsa.sherpa.onnx"])
class AsrBpeVocabTest {

    @get:Rule val tmp = TemporaryFolder()

    private val bundled = javaClass.classLoader!!.getResourceAsStream("voice/parakeet_bpe.vocab")!!.readBytes()

    @Test fun `the vocabulary is put beside the model once and a damaged one is written again`() {
        val dir = tmp.newFolder("model")
        val path = installBpeVocab(dir)!!
        assertEquals(File(dir, "bpe.vocab").absolutePath, path)
        assertTrue(bundled.contentEquals(File(path).readBytes()))

        File(path).setLastModified(1_000_000)
        assertEquals(path, installBpeVocab(dir))
        assertEquals("a good one is left alone", 1_000_000, File(path).lastModified())

        for (damaged in listOf(ByteArray(0), ByteArray(bundled.size), bundled.copyOf(100))) {
            File(path).writeBytes(damaged)
            assertEquals(path, installBpeVocab(dir))
            assertTrue(bundled.contentEquals(File(path).readBytes()))
        }
        assertEquals(listOf("bpe.vocab"), dir.list()!!.toList())
    }

    @Test fun `no path when the vocabulary cannot be written`() {
        assertNull(installBpeVocab(File(tmp.root, "missing")))
        val dir = tmp.newFolder("taken")
        File(dir, "bpe.vocab/in-the-way").mkdirs()
        assertNull(installBpeVocab(dir))
    }

    /** Loads the production recognizer for [spec]; without [modelDir] the vocabulary has nowhere to go. */
    private fun recognizerFor(spec: AsrModelSpec, modelDir: Boolean = true): OfflineRecognizerConfig {
        ShadowOfflineRecognizer.built = null
        val filesDir = tmp.newFolder()
        if (modelDir) File(filesDir, "asr/${spec.dirName}").mkdirs()
        val real = GigaAmModelManager(
            mockk { every { this@mockk.filesDir } returns filesDir }, okhttp3.OkHttpClient(), spec = spec,
        )
        val ready = mockk<GigaAmModelManager>(relaxed = true) {
            every { isReady() } returns true
            every { this@mockk.spec } returns spec
            every { kind } returns spec.kind
            every { bpeVocabPath() } answers { real.bpeVocabPath() }
        }
        GigaAmAsrEngine(ready, integrityExecutor = {}).warmUp()
        return ShadowOfflineRecognizer.built!!
    }

    @Test fun `the PL and UK recognizer searches with hotwords of strength one`() {
        for (spec in listOf(AsrModelSpec.PARAKEET_V3_PL_UK, AsrModelSpec.PARAKEET_V3_FP_PL_UK)) {
            val config = recognizerFor(spec)
            assertEquals("modified_beam_search", config.decodingMethod)
            assertEquals(1.0f, config.hotwordsScore)
            assertEquals(4, config.maxActivePaths)
            assertEquals("bpe", config.modelConfig.modelingUnit)
            assertTrue(File(config.modelConfig.bpeVocab).length() > 0)
        }
    }

    @Test fun `without its vocabulary the PL and UK recognizer still works, without hotwords`() {
        val config = recognizerFor(AsrModelSpec.PARAKEET_V3_FP_PL_UK, modelDir = false)
        assertEquals("greedy_search", config.decodingMethod)
        assertEquals("", config.modelConfig.modelingUnit)
        assertEquals("", config.modelConfig.bpeVocab)
    }

    @Test fun `the other models get no vocabulary and no search`() {
        for (spec in listOf(AsrModelSpec.GIGAAM_V3_RU, AsrModelSpec.GIGAAM_V4_RU_EN, AsrModelSpec.CANARY_ES)) {
            val config = recognizerFor(spec)
            assertEquals(spec.id, "greedy_search", config.decodingMethod)
            assertEquals(spec.id, "", config.modelConfig.bpeVocab)
            assertEquals(spec.id, "", config.modelConfig.modelingUnit)
        }
    }
}
