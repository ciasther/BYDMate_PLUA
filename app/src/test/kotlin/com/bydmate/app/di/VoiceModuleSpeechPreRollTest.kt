package com.bydmate.app.di

import android.content.Context
import com.bydmate.app.voice.AsrHotwords
import com.bydmate.app.voice.AsrLoadGuard
import com.bydmate.app.voice.AsrModelKind
import com.bydmate.app.voice.AsrModelSpec
import com.bydmate.app.voice.AsrModels
import com.bydmate.app.voice.ContinuousAsr
import com.bydmate.app.voice.GigaAmModelManager
import com.bydmate.app.voice.online.OpenRouterSttClient
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class VoiceModuleSpeechPreRollTest {
    private fun manager(kind: AsrModelKind) = mockk<GigaAmModelManager> { every { this@mockk.kind } returns kind }

    private fun configuredDuration(kind: AsrModelKind): Int =
        preRoll(VoiceModule.provideContinuousAsr(manager(kind), mockk<AsrLoadGuard>()))

    private fun field(engine: Any, name: String): Any? =
        engine.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(engine)

    private fun preRoll(engine: Any): Int = field(engine, "preRollMs") as Int

    /** The engine the language router builds for [spec] (null: the shared cloud engine). */
    private fun routedEngine(spec: AsrModelSpec?): Any {
        val models = mockk<AsrModels>()
        every { models.manager(any()) } answers { manager(firstArg<AsrModelSpec>().kind) }
        every { models.vadManager() } returns mockk<GigaAmModelManager>()
        val ctx = mockk<Context>(relaxed = true)
        val routed = VoiceModule.provideContinuousAsr(
            ctx, models, mockk<AsrLoadGuard>(), mockk<OpenRouterSttClient>(), AsrHotwords(),
        )
        val field = routed.javaClass.getDeclaredField("engineFor").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return (field.get(routed) as (AsrModelSpec?) -> ContinuousAsr)(spec)
    }

    @Test @Config(sdk = [29, 31, 34]) fun `every Android version gets the pre-roll of its model`() {
        assertEquals(400, configuredDuration(AsrModelKind.CTC))
        assertEquals(400, configuredDuration(AsrModelKind.CANARY))
        assertEquals(600, configuredDuration(AsrModelKind.TRANSDUCER))
    }

    @Test @Config(sdk = [29, 31, 34]) fun `the routed engines of every Android version get the same pre-roll`() {
        assertEquals(400, preRoll(routedEngine(AsrModelSpec.GIGAAM_V3_RU)))
        assertEquals(400, preRoll(routedEngine(null)))
        assertEquals(600, preRoll(routedEngine(AsrModelSpec.PARAKEET_V3_PL_UK)))
        assertEquals(600, preRoll(routedEngine(AsrModelSpec.PARAKEET_V3_FP_PL_UK)))
    }

    @Test @Config(sdk = [34]) fun `the PL and UK engine has no way to send speech to the cloud`() {
        assertNotNull("the online languages do", field(routedEngine(null), "cloudDecode"))
        assertNull(field(routedEngine(AsrModelSpec.PARAKEET_V3_PL_UK), "cloudDecode"))
        assertNull(field(routedEngine(AsrModelSpec.PARAKEET_V3_FP_PL_UK), "cloudDecode"))
    }
}
