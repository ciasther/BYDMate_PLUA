package com.bydmate.app.voice

/** What a local PL/UK refusal speaks: the short phrase, or with the once-per-ten-minutes hint after it. */
internal fun notUnderstoodSpoken(language: VoiceLanguage): Set<String> =
    setOf(language.notUnderstood, "${language.notUnderstood}. ${VoiceRefusalText.hint(language)}")
