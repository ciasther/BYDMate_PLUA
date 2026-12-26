package com.bydmate.app.voice.free

/** What goes on around the driver before the command: "ktoś dzwoni, ścisz muzykę". Never what somebody says or wants. Pure. */
internal object Backdrop {
    private const val MAX = 6
    private val EVENT = Regex(
        "dzwoni|dzwonią|śpi|śpią|usnęł[ao]|usnął|zasnęł[aoy]|zasnęli|zasnął|zasypia|wjeżdżam|wjeżdżamy|wyjeżdżam|wyjeżdżamy|rozmawiam|rozmawiamy|" +
            "дзвонить|дзвонять|спить|сплять|заснул[аои]|заснув|засинає|виїжджаю|виїжджаємо|заїжджаю|заїжджаємо|розмовляю|розмовляємо",
    )
    private val HOLDS = Regex("nie|czy|że|żeby|zanim|aż|wczoraj|potem|не|чи|що|щоб|поки|вчора|потім")

    fun happens(word: String): Boolean = EVENT.matches(word)

    /** "żona dzwoni i prosi, żeby zamknąć okna": what is asked for; null when nobody asks. */
    fun begged(tokens: List<String>): List<String>? {
        val at = tokens.indices.firstOrNull { it > 0 && tokens[it] in BEG }?.takeIf { tokens.take(it).any(EVENT::matches) } ?: return null
        return tokens.drop(at + 1).dropWhile { it in THAT }.takeIf { it.isNotEmpty() }
    }

    private val BEG = setOf("prosi", "proszą", "просить", "просять")
    private val THAT = setOf("żeby", "żebym", "żebyśmy", "aby", "o", "щоб", "щоби", "аби", "я", "ми", "mnie", "мене")

    /** The command alone, from the first word [starts] accepts; null when something else stands before it or [others] speak. */
    fun without(tokens: List<String>, starts: (Int) -> Boolean, others: (Int) -> Boolean): List<String>? {
        val at = tokens.indices.firstOrNull(starts)?.takeIf { it in 1..MAX } ?: return null
        val before = tokens.take(at)
        return if ((0..at).none(others) && before.any(EVENT::matches) && before.none(HOLDS::matches)) tokens.drop(at) else null
    }
}
