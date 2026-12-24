package com.bydmate.app.voice.guess

import com.bydmate.app.voice.VoiceLanguage
import kotlin.math.exp
import kotlin.math.sqrt

/** Guesses by the letters of a sentence, with weights learned outside the app. Pure. */
internal class LearnedGuesser(private val file: GuessFile) : PhraseGuesser {

    override fun guess(text: String, language: VoiceLanguage): List<Guess> {
        val found = GuessLetters.buckets(text, file.buckets)
        if (found.isEmpty()) return emptyList()
        val shares = shares(file.scores(found, 1 / sqrt(found.size.toFloat())))
        val numbers = file.numbers(GuessLetters.ownWords(text))
        val guesses = shares.indices.filter { shares[it] >= file.least }.sortedByDescending { shares[it] }
            .mapNotNull { i -> file.phrase(i, language, numbers)?.let { Guess(it, shares[i]) } }.take(MOST)
        return if (guesses.sumOf { it.share.toDouble() } >= file.together) guesses else emptyList()
    }

    private fun shares(scores: FloatArray): FloatArray {
        val top = scores.max()
        val raw = FloatArray(scores.size) { exp(scores[it] - top) }
        val all = raw.sum()
        return FloatArray(raw.size) { raw[it] / all }
    }

    private companion object {
        const val MOST = 3
    }
}
