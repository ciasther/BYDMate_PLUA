package com.bydmate.app.voice.free

/** "o drugiej w nocy", "за п'ять восьма", "o 7 rano": an hour however it is said. Pure. */
internal object Clock {
    private const val PL_ROOT = "(?:pierwsz|drugi?|trzeci|czwart|piąt|szóst|siódm|ósm|dziewiąt|dziesiąt|[^ ]+nast|dwudziest)"
    private const val PL_AT = "(?:dwudziestej )?${PL_ROOT}ej|północy"
    private const val PL_IS = "(?:dwudziesta )?${PL_ROOT}a"
    private const val UK_ROOT = "(?:перш|друг|трет|четверт|п[^ ]?ят|шост|сьом|восьм|дев[^ ]?ят|десят|[^ ]+надцят|двадцят)"
    private const val UK_AT = "(?:двадцять )?${UK_ROOT}(?:ій|ої|ьої)"
    private const val UK_IS = "(?:двадцять )?${UK_ROOT}(?:а|я|у|ю)"
    private const val HOUR = "(?:$PL_AT|$PL_IS|(?:dwudziestą )?${PL_ROOT}ą|$UK_AT|$UK_IS)"
    private const val MINUTES = "(?:pięć|dziesięć|piętnaście|kwadrans|dwadzieścia(?: pięć)?|trzydzieści(?: pięć)?|czterdzieści(?: pięć)?|pięćdziesiąt(?: pięć)?|" +
        "п[^ ]?ять|десять|п[^ ]?ятнадцять|чверть|двадцять(?: п[^ ]?ять)?|тридцять(?: п[^ ]?ять)?|сорок(?: п[^ ]?ять)?|п[^ ]?ятдесят(?: п[^ ]?ять)?|\\d\\d?)"
    private const val DIGITS = "(?:[01]?\\d|2[0-4])(?:[:. ]\\d\\d)?"
    private const val DAY = "(?:rano|rana|wieczorem|w nocy|po południu|przed południem|nad ranem|w południe|ранку|вранці|зранку|вечора|ввечері|увечері|дня|ночі|вночі|уночі|пополудні|після обіду)"
    private const val ABOUT = "(?:(?:o|do|około|koło|przed|po|punkt|równo|dokładnie|gdzieś|о|об|до|близько|коло|біля|після|перед|рівно|десь) )+"
    private val SAID = Regex(
        "(?:$ABOUT(?:godzin[^ ]* |годин[^ ]* )?$HOUR(?: $MINUTES)?(?! (?:stron|сторон|pios|utw|пісн))|" +
            "$ABOUT(?:(?:godzin[^ ]*|годин[^ ]*) $DIGITS|$DIGITS(?= $DAY)|\\d\\d?[:. ]\\d\\d)|" +
            "(?:$ABOUT)?(?:(?:za|за|без) $MINUTES $HOUR|$MINUTES (?:po|по|після) $HOUR|(?:wpół|w pół|пів|половин[^ ]*|чверть) (?:do|на|до|по) $HOUR)|опівночі|опівдні|ополудні)(?: $DAY)*(?= |$)",
    )
    private val BARE = Regex("(?:o|о|об) (?:[01]?\\d|2[0-4])$")

    /** The hour that starts at the word [i]; null when none does. */
    fun at(words: List<String>, i: Int): IntRange? =
        SAID.matchAt(words.drop(i).joinToString(" "), 0)?.let { i..i + it.value.count { c -> c == ' ' } }

    /** "włącz klimę o 7", unlike "głośniej o 5"; the caller knows which. */
    fun bare(words: List<String>, i: Int): IntRange? = (i..i + 1).takeIf { BARE.matches(words.drop(i).take(2).joinToString(" ")) }
}
