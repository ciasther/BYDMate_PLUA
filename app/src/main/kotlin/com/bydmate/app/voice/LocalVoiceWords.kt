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

    fun tokens(text: String, language: VoiceLanguage): List<String> {
        val degree = if (language == VoiceLanguage.PL) "stopni" else "градусів"
        val percent = if (language == VoiceLanguage.PL) "procent" else "відсотків"
        val minus = if (language == VoiceLanguage.PL) "minus" else "мінус"
        val prepared = text.replace(Regex("""(?<![\p{L}\p{Nd}])[-−]\s*(?=\d)"""), " $minus ")
            .replace(Regex("°[cC]?"), " $degree ").replace("%", " $percent ")
        return VoiceText.fold(prepared)
            .split(' ').filter(String::isNotBlank)
    }

    fun digits(tokens: List<String>, language: VoiceLanguage): List<String> {
        val numbers = (if (language == VoiceLanguage.PL) pl else uk).mapKeys { VoiceText.fold(it.key) }
        val out = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val n = numbers[tokens[i]]
            val next = tokens.getOrNull(i + 1)?.let(numbers::get)
            if (n != null && n in 20..90 && n % 10 == 0 && next != null && next in 1..9) {
                out.add((n + next).toString())
                i += 2
            } else {
                out.add(n?.toString() ?: tokens[i])
                i++
            }
        }
        return out
    }
}
