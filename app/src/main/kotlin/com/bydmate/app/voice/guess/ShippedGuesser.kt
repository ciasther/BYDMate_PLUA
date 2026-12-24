package com.bydmate.app.voice.guess

import android.util.Log
import com.bydmate.app.diagnostics.Trace
import com.bydmate.app.diagnostics.TraceArea
import com.bydmate.app.voice.VoiceLanguage
import java.io.InputStream

/** [LearnedGuesser] with the weights of the app, read once, when first needed: who asks while they are being read waits.
 *  A missing or damaged file guesses nothing; only the technical journal tells. */
internal class ShippedGuesser(private val open: () -> InputStream? = ::weights) : PhraseGuesser {
    private val learned: PhraseGuesser by lazy {
        runCatching { LearnedGuesser(GuessFile(requireNotNull(open()) { "$RESOURCE is missing" }.use { it.readBytes() })) }
            .onFailure {
                Log.w("PhraseGuesser", "weights not loaded", it)
                Trace.event(TraceArea.VOICE, "guess-file", "error" to it.javaClass.simpleName, "reason" to it.message)
            }
            .getOrDefault(NoGuesses)
    }

    override fun prepare() = learned.prepare()

    override fun guess(text: String, language: VoiceLanguage): List<Guess> = learned.guess(text, language)

    private companion object {
        const val RESOURCE = "voice/guess.bin"

        fun weights(): InputStream? = ShippedGuesser::class.java.classLoader?.getResourceAsStream(RESOURCE)
    }
}
