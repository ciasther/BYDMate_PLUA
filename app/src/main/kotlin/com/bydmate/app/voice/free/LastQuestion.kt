package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** "jedziemy do Krakowa, ile mam zasięgu": what is asked of the car behind something only told. Pure. */
internal class LastQuestion(private val reader: WordReader, private val putOff: PutOff, private val judged: (List<String>) -> Understanding) {

    /** The answer to what stands behind the last pause, with what "trochę ciszej" ahead of it does; null when it is no question, or something is ordered or
     *  asked before it. */
    fun behind(told: List<String>, paused: Set<String>, read: (List<String>) -> Understanding): Understanding? {
        val at = told.indexOfLast { it in paused }.takeIf { it > 0 && told[it] !in WISHED } ?: return null
        val question = judged(told.drop(at)).takeIf { it is Understanding.Run && it.result is ParseResult.Ask } ?: return null
        val ahead = told.take(at)
        if ((HEARS.matches(told[at - 1]) && told[at] in WHAT) || !tells(ahead)) return null
        if (feels(ahead)) return question
        val wish = read(ahead)
        if (!does(ahead, wish) && wish != Exit.unsupported("later")) return question
        return if (due(told.drop(at))) null else Several.join(listOf(wish, question))
    }

    /** "zamknij okna i jaka jest temperatura na zewnątrz", "скільки проїхав за місяць і увімкни радіо": the time or the place belongs to the
     *  question; "trochę ciszej, a potem zamknij mapy": one after the other. [read] makes sense of the command; null when either side is nothing. */
    fun beside(told: List<String>, paused: Set<String>, read: (List<String>) -> Understanding): Understanding? {
        if (putOff.of(told, paused) == null) return null
        return (1 until told.lastIndex).filter { told[it] in AND }.firstNotNullOfOrNull { i ->
            val next = told[i + 1] in NEXT && told.take(i).let { !feels(it) && does(it, judged(it)) }
            val sides = listOf(told.take(i), told.drop(if (next) i + 2 else i + 1))
            val answers = sides.map { side -> if (asks(side) && !due(side)) judged(side).takeIf(Exit::answers) else null }
            if (!next && answers.all { it == null }) return@firstNotNullOfOrNull null
            Several.join(sides.zip(answers) { side, answer -> answer ?: read(side) })?.let { if (next && Exit.result(it)?.let(Caution::risky) == true) Exit.asked(it) else it }
        }
    }

    /** "zamknij okna, jak dojedziemy", "... dopiero kiedy dojedziemy" tells when to do it. */
    private fun due(said: List<String>): Boolean = WHEN.containsMatchIn(said.joinToString(" "))

    private fun asks(said: List<String>): Boolean = "is.q" in reader.read(reader.words(said))[0]

    /** "mam mało prądu" only tells, "stan baterii" asks. */
    private fun tells(ahead: List<String>): Boolean =
        !putOff.orders(ahead) && (feels(ahead) || !Exit.answers(judged(ahead)))

    private fun feels(said: List<String>): Boolean = reader.read(reader.words(said)).any { it.any("sym.") || it.any(COLD) }

    /** "muszę zamknąć okna", unlike "zimno", "jedziemy do Krakowa" and "ładna piosenka" */
    private fun does(said: List<String>, wish: Understanding): Boolean =
        (wish is Understanding.Run || reader.read(reader.words(said)).any { it.any("act.") }) && wish.acts() && !Exit.goal(wish)

    private companion object {
        val COLD = setOf("st.cold", "st.hot")
        val WHEN = Regex("(?:^| )(?:jak|gdy|kiedy|як|коли) (?!daleko|długo|dużo|далеко|довго|багато)")
        val NEXT = setOf("potem", "потім")
        val AND = setOf("i", "oraz", "a", "і", "й", "та", "а")

        /** "ledwo słyszę, co oni śpiewają" asks nothing: it cannot be heard. */
        val HEARS = Regex("słysz(?:ę|ymy|eć)|słychać|usłysz(?:ę|eć)|rozumiem|zrozumieć|rozbiorę|widzę|widać|чую|чуємо|чути|чутно|почути|розумію|зрозуміти|розберу|розібрати|бачу|видно")
        /** "мама каже, щоб я закрив вікна" */
        val WISHED = setOf("щоб", "щоби", "żeby", "żebym", "żebyśmy")
        val WHAT = setOf("co", "kto", "що", "шо", "хто")
    }
}
