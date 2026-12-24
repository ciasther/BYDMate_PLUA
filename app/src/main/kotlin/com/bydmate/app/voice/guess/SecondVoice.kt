package com.bydmate.app.voice.guess

import com.bydmate.app.voice.CommandSpeech
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceLanguage

/** The guesser's objection to what the rules made of free words: when it is all but certain of something else, the
 *  driver decides between the two. Only for one plain thing in the car or the sound, without a number of the driver's. */
internal class SecondVoice(private val maker: OfferMaker) {

    /** What the rules understood, then what the guesser did; null when it has nothing against [result]. */
    fun objection(text: String, result: ParseResult, language: VoiceLanguage): List<Offer>? {
        val mine = kind(result) ?: return null
        val numbered = VoiceLangPack.of(language)?.words(text).orEmpty().any { it.any(Char::isDigit) }
        if (numbered) return null
        val other = maker.offers(text, language).firstOrNull()?.takeIf { it.share >= CERTAIN && kind(it.result) != mine } ?: return null
        val label = CommandSpeech.offer(result, language)?.takeIf { it != other.label } ?: return null
        // The words of the driver are no phrase to remember: the rules understand them already.
        return listOf(Offer(label, text, result, share = 0f, learnable = false), other)
    }

    /** What is done, whatever the strength or the mode of it: "podgrzej fotel na maksa" is no other wish than "podgrzej fotel".
     *  Null for what gets no second voice. */
    private fun kind(result: ParseResult): Any? = when (result) {
        is ParseResult.Command -> result.commands.singleOrNull()?.takeIf { !URGENT.matches(it) }?.replace(LEVEL, "")?.replace(PART_OPEN, "%")?.replace(MASSAGE_MODE, "")
        is ParseResult.Step -> result.target to (result.delta > 0)
        is ParseResult.RelativeTemp -> result.sign > 0
        // An exact volume was named by the driver.
        is ParseResult.Volume -> result.payload.takeIf { !it.first().isDigit() }?.let { "volume " + it.trimEnd { c -> c.isDigit() } }
        is ParseResult.Media, is ParseResult.AppAction -> result
        else -> null
    }

    private companion object {
        const val CERTAIN = 0.9f
        val LEVEL = Regex("(\\d+档|(?<=温度|风量)\\d+|-?\\d+度)$")
        val MASSAGE_MODE = Regex("(?<=按摩)(?!关闭).+$")

        /** Done at once, for a question costs more than a mistake: clear glass, hazard lights, everything closed.
         *  Low beam and fog lights are not the app's to switch, so they get no second voice anyway. */
        val URGENT = Regex("吹前挡|除霜|吹脚除霜|后视镜加热|双闪打开|(主驾|副驾|后左|后右|车窗|前排车窗|后排车窗|天窗|遮阳帘)(关闭|打开0)")
        val PART_OPEN = Regex("(打开[1-9]\\d?|半开)$")
    }
}
