package com.bydmate.app.voice.guess

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceContext
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceText
import com.bydmate.app.voice.free.NameMatch
import com.bydmate.app.voice.free.Spelling
import com.bydmate.app.voice.session.Reply
import com.bydmate.app.voice.session.Resolution

/** Reads the driver's reply to a list of offers. Pure. */
internal object OfferAnswers {
    private const val SHORT_WORD = 2
    private val NONE = folded("nic", "żadne", "żadna", "żaden", "żadnego", "żadnej", "нічого", "жодне", "жодна", "жоден", "жодного", "жодної")
    private val OF_THEM = folded("z", "tego", "tych", "nich", "з", "із", "цього", "цих", "них")

    /** The offer [text] names, in part or in full, or counts ("drugie", "ostatnie"); null when none or several. */
    fun chosen(text: String, asked: PendingKind.Offers): Offer? = named(text, asked) ?: counted(text, asked)

    /** "Nic z tego", „жодне з них". */
    fun refused(text: String): Boolean {
        val words = VoiceText.fold(text).split(' ').filter(String::isNotBlank)
        return words.any { it in NONE } && words.all { it in NONE || it in OF_THEM }
    }

    /** A full command that comes to the same as one of the offers is the choice of it. */
    fun sameAs(res: Resolution, asked: PendingKind.Offers): Reply.Offered? {
        val wanted = (res as? Resolution.Do)?.result ?: ((res as? Resolution.Ask)?.kind as? PendingKind.Suggest)?.result
        return asked.offers.find { it.result == wanted }?.let { Reply.Offered(asked, it) }
    }

    /** Every word of the reply is in the name of one offer: one that is not makes it another request. */
    private fun named(text: String, asked: PendingKind.Offers): Offer? {
        val pack = VoiceLangPack.of(asked.language) ?: return null
        val match = NameMatch(pack)
        fun words(of: String) = pack.words(of).filter { it.length > SHORT_WORD || it.any(Char::isDigit) }.map { Spelling.folded(it, pack) }
        val said = words(text)
        if (said.isEmpty() || pack.words(text).any { it in pack.negations }) return null
        return asked.offers.filter { offer ->
            val own = words(offer.label)
            said.all { s -> own.any { match.alike(it, s) } }
        }.singleOrNull()
    }

    private fun counted(text: String, asked: PendingKind.Offers): Offer? {
        val places = asked.offers.map { ChoiceOption(emptyList(), listOf(it.phrase)) }
        val place = VoiceContext.answerChoice(text, places, asked.language)
        return asked.offers.getOrNull(places.indexOfFirst { it === place })
    }

    private fun folded(vararg words: String): Set<String> = words.map(VoiceText::fold).toSet()
}
