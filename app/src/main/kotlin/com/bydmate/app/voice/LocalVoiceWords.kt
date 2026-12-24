package com.bydmate.app.voice

internal object LocalVoiceWords {
    private fun words(s: String, start: Int, step: Int = 1): Map<String, Int> =
        s.split(' ').mapIndexed { i, word -> word to (start + i * step) }.toMap()

    private val pl = words("zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć", 0) +
        words("dziesięć jedenaście dwanaście trzynaście czternaście piętnaście", 10) +
        words("szesnaście siedemnaście osiemnaście dziewiętnaście", 16) +
        words("dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt", 20, 10) +
        mapOf("sto" to 100, "jedna" to 1, "dwie" to 2)
    private val uk = words("нуль один два три чотири п'ять шість сім вісім дев'ять", 0) +
        words("десять одинадцять дванадцять тринадцять чотирнадцять п'ятнадцять шістнадцять сімнадцять вісімнадцять дев'ятнадцять", 10) +
        words("двадцять тридцять сорок п'ятдесят шістдесят сімдесят вісімдесят дев'яносто", 20, 10) +
        mapOf("сто" to 100, "одна" to 1, "дві" to 2)

    private val plNumbers = pl.mapKeys { (word) -> VoiceText.fold(word) }
    private val ukNumbers = uk.mapKeys { (word) -> VoiceText.fold(word) }
    private val NEGATIVE = Regex("""[-−]\s*(?=\d)""")
    private val DEGREE_SIGN = Regex("°[cC]?")

    fun tokens(text: String, language: VoiceLanguage): List<String> {
        val degree = if (language == VoiceLanguage.PL) "stopni" else "градусів"
        val percent = if (language == VoiceLanguage.PL) "procent" else "відсотків"
        val minus = if (language == VoiceLanguage.PL) "minus" else "мінус"
        val prepared = text.replace(NEGATIVE, " $minus ")
            .replace(DEGREE_SIGN, " $degree ").replace("%", " $percent ")
        val folded = VoiceText.fold(prepared)
        // The recognizer writes Ukrainian speech with Russian spelling: letters Ukrainian lacks fold to its own.
        return (if (language == VoiceLanguage.UK) folded.replace('ы', 'и').replace('э', 'е').replace("ъ", "") else folded)
            .split(' ').filter(String::isNotBlank)
    }

    fun digits(tokens: List<String>, language: VoiceLanguage): List<String> {
        val numbers = if (language == VoiceLanguage.PL) plNumbers else ukNumbers
        val out = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val n = numbers[tokens[i]]
            val next = tokens.getOrNull(i + 1)?.let(numbers::get)
            val tens = n?.takeIf { it in 20..90 && it % 10 == 0 }
            val unit = next?.takeIf { it in 1..9 }
            if (tens != null && unit != null) {
                out.add((tens + unit).toString())
                i += 2
            } else {
                out.add(n?.toString() ?: tokens[i])
                i++
            }
        }
        return out
    }
}
