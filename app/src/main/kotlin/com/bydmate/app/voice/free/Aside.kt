package com.bydmate.app.voice.free

/** Politeness that sounds like a condition or a question about the time. Pure. */
internal object Aside {
    private const val PL_CAN = "(tylko )?(się da|da się|to możliwe|jest to możliwe|to jest możliwe|jest taka możliwość|jest możliwość|możliwe|można|możesz|zdołasz|dasz radę|się uda|uda się|nie problem|nie kłopot|nie sprawi (ci )?(problemu|kłopotu))"
    private const val UK_CAN = "(тільки )?(вийде|можна|можливо|це можливо|це є можливим|є можливість|є така можливість|зможеш|можеш|вдасться|це вдасться|(це )?не проблема|(тобі )?(не важко|неважко|не складно|нескладно))"
    private val BEHIND = Regex(" (((jak|jeśli|jeżeli|o ile) (to )?$PL_CAN)|((як|якщо|коли) (то )?$UK_CAN))( proszę| прошу| будь ласка)?$")
    private val AHEAD = Regex("^((jeśli|jeżeli|o ile|jak(?= to nie)) (to )?$PL_CAN|якщо $UK_CAN) (to |то )?")
    private val UNSURE = Regex("^(ja |я )?(nie wiem|sam nie wiem|sama nie wiem|nie jestem (pewien|pewna)|zastanawiam się|не знаю|не певен|не певна|думаю) (czy|чи) (?=.)")
    private val OR_LEAVE = Regex("(\\S+(?:ć|ти) .+) (?:czy|чи) (?:zostawić|nie ruszać|nie włączać|залишити|не чіпати|не вмикати)")
    private val DUE = Regex("^((no|to|a|już|najwyższy|ну|то|а|вже|уже|саме|найвищий) )*(czas|pora|час|пора) (już |вже |уже )?")

    /** "otwórz okna, jak się da", "якщо можна, закрий вікна": the wish alone. */
    fun without(tokens: List<String>): List<String> {
        val said = tokens.joinToString(" ")
        val wish = said.replace(BEHIND, "").replaceFirst(AHEAD, "").split(' ')
        return if (wish.size < tokens.size && wish.size > 1) wish else tokens
    }

    /** "nie wiem, czy zamknąć okna": what the driver wonders about; null when it is nothing of the kind. */
    fun unsure(tokens: List<String>): List<String>? {
        val said = tokens.joinToString(" ")
        return (UNSURE.find(said)?.let { said.substring(it.range.last + 1) } ?: OR_LEAVE.matchEntire(said)?.groupValues?.get(1))?.split(' ')
    }

    /** "czas zamknąć okna", "час увімкнути клімат": what it is time for; null when it is not. */
    fun due(tokens: List<String>, turns: (String) -> Boolean): List<String>? {
        val said = tokens.joinToString(" ")
        val wish = DUE.find(said)?.let { said.substring(it.range.last + 1).split(' ') } ?: return null
        return wish.takeIf { it.size > 1 && turns(it[0]) }
    }
}
