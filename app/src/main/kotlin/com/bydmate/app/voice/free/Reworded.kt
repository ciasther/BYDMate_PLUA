package com.bydmate.app.voice.free

/** Short sayings put the way the readers know them: "nadal zimno" is "za zimno". Pure. */
internal object Reworded {
    private const val PL_FELT = "(?:jest |mi |tu |nam )*(zimno|gorąco|ciepło|cicho|głośno)(?: mi| tu| nam| jest)*"
    private const val UK_FELT = "(?:мені |тут |нам )*(холодно|жарко|гаряче|тепло|тихо|голосно|гучно)(?: мені| тут| нам)*"
    private const val PL_STILL = "(?:a |ale |no )?(?:nadal|dalej|wciąż|ciągle|cały czas)"
    private const val UK_STILL = "(?:а |але |ну )?(?:і )?(?:все ще|усе ще|досі|далі|все одно|усе одно|постійно)"

    private const val PL_GAP = "(?:(?:je|ją|go|mi|tylko|małą|niewielką|lekko|trochę|troszkę|ciut|odrobinę) )*(?:szpar[aęk]\\S*|szczelin\\S*|uchylon\\S*|otwart\\S*|niedomknięt\\S*)(?: proszę)?"
    private const val UK_GAP = "(?:(?:їх|його|її|мені|тільки|маленьку|невелику|злегка|трохи|трошки|ледь) )*(?:щілин\\S*|шпарин\\S*|шпарк\\S*|прочинен\\S*|відкрит\\S*|відчинен\\S*|привідкрит\\S*)(?: прошу| будь ласка)?"

    private const val GLASS = "(?:ok[ni]|szyb|dach|luk|rolet|вік[но]|скл|шиб|люк|дах|штор)\\S*"

    /** One thing, or several joined; "a dach" starts another. */
    private const val ONE = "(?!(?:\\S+ )*$GLASS (?:\\S+ )*$GLASS )(?:(?! (?:a|ale|i|oraz|а|але|і|й|та) )[^,])+?"
    private const val BOTH = "(?:(?! (?:a|ale|а|але) ).)+?"

    /** Only windows and the roof have a gap to leave. */
    private const val PL_GLASS = "(?=.*(?:ok[ni]|szyb|dach|luk))(?!.*(?:bagaż|klap|drzwi|auto|samoch|mask|kuf|bagol))"
    private const val UK_GLASS = "(?=.*(?:вік[но]|скл|шиб|люк|дах))(?!.*(?:багаж|капот|двер|авто|машин|ляд|кришк))"

    private val WAYS: List<Pair<Regex, String>> = listOf(
        "$PL_STILL $PL_FELT" to "za $1",
        "$UK_STILL $UK_FELT" to "занадто $1",
        "$PL_STILL (?:mi |tu )?(?:wieje|dmucha)" to "za mocno wieje",
        "$UK_STILL (?:мені |тут )?(?:дме|дує)" to "занадто сильно дме",
        "nie (?:aż )?tak $PL_FELT(?: proszę)?" to "za $1",
        "не (?:аж )?так $UK_FELT(?: прошу| будь ласка)?" to "занадто $1",
        "nie (?:aż )?tak (?:mocno|silnie)(?: proszę)?" to "za mocno",
        "не (?:аж )?так сильно(?: прошу| будь ласка)?" to "занадто сильно",
        "nie chce (?:mi|nam) się (?:już )?słuchać (.+)" to "nie puszczaj już $1",
        "(?:już nie grzej|nie grzej (?:już|więcej))" to "wyłącz podgrzewanie",
        "uruhom ((?!tryb)\\S+)" to "uruchom $1",
        "o wiele (\\S+)" to "dużo $1",
        "już nie (\\S+)" to "nie $1 już",
        "вже не (\\S+)" to "не $1 більше",
        "у?вімкнеш (?!.* чи )(.+)" to "увімкни $1",
        "(?:zamknij|zasuń|przymknij|domknij) $PL_GLASS($ONE(?= zostaw|, ?zostaw| (?:ale|tylko|i|a|lecz) zostaw)|$BOTH(?=,? ale )),? ?(?:(?:ale|tylko|i|a|lecz) )*zostaw(?:cie)? $PL_GAP" to "uchyl $1",
        "(?:закрий|зачини|засунь|прикрий) $UK_GLASS($ONE(?= залиш|, ?залиш| (?:але|тільки|лише|і|й|та|а) залиш)|$BOTH(?=,? але )),? ?(?:(?:але|тільки|лише|і|й|та|а) )*залиш(?:те)? $UK_GAP" to "прочини $1",
        "((?:\\S+ )+?\\S+),? (?:tak )?(?:jak (?:zwykle|zawsze|wczoraj|ostatnio|(?:cię )?prosił[ae]m|(?:ci )?mówił[ae]m|najszerzej)|як (?:завжди|зазвичай|(?:я )?(?:тебе )?проси(?:в|ла)|(?:я )?(?:тобі )?каза(?:в|ла)|вчора|учора|найширше))" to "$1",
        "не (\\S+) більше (?!.*(?:\\d|ніж|за ))(.+)" to "більше не $1 $2",
        "(.+ (?:a|ale) .+ nie) (?:trzeba|musisz|potrzeba)" to "$1",
        "(.+ (?:а|але) .+) не (?:треба|потрібно|варто)" to "$1 ні",
        "(?:zrób|zróbcie) (?:coś,? |tak,? )?(?:żeby|aby) (?:mi |te )?(?:(?:szyby|okna) nie \\S*parow\\S+|nie \\S*parow\\S+ (?:mi )?(?:szyby|okna))" to "szyby mi parują",
        "(?:зроби|зробіть) (?:щось,? |так,? )?щоб (?:(?:вікна|шибки|скло) не \\S*(?:пітн|пот)і\\S+|не \\S*(?:пітн|пот)і\\S+ (?:вікна|шибки|скло))" to "вікна запітніли",
        "(na szyb[ęy]|na nogi|na twarz|на скло|на ноги|на обличчя),? ((?:włącz|daj|puść|ustaw|увімкни|дай|постав) (?:nawiew|nadmuch|обдув))" to "$2 $1",
        "(?:po co|na co|навіщо|нащо) (?:ta|ten|to|te|та|той|цей|ця|це|ті|ці) (\\S+),? (wyłącz|zgaś|вимкни|погаси) (?:ją|go|to|je|його|її|це|їх)" to "$2 $1",
        "(?:мені )?не подобається (?:мені )?(?:ця|та) (?:пісня|музика),? давай наступну" to "наступна пісня",
        "покажи (?:мені |нам )?батарею" to "який заряд батареї",
        "вікна (?:мені|нам) (.+)" to "вікна $1",
    ).map { (from, to) -> Regex(from) to to }

    /** "zgaś światło, jednak zostaw", "albo zostaw jak jest" */
    private val KEEP = Regex(
        "(\\S+ \\S.*?)[, ]+(?:(?:jednak|albo|chociaż|ale|no|nie|lepiej|все|ж|таки|або|хоча|але|ні|краще|a|а),? )+" +
            "(?:zostaw|zostawmy|zostawcie|niech zostanie|niech będzie|залиш|залишмо|хай залишиться|хай буде)(?: to| go| ją| je| це| його| її| їх)?(?: tak| jak jest| tak jak jest| так| як є| так як є)?",
    )

    private val AS_IS = Regex("(?!.* (?:a|ale|i|а|але|і|та) \\S+ (?:zostaw|niech|залиш|хай) )(\\S+ \\S.*?)[, ]+(?:zostaw|niech zostanie|niech będzie|залиш|хай буде)(?: to| go| ją| це| його| її)? (?:tak )?(?:jak jest|як є)")

    /** "ale nie teraz", "але трохи згодом" */
    private val PUT_OFF = Regex(
        "(\\S+ \\S.*?)[, ]+(?:(?:(?:ale|tylko|jeszcze|но|але|тільки|ще) )+(?:trochę |chwilę |трохи )?(?:później|potem|za chwilę|za moment|пізніше|потім|згодом|за хвилину|за хвильку)|" +
            "(?:(?:ale|tylko|jeszcze|але|тільки|лише|ще) )*(?:nie teraz|не зараз|не тепер))",
    )
    private val THEN = Regex("(?<=\\S),? (?:po czym|після чого) (?=\\S)")
    /** "wyłącz światła, za jasno" is no "za godzinę". */
    private val BRIGHT = Regex("(świat(?:ło|ła)[^,]*,) za (?=jasno)")
    private val HALF = Regex("(\\d+)[.,]5(?!\\d)")
    private val HOLD = Regex("(?:nie|не) (?:przerywaj|urywaj|переривай|перебивай|обривай|уривай)(?: .*)?")
    private val ABOUT = Regex("(?:jak|dlaczego|czemu|kiedy|як|чому|коли) (?:to )?(?:(?:się )?\\S+ się|(?:się )\\S+|\\S+ться) .*")
    private val STRONG = setOf("za mocno", "занадто сильно")

    /** "dzień dobry, pogłośnij muzykę" without the greeting. */
    fun greeted(text: String): String = text.replaceFirst(GREETING, "")

    /** "nie teraz, otwórz bagażnik": nobody can tell what is not wanted now; the wish alone, null when it is nothing like that. */
    fun hesitant(text: String): String? = NOT_NOW.find(text)?.let { text.substring(it.range.last + 1) }

    private val NOT_NOW = Regex(
        "^\\s*(?:(?:ale|no|jeszcze|але|ну|ще) )*(?:nie teraz|jeszcze nie|nie w tej chwili|nie w tym momencie|не зараз|не тепер|ще ні|ще не|не в цю (?:хвилину|мить)|не в цей момент)\\s*[,.!;:]+\\s*(?=\\S)",
        RegexOption.IGNORE_CASE,
    )

    private val GREETING = Regex(
        "^\\s*(?:(?:no|a|ну|а) )?(?:dzień dobry|dobry wieczór|dobry|dobrego dnia|miłego dnia|witam|witaj|witajcie|добрий день|добридень|добрий вечір|добрий ранок|доброго ранку|доброго дня|доброго вечора|вітаю)" +
            "(?: (?:państwu|wszystkim|всім|вам|тобі))?[,.! ]+(?=\\S)|" +
            "^\\s*(?:no |ну )?(?:do zobaczenia|do jutra|до завтра|до зустрічі|до побачення|побачимо(?:сь|ся))(?: jutro| завтра)?\\s*[,.!]+\\s*(?=\\S)",
        RegexOption.IGNORE_CASE,
    )

    /** [alone]: nothing was done just before, so too much can only be the air. */
    fun of(text: String, uk: Boolean, alone: Boolean): String {
        val put = said(plain(text), uk) ?: text
        if (alone && put in STRONG) return put + (if (uk) " дме" else " wieje")
        return put.replace(BRIGHT, "$1 zbyt ").replace(THEN, if (uk) " потім " else " potem ").replace(HALF, if (uk) "$1 з половиною" else "$1 i pół")
    }

    private fun said(text: String, uk: Boolean): String? {
        WAYS.firstNotNullOfOrNull { (from, to) -> text.takeIf(from::matches)?.replace(from, to) }?.let { return it }
        (AS_IS.matchEntire(text) ?: KEEP.matchEntire(text))?.let { return it.groupValues[1] + if (uk) " хоча ні" else " jednak nie" }
        return PUT_OFF.matchEntire(text)?.let { it.groupValues[1] + if (uk) " завтра" else " jutro" }
    }

    /** "nie przerywaj muzyki": let it go on. */
    fun leaves(text: String): Boolean = HOLD.matches(plain(text))

    /** "jak puszcza się muzykę" */
    fun asksHow(text: String): Boolean = ABOUT.matches(plain(text))

    private fun plain(text: String): String = text.trim().trimEnd('.', '!', '?', ',').lowercase()
}
