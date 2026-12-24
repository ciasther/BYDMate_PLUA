package com.bydmate.app.voice

import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AsrModelsTest {

    private fun modelsWith(v3Ready: Boolean, v4Ready: Boolean): AsrModels {
        val v3 = mockk<GigaAmModelManager>(relaxed = true).also {
            every { it.isReady() } returns v3Ready
        }
        val v4 = mockk<GigaAmModelManager>(relaxed = true).also {
            every { it.isReady() } returns v4Ready
        }
        return AsrModels { spec ->
            if (spec == AsrModelSpec.GIGAAM_V4_RU_EN) v4 else v3
        }
    }

    @Test
    fun `runnableSpec for RU prefers v4 when ready regardless of v3 readiness`() {
        assertEquals(
            AsrModelSpec.GIGAAM_V4_RU_EN,
            modelsWith(v3Ready = false, v4Ready = true).runnableSpec(VoiceLanguage.RU),
        )
        assertEquals(
            AsrModelSpec.GIGAAM_V4_RU_EN,
            modelsWith(v3Ready = true, v4Ready = true).runnableSpec(VoiceLanguage.RU),
        )
    }

    @Test
    fun `runnableSpec for RU keeps running v3 while v4 is not ready yet`() {
        assertEquals(
            AsrModelSpec.GIGAAM_V3_RU,
            modelsWith(v3Ready = true, v4Ready = false).runnableSpec(VoiceLanguage.RU),
        )
    }

    @Test
    fun `runnableSpec for RU returns v4 when neither v4 nor v3 is ready`() {
        assertEquals(
            AsrModelSpec.GIGAAM_V4_RU_EN,
            modelsWith(v3Ready = false, v4Ready = false).runnableSpec(VoiceLanguage.RU),
        )
    }

    @Test
    fun `runnableSpec for EN always returns v4 and never falls back to v3`() {
        assertEquals(
            AsrModelSpec.GIGAAM_V4_RU_EN,
            modelsWith(v3Ready = true, v4Ready = false).runnableSpec(VoiceLanguage.EN),
        )
        assertEquals(
            AsrModelSpec.GIGAAM_V4_RU_EN,
            modelsWith(v3Ready = false, v4Ready = true).runnableSpec(VoiceLanguage.EN),
        )
        assertEquals(
            AsrModelSpec.GIGAAM_V4_RU_EN,
            modelsWith(v3Ready = false, v4Ready = false).runnableSpec(VoiceLanguage.EN),
        )
    }

    @Test
    fun `runnableSpec for PL and UK is the new model once ready, the old one until then, never the cloud`() {
        val old = AsrModelSpec.PARAKEET_V3_PL_UK
        val new = AsrModelSpec.PARAKEET_V3_FP_PL_UK
        val expected = mapOf(
            emptySet<AsrModelSpec>() to new,
            setOf(old) to old,
            setOf(new) to new,
            setOf(old, new) to new,
            // A ready Russian model does not understand Polish or Ukrainian.
            setOf(AsrModelSpec.GIGAAM_V3_RU, AsrModelSpec.GIGAAM_V4_RU_EN) to new,
        )
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            for ((ready, spec) in expected) {
                val models = AsrModels { s -> mockk(relaxed = true) { every { isReady() } returns (s in ready) } }
                assertEquals("$language ready=${ready.map { it.id }}", spec, models.runnableSpec(language))
            }
        }
    }

    @Test
    fun `runnableSpec returns null for online-only languages`() {
        val models = modelsWith(v3Ready = true, v4Ready = true)
        assertNull(models.runnableSpec(VoiceLanguage.RO))
        assertNull(models.runnableSpec(VoiceLanguage.DE))
    }
}
