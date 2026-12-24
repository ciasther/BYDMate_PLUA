package com.bydmate.app.voice

import com.bydmate.app.voice.run.LocalTexts

/** What a local PL/UK refusal speaks: "say it differently", or the short phrase with the once-per-ten-minutes hint after it. */
internal fun notUnderstoodSpoken(language: VoiceLanguage): Set<String> =
    setOf(LocalTexts.sayAgain(language), "${language.notUnderstood}. ${VoiceRefusalText.hint(language)}")
