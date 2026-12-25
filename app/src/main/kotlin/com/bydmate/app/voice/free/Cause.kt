package com.bydmate.app.voice.free

private const val WEATHER_NOW = "upał|mróz|deszcz|śnieg|burza|mgła|ulewa|wichura|grad|korek|korki|hałas|kurz|smród|dym|wiatr|słońce|zaspy|lód|gołoledź|błoto|skwar|żar|ukrop|" +
    "спека|мороз|дощ|сніг|злива|гроза|туман|вітер|град|затор|шум|гамір|пил|сморід|дим|сонце|ожеледь|ожеледиця|лід|багно|грязюка|задуха"
internal const val WEATHER = "$WEATHER_NOW|upale|mrozie|deszczu|śniegu|burzy|mgle|ulewie|wietrze|słońcu|korku|hałasie|kurzu|smrodzie|gorącu|zimnie|pogodę|pogodzie|" +
    "спеку|спеці|спеки|морозі|морозу|дощі|дощу|снігу|зливу|зливі|тумані|туману|вітрі|вітру|заторі|шумі|погоду|погоді"

/** "na dworze pada", "z powodu deszczu": why the driver wants something now, though it starts like a time or a place. Pure. */
internal object Cause {
    /** "na dworze pada", "w tunelu śmierdzi", "na drodze ślisko": what it is like there, so why, not when. */
    private val STATE = Regex(
        "(?:pogoda|погода|nic|nie|widać|słychać|czuć|padać|" +
            "minus|gorąco|ślisko|mokro|sucho|cicho|ciepło|chłodno|ładnie|brzydko|szaro|" +
            "нічого|не|мінус|видно|чути|" +
            "слизько|жарко|парко|мокро|сухо|тихо|тепло|гаряче)",
    )
    private val SO = Regex("\\S{2,}(?:(?<!ok)no|(?<!вік|кі)но)")
    private val HAPPENS = Regex(
        "(?:jest|są|robi|zrobiło|zaczyna|zaczęło|wieje|(?:śmier|\\S*cho|sie|wi|nu|swę|prowa|szko|bu)dzi|" +
            "jestem|jesteśmy|dmucha|kapie|świeci|razi|boli|bolą|marzną|marznie|pada|leje|" +
            "є|ллє|йде|іде|стало|починає|почало|дме|дує|віє)",
    )
    private val DOES = Regex(
        "(?:\\S+(?:eje|uje|ują|ieją)|\\S*(?<!zdro)wia|\\S+(?:дить|лить|пить|ає|ує|іє|ється)|" +
            "\\S{2,}(?:(?<!дзерк)ало|іло|нуло|łem|łam|liśmy|łyśmy|ився|илась|илася|илися))",
    )
    private val SKY = Regex(WEATHER_NOW)

    fun weather(word: String): Boolean = SKY.matches(word)

    private val INTO = setOf("w", "we", "na", "przez", "pod", "o", "у", "в", "на", "через", "під")

    /** "zatrzymaniu się" names an event, "robi się" and "w aucie się nagrzało" tell something. */
    private val NAMED = Regex("\\S+(?:ni|ci)(?:u|a|em|e)")
    private val DID = Regex("\\S+(?:ło|ła)")

    /** Why, not when. */
    private val GIVEN = Regex(
        "(?:z powodu|ze względu na|z uwagi na|przez wzgląd na|з огляду на|заради|з причини) (?!drog)\\S+(?: \\S+)?|(?:przez|через) (?:(?:tak\\S+|ten|tę|ta|to|так\\S+|цей|цю|це) )?(?:$WEATHER)",
    )
    private val FOR = Regex("(?:dla|для) (?:dziecka|dzieci|małego|małej|malucha|maluchów|bezpieczeństwa|zdrowia|дитини|дітей|малого|малої|малечі|безпеки|здоров[^ ]?я)")

    /** "przez to słońce ...", "po ulewach droga to breja" */
    private val BECAUSE = Regex("(?:przez (?:to|ten|tę|tą|te)|через (?:це|цей|цю|ці)) .*|.* (?:to|це) \\S.*")

    /** The words [said] tell what it is like; an [event] ("w razie ...", "po zatrzymaniu się ...") does so only with a verb. */
    fun tells(said: List<String>, event: Boolean): Boolean {
        val named = event || (said.getOrNull(2) == "się" && NAMED.matches(said[1]) && !did(said, 2))
        return BECAUSE.matches(said.joinToString(" ")) || (2 until said.size).any { i ->
            val ended = !Phrases.hangs(said, i)
            HAPPENS.matches(said[i]) || (ended && DOES.matches(said[i])) || did(said, i) || (!named && (STATE.matches(said[i]) || (ended && SO.matches(said[i])) || (SKY.matches(said[i]) && said[i - 1] !in INTO)))
        }
    }

    private fun did(said: List<String>, i: Int): Boolean =
        said[i] == "się" && (!NAMED.matches(said[i - 1]) || said.getOrNull(i + 1)?.let(DID::matches) == true)

    /** The words [said] only name the reason; [first]: nothing stands ahead of them. */
    fun names(said: String, first: Boolean): Boolean = GIVEN.matches(said) || (first && FOR.matches(said))
}
