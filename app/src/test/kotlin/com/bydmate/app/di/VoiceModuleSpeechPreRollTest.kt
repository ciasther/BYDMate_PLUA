package com.bydmate.app.di

import android.content.Context
import com.bydmate.app.voice.AsrLoadGuard
import com.bydmate.app.voice.AsrModelSpec
import com.bydmate.app.voice.AsrModels
import com.bydmate.app.voice.ContinuousAsr
import com.bydmate.app.voice.GigaAmModelManager
import com.bydmate.app.voice.online.OpenRouterSttClient
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class VoiceModuleSpeechPreRollTest {
    private fun configuredDuration(): Int {
        val engine = VoiceModule.provideContinuousAsr(mockk<GigaAmModelManager>(), mockk<AsrLoadGuard>())
        return engine.javaClass.getDeclaredField("preRollMs").apply { isAccessible = true }.getInt(engine)
    }

    private fun preRoll(engine: Any): Int =
        engine.javaClass.getDeclaredField("preRollMs").apply { isAccessible = true }.getInt(engine)

    /** The engine the language router builds for [spec] (null: the shared cloud engine). */
    private fun routedEngine(spec: AsrModelSpec?): Any {
        val models = mockk<AsrModels>()
        every { models.manager(any()) } returns mockk<GigaAmModelManager>()
        every { models.vadManager() } returns mockk<GigaAmModelManager>()
        val ctx = mockk<Context>(relaxed = true)
        val routed = VoiceModule.provideContinuousAsr(ctx, models, mockk<AsrLoadGuard>(), mockk<OpenRouterSttClient>())
        val field = routed.javaClass.getDeclaredField("engineFor").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        return (field.get(routed) as (AsrModelSpec?) -> ContinuousAsr)(spec)
    }

    @Test @Config(sdk = [29, 31, 34]) fun `every Android version gets the fixed 400 ms pre-roll`() {
        assertEquals(400, configuredDuration())
    }

    @Test @Config(sdk = [29, 31, 34]) fun `the routed engines of every Android version get the 400 ms pre-roll too`() {
        assertEquals(400, preRoll(routedEngine(AsrModelSpec.GIGAAM_V3_RU)))
        assertEquals(400, preRoll(routedEngine(null)))
    }
}
