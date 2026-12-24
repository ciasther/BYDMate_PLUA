package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrModelSpecTest {

    @Test
    fun `GIGAAM_V3_RU and GIGAAM_V4_RU_EN match expected metadata and thresholds`() {
        val v3 = AsrModelSpec.GIGAAM_V3_RU
        assertEquals("gigaam-v3-ru", v3.id)
        assertEquals("gigaam-v3-ru", v3.dirName)
        assertEquals(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-nemo-ctc-giga-am-v3-russian-2025-12-16.tar.bz2",
            v3.url,
        )
        assertEquals(226L * 1024 * 1024, v3.archiveBytes)
        assertNull(v3.archiveSha256)
        assertEquals(226, v3.sizeMb)
        assertEquals(226L * 1024 * 1024 * 22 / 10, v3.requiredFreeBytes)
        assertEquals(AsrModelKind.CTC, v3.kind)

        val v4 = AsrModelSpec.GIGAAM_V4_RU_EN
        assertEquals("gigaam-v4-ru-en", v4.id)
        assertEquals("gigaam-v4-ru-en", v4.dirName)
        assertEquals(
            "https://github.com/AndyShaman/BYDMate/releases/download/asr-gigaam-v4/" +
                "sherpa-onnx-nemo-ctc-gigaam-v4-ru-en-int8.tar.bz2",
            v4.url,
        )
        assertEquals(160_261_337L, v4.archiveBytes)
        assertEquals("6191bd6a3f666b4cdeb449d7629b08875de0aaf40afd512426fc27a31b3d064e", v4.archiveSha256)
        assertEquals(153, v4.sizeMb)
        assertEquals(450L * 1024 * 1024, v4.requiredFreeBytes)
        assertEquals(AsrModelKind.CTC, v4.kind)
    }

    @Test
    fun `CANARY_ES matches expected metadata, pinned sha256, and ALL list`() {
        val canary = AsrModelSpec.CANARY_ES
        assertEquals("canary-es", canary.id)
        assertEquals("canary-es", canary.dirName)
        assertEquals(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8.tar.bz2",
            canary.url,
        )
        assertEquals(153_692_328L, canary.archiveBytes)
        assertEquals("7a38ed8b13f014ad632b09ff8d22e0c6f1359dd046af9235d281dfae841b9ab9", canary.archiveSha256)
        assertEquals(147, canary.sizeMb)
        assertEquals(380L * 1024 * 1024, canary.requiredFreeBytes)
        assertEquals(AsrModelKind.CANARY, canary.kind)
        assertEquals(
            listOf(
                AsrModelSpec.GIGAAM_V3_RU,
                AsrModelSpec.GIGAAM_V4_RU_EN,
                AsrModelSpec.CANARY_ES,
                AsrModelSpec.PARAKEET_V3_PL_UK,
                AsrModelSpec.PARAKEET_V3_FP_PL_UK,
            ),
            AsrModelSpec.ALL,
        )
    }

    @Test
    fun `forLanguage maps RU and EN to v4, ES to CANARY_ES, and online languages to null`() {
        assertEquals(AsrModelSpec.GIGAAM_V4_RU_EN, AsrModelSpec.forLanguage(VoiceLanguage.RU))
        assertEquals(AsrModelSpec.GIGAAM_V4_RU_EN, AsrModelSpec.forLanguage(VoiceLanguage.EN))
        assertEquals(AsrModelSpec.CANARY_ES, AsrModelSpec.forLanguage(VoiceLanguage.ES))
        assertEquals(AsrModelSpec.PARAKEET_V3_FP_PL_UK, AsrModelSpec.forLanguage(VoiceLanguage.PL))
        assertEquals(AsrModelSpec.PARAKEET_V3_FP_PL_UK, AsrModelSpec.forLanguage(VoiceLanguage.UK))
        listOf(
            VoiceLanguage.RO,
            VoiceLanguage.KK,
            VoiceLanguage.UZ,
            VoiceLanguage.AR,
            VoiceLanguage.DE,
            VoiceLanguage.TR,
        ).forEach { lang ->
            assertNull(lang.name, AsrModelSpec.forLanguage(lang))
        }
    }

    @Test
    fun `the PL and UK model is four files pinned by revision, size and hash`() {
        val p = AsrModelSpec.PARAKEET_V3_FP_PL_UK
        assertEquals(AsrModelKind.TRANSDUCER, p.kind)
        assertEquals("parakeet-tdt-v3-fp", p.id)
        assertEquals(p, AsrModelSpec.byId(p.id))
        // A branch name here would let the files change under the hashes and break every new install.
        assertTrue(p.url, Regex("https://huggingface\\.co/[^/]+/[^/]+/resolve/[0-9a-f]{40}/").matches(p.url))
        assertEquals(
            mapOf(
                "encoder.int8.onnx" to 653_312_901L,
                "decoder.int8.onnx" to 11_845_274L,
                "joiner.int8.onnx" to 6_355_277L,
                "tokens.txt" to 93_939L,
            ),
            p.files.associate { it.name to it.bytes },
        )
        assertTrue(p.files.all { Regex("[0-9a-f]{64}").matches(it.sha256) })
        assertEquals(p.files.size, p.files.map { it.sha256 }.toSet().size)
        assertEquals(671_607_391L, p.archiveBytes)
        assertNull(p.archiveSha256)
        assertEquals(640, p.sizeMb)
        assertTrue(p.requiredFreeBytes > p.archiveBytes)
        assertTrue(AsrModelSpec.ALL.none { it.id.startsWith("whisper") })
    }

    @Test
    fun `the earlier PL and UK model keeps its own directory and has no address to download from`() {
        val old = AsrModelSpec.PARAKEET_V3_PL_UK
        assertEquals("parakeet-tdt-v3", old.id)
        assertEquals("parakeet-tdt-v3", old.dirName)
        assertEquals(AsrModelKind.TRANSDUCER, old.kind)
        assertEquals("", old.url)
        assertTrue(old.files.isEmpty())
        assertEquals(AsrModelSpec.ALL.size, AsrModelSpec.ALL.map { it.dirName }.toSet().size)
    }
}
