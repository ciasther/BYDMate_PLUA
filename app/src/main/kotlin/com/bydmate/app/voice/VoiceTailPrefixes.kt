package com.bydmate.app.voice

internal enum class TailKind { NAVIGATE, MUSIC, YOUTUBE }

internal class TailPrefix(val words: List<String>, val kind: TailKind)

/** A music app named after the query ("... na spotify"): [words] are the closing tokens. */
internal class AppSuffix(val words: List<String>, val app: String)

internal class TailRules(
    val prefixes: List<TailPrefix>,
    val appSuffixes: List<AppSuffix>,
    /** Destinations the dictionary owns (Home/Work): never a map search. */
    val homeWork: Set<String>,
)

private fun split(phrase: String): List<String> = VoiceText.fold(phrase).split(' ')

private fun prefixes(kind: TailKind, phrases: List<String>): List<TailPrefix> =
    phrases.map { TailPrefix(split(it), kind) }

private fun combos(verbs: String, objects: String): List<String> =
    verbs.split(',').flatMap { v -> objects.split(',').map { "$v $it" } }

private fun suffixes(app: String, phrases: String): List<AppSuffix> =
    phrases.split(',').map { AppSuffix(split(it), app) }

private fun words(csv: String): Set<String> = csv.split(',').map(VoiceText::fold).toSet()

internal val PL_TAIL = TailRules(
    prefixes = prefixes(
        TailKind.NAVIGATE,
        (
            "nawiguj do,jedź do,jedziemy do,jedźmy do,prowadź do,prowadź mnie do,poprowadź do,poprowadź mnie do," +
            "zabierz mnie do,zawieź mnie do,odwieź mnie do,wracamy do,trasa do,trasę do,wyznacz trasę do," +
            "zaplanuj trasę do,nawigacja do,nawiguj pod adres,jedź pod adres,znajdź na mapie,pokaż na mapie," +
                "pokaż drogę do,pokaż trasę do"
            ).split(','),
    ) + prefixes(
        TailKind.MUSIC,
        combos(
            "włącz,puść,zagraj,odtwórz,uruchom,odpal",
            "piosenkę,utwór,muzykę,album,wykonawcę,artystę,zespół,playlistę,kawałek,płytę",
        ) + "puść,zagraj,odtwórz".split(','),
    ) + prefixes(
        TailKind.YOUTUBE,
        combos(
            "znajdź,wyszukaj,szukaj,włącz,puść,odtwórz,pokaż",
            "na youtube,na youtubie,na jutubie,na jutub",
        ),
    ),
    appSuffixes = suffixes("spotify", "na spotify,w spotify,na spotifaj,w spotifaj") +
        suffixes("ytmusic", "na youtube music,w youtube music,na yt music,w yt music"),
    homeWork = words("domu,pracy,dom,praca"),
)

internal val UK_TAIL = TailRules(
    prefixes = prefixes(
        TailKind.NAVIGATE,
        (
            "навігуй до,їдь до,їдьмо до,їдемо до,поїхали до,веди до,веди мене до,проклади маршрут до," +
            "прокласти маршрут до,побудуй маршрут до,маршрут до,знайди на карті,покажи на карті," +
                "відвези мене до,відвези до,повези мене до,вези мене до,покажи дорогу до,навігація до"
            ).split(','),
    ) + prefixes(
        TailKind.MUSIC,
        combos(
            "увімкни,постав,заграй,зіграй,включи,відтвори,запусти,пусти",
            "пісню,трек,музику,альбом,виконавця,артиста,гурт,плейлист,композицію",
        ) + "заграй,зіграй,відтвори,пусти".split(','),
    ) + prefixes(
        TailKind.YOUTUBE,
        combos("знайди,пошукай,увімкни,включи,пусти,відтвори,покажи", "на ютубі,на ютуб,на youtube"),
    ),
    appSuffixes = suffixes("spotify", "на спотіфай,у спотіфай,в спотіфай,на спотифай,у спотифай") +
        suffixes("ytmusic", "на ютуб музик,у ютуб музик,на ютуб мюзік,у ютуб мюзік"),
    homeWork = words("дому,роботи,додому,дім,робота"),
)
