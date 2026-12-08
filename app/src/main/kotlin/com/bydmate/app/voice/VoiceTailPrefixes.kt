package com.bydmate.app.voice

internal enum class TailKind {
    NAVIGATE, MUSIC, YOUTUBE, APP_LAUNCH, APP_INSTALL;

    /** App kinds are tried only after the dictionary's near-miss match, so a garbled vehicle command keeps its meaning. */
    val isApp: Boolean get() = this == APP_LAUNCH || this == APP_INSTALL
}

/** [go]: a navigation prefix that starts the route; false for "find on the map", which only shows a search. */
internal class TailPrefix(val words: List<String>, val kind: TailKind, val go: Boolean = true)

/** A music app named after the query ("... na spotify"): [words] are the closing tokens. */
internal class AppSuffix(val words: List<String>, val app: String)

internal class TailRules(
    val prefixes: List<TailPrefix>,
    val appSuffixes: List<AppSuffix>,
    /** Destination words of the driver's Home/Work ("home" / "work"): a route there, never a map search. */
    val homeWork: Map<String, String>,
)

/** The [AppSuffix.app] of "... na youtube": the query goes to YouTube, not to a music app. */
internal const val YOUTUBE_SUFFIX_APP = "youtube"

private fun split(phrase: String): List<String> = VoiceText.fold(phrase).split(' ')

private fun prefixes(kind: TailKind, phrases: List<String>, go: Boolean = true): List<TailPrefix> =
    phrases.map { TailPrefix(split(it), kind, go) }

private fun combos(verbs: String, objects: String): List<String> =
    verbs.split(',').flatMap { v -> objects.split(',').map { "$v $it" } }

private fun suffixes(app: String, phrases: String): List<AppSuffix> =
    phrases.split(',').map { AppSuffix(split(it), app) }

private fun words(csv: String): Set<String> = csv.split(',').map(VoiceText::fold).toSet()

private fun places(home: String, work: String): Map<String, String> =
    words(home).associateWith { "home" } + words(work).associateWith { "work" }

/** Every verb with every preposition, the verbs that need none ([bare]), and the "find on the map" ones ([onMap]). */
private fun navigation(verbs: String, prepositions: String, bare: String, onMap: String): List<TailPrefix> =
    prefixes(TailKind.NAVIGATE, combos(verbs, prepositions) + bare.split(',')) +
        prefixes(TailKind.NAVIGATE, onMap.split(','), go = false)

internal val PL_TAIL = TailRules(
    prefixes = navigation(
        verbs = "nawiguj,nawigacja,prowadź,prowadź mnie,poprowadź,poprowadź mnie,kieruj,kieruj mnie,pokieruj," +
            "pokieruj mnie,jedź,jedziemy,jedźmy,pojedź,zabierz mnie,zawieź mnie,odwieź mnie,wracamy,trasa,trasę," +
            "wyznacz trasę,zaplanuj trasę,ustaw trasę,ustaw nawigację,włącz nawigację,pokaż drogę,pokaż trasę," +
            "chcę jechać,chcę dojechać,dojazd,dawaj,lecimy,ruszamy,kierunek",
        prepositions = "do,na,pod,pod adres,w kierunku,w stronę",
        bare = "nawiguj,prowadź,kieruj,pokieruj,lecimy,ruszamy,kierunek",
        onMap = "znajdź na mapie,pokaż na mapie,szukaj na mapie",
    ) + prefixes(
        TailKind.MUSIC,
        combos(
            "włącz,puść,zagraj,odtwórz,uruchom,odpal",
            "piosenkę,utwór,muzykę,muzyczkę,album,wykonawcę,artystę,zespół,playlistę,kawałek,płytę",
        ) + "puść,zagraj,odtwórz".split(','),
    ) + prefixes(
        TailKind.YOUTUBE,
        combos(
            "znajdź,wyszukaj,szukaj,włącz,puść,odtwórz,pokaż",
            "na youtube,na youtubie,na jutubie,na jutub",
        ),
    ) + prefixes(TailKind.APP_LAUNCH, "uruchom,odpal,startuj,uruchom aplikację,odpal aplikację,otwórz aplikację,włącz aplikację".split(',')) +
        prefixes(TailKind.APP_INSTALL, "zainstaluj,zainstaluj aplikację,pobierz aplikację,znajdź w sklepie,szukaj w sklepie".split(',')),
    appSuffixes = suffixes("spotify", "na spotify,w spotify,na spotifaj,w spotifaj") +
        suffixes("ytmusic", "na youtube music,w youtube music,na yt music,w yt music") +
        suffixes(YOUTUBE_SUFFIX_APP, "na youtube,w youtube,na youtubie,na jutubie,na jutub"),
    homeWork = places(home = "domu,dom", work = "pracy,praca,pracę,roboty,robotę"),
)

internal val UK_TAIL = TailRules(
    prefixes = navigation(
        verbs = "навігуй,навігація,веди,веди мене,поведи,поведи мене,керуй,прямуй,їдь,їдьмо,їдемо,поїхали,відвези," +
            "відвези мене,повези мене,вези мене,маршрут,проклади маршрут,прокласти маршрут,побудуй маршрут," +
            "покажи дорогу,покажи маршрут,хочу поїхати,хочу доїхати,давай,гайда,рушаймо,рушаємо",
        prepositions = "до,на,в,у,в напрямку,у напрямку",
        bare = "навігуй,веди,гайда,рушаймо,рушаємо",
        onMap = "знайди на карті,покажи на карті,шукай на карті",
    ) + prefixes(
        TailKind.MUSIC,
        combos(
            "увімкни,постав,заграй,зіграй,включи,відтвори,запусти,пусти",
            "пісню,трек,музику,музичку,альбом,виконавця,артиста,гурт,плейлист,композицію",
        ) + "заграй,зіграй,відтвори,пусти".split(','),
    ) + prefixes(
        TailKind.YOUTUBE,
        combos("знайди,пошукай,увімкни,включи,пусти,відтвори,покажи", "на ютубі,на ютуб,на youtube"),
    ) + prefixes(
        TailKind.APP_LAUNCH,
        listOf("запусти") + combos("запусти,відкрий", "застосунок,додаток,програму") + combos("увімкни", "застосунок,додаток"),
    ) + prefixes(
        TailKind.APP_INSTALL,
        listOf("встанови") + combos("встанови", "застосунок,додаток") + combos("завантаж", "застосунок,додаток") +
            "знайди в магазині,шукай в магазині".split(','),
    ),
    appSuffixes = suffixes("spotify", "на спотіфай,у спотіфай,в спотіфай,на спотифай,у спотифай") +
        suffixes("ytmusic", "на ютуб музик,у ютуб музик,на ютуб мюзік,у ютуб мюзік,на ютуб мьюзік,у ютуб мьюзік,на ютуб мьюзик") +
        suffixes(YOUTUBE_SUFFIX_APP, "на ютубі,у ютубі,на ютуб,на youtube"),
    homeWork = places(home = "дому,додому,дім", work = "роботи,роботу,робота"),
)
