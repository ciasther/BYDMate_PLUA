package com.bydmate.app.voice.session

import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.DispatchResult
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.remote.diParsData
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceOverlayText
import com.bydmate.app.voice.VoiceUiState
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Warmer" of the languages other than Polish and Ukrainian. */
class CommandRunnerTest {
    private val sent = mutableListOf<String>()

    private suspend fun warmer(acTemp: Int?, spoken: VoiceLanguage): TurnHost {
        val host = mockk<TurnHost>(relaxed = true) { every { language } returns spoken }
        val gate = mockk<VoiceGate>(relaxed = true) { every { vehicleSnapshot() } returns diParsData(speed = 0, acTemp = acTemp) }
        val dispatcher = mockk<ActionDispatcher> {
            coEvery { dispatch(any<ActionDef>(), any()) } answers { sent += firstArg<ActionDef>().command; DispatchResult(true) }
        }
        val tools = CommandTools(mockk(relaxed = true), gate, dispatcher, mockk(), { mockk() }, mockk())
        CommandRunner(host, tools, mockk(relaxed = true)) { }.run(ParseResult.RelativeTemp(1), Said("warmer", 0L))
        return host
    }

    @Test fun `a setpoint of 0 or outside the scale is unknown, said so and nothing is sent`() = runTest {
        for (language in listOf(VoiceLanguage.RU, VoiceLanguage.EN)) {
            for (acTemp in listOf(null, 0, 15, 34)) {
                val host = warmer(acTemp, language)

                verify(exactly = 1) { host.show(VoiceUiState.Blocked(VoiceOverlayText.tempUnknown(language))) }
                assertEquals("$language $acTemp", emptyList<String>(), sent)
            }
        }
    }

    @Test fun `both ends of the scale are real setpoints`() = runTest {
        for (acTemp in listOf(16, 33)) warmer(acTemp, VoiceLanguage.EN)

        assertEquals(listOf("设置温度17", "设置温度33"), sent)
    }
}
