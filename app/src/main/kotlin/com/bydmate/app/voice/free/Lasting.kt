package com.bydmate.app.voice.free

/** For how long, which nothing in the car can keep: "podgrzej fotel na 5 minut" is no fifth level. Pure. */
internal class Lasting(private val lexicon: Lexicon, private val reader: WordReader) {

    /** The command without the time it should last, or null when none is said or no whole command is left. */
    fun without(tokens: List<String>): List<String>? {
        val said = tokens.joinToString(" ")
        val time = TIME.find(said) ?: return null
        val rest = said.removeRange(time.range).trim().split(' ')
        val words = reader.words(rest)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        return rest.takeIf { s.words.indices.any { i -> s.commands(i, lexicon.pack) } }
    }

    private companion object {
        private const val LONG = "minut[aęy]?|minutk[ięa]|minutek|godzin[aęy]?|godzink[ęi]|sekund[ęay]?|хвилин[уиа]?|хвилинок|хвилинк[иу]|годин[уиа]?|годинк[уи]|секунд[уиа]?"
        private const val MANY = "\\d+|[^ ]*(?:dzieścia|dzieści|naście|dziesiąt|дцять|десят|надцять)|jedną|dwie|trzy|cztery|pięć|sześć|siedem|osiem|dziewięć|dziesięć|sto|parę|kilka|pół|" +
            "одну|дві|три|чотири|п ?ять|шість|сім|вісім|дев ?ять|десять|сорок|кілька|пару|пів"
        val TIME = Regex("(?:^| )(?:na|przez|на|протягом|упродовж) (?:(?:jakieś|około|якихось|десь|приблизно) )?(?:(?:$MANY) ){1,3}(?:$LONG)(?= |$)")
    }
}
