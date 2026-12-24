package com.bydmate.app.ui.dashboard

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VoiceLanguage

/** The phrases offered on the dashboard card: what the car's state asks for first, then the driver's own, then fixed ones. */
internal object TalkSuggestions {
    const val COUNT = 3
    private const val COLD_BELOW_C = 5
    private const val LOW_SOC = 25

    private class Phrases(val closeWindows: String, val heatWheel: String, val range: String, val fixed: List<String>)

    private val PL = Phrases("zamknij okna", "podgrzej kierownicę", "ile przejadę", listOf("zimno mi", "puść muzykę", "ile przejadę"))
    private val UK = Phrases("закрий вікна", "підігрій кермо", "скільки проїду", listOf("холодно", "пусти музику", "скільки проїду"))

    /** Empty for a language without local commands. [own]: a phrase with a name the driver gave. */
    fun of(language: VoiceLanguage, data: DiParsData?, own: String? = null): List<String> {
        val phrases = when (language) {
            VoiceLanguage.PL -> PL
            VoiceLanguage.UK -> UK
            else -> return emptyList()
        }
        val windowOpen = data != null &&
            listOf(data.windowFL, data.windowFR, data.windowRL, data.windowRR).any { (it ?: 0) > 0 }
        val fitting = listOfNotNull(
            phrases.closeWindows.takeIf { windowOpen },
            phrases.heatWheel.takeIf { data?.exteriorTemp?.let { it <= COLD_BELOW_C } == true },
            phrases.range.takeIf { data?.soc?.let { it <= LOW_SOC } == true },
        )
        return (fitting + listOfNotNull(own) + phrases.fixed).distinct().take(COUNT)
    }
}
