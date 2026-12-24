package com.bydmate.app.voice

internal enum class TailKind {
    NAVIGATE,

    /** Tried only after the dictionary's near-miss match, so a garbled vehicle command keeps its meaning. */
    APP_INSTALL,
}

/** [go]: a navigation prefix that starts the route; false for "find on the map", which only shows a search. */
internal class TailPrefix(val words: List<String>, val kind: TailKind, val go: Boolean = true)

internal class TailRules(
    val prefixes: List<TailPrefix>,
    /** Destination words of the driver's Home/Work ("home" / "work"): a route there, never a map search. */
    val homeWork: Map<String, String>,
    val around: TailEdges,
)

/** The words around a name that are not a part of it. */
internal class TailEdges(
    /** Words no name goes on with: a reason, a condition, a remark. */
    val reasons: Set<String>,
    /** Words before a name and behind it that say nothing about it. */
    val pronouns: Set<String>,
    val trailing: Set<String>,
    /** Verbs that may close a sentence that starts with the destination ("do Krakowa prowadź"). */
    val closing: Set<String>,
)

private fun split(phrase: String): List<String> = VoiceText.fold(phrase).split(' ')

private fun prefixes(kind: TailKind, phrases: List<String>, go: Boolean = true): List<TailPrefix> =
    phrases.map { TailPrefix(split(it), kind, go) }

private fun combos(verbs: String, objects: String): List<String> =
    verbs.split(',').flatMap { v -> objects.split(',').map { "$v $it" } }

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
            "chcę jechać,chcę dojechać,dojazd,dawaj,lecimy,ruszamy,kierunek,muszę być,muszę jechać,muszę dojechać,muszę dotrzeć,muszę się dostać,trzeba mi,trzeba mi być",
        prepositions = "do,na,w,pod,pod adres,w kierunku,w stronę",
        bare = "nawiguj,prowadź,kieruj,pokieruj,lecimy,ruszamy,kierunek,cel,ustaw cel,meta,ustaw metę,mój cel to",
        onMap = "pokaż na mapie drogę do,pokaż na mapie drogę na,pokaż na mapie trasę do,znajdź na mapie,pokaż na mapie,szukaj na mapie",
    ) +
        prefixes(TailKind.APP_INSTALL, "zainstaluj,zainstaluj aplikację,pobierz aplikację,znajdź w sklepie,szukaj w sklepie".split(',')),
    homeWork = places(home = "domu,dom", work = "pracy,praca,pracę,roboty,robotę"),
    around = TailEdges(
        reasons = words("bo,żeby,żebym,aby,tylko,więc,ponieważ,gdyż,ale,zanim,póki,proszę,kiedy,skoro"),
        pronouns = words("coś,mi,mnie,nam,nas,mój,jakąś,jakiś,jakieś,jakiegoś"),
        trailing = words("mnie,niestety,prosto,proszę,prowadź,prowadzisz,jedziemy,pojedziemy,obok,niedaleko,poproszę,szybko,teraz,wyznacz"),
        closing = words("prowadź,jedziemy,jedź,nawiguj,poprowadź,kieruj,jedźmy"),
    ),
)

internal val UK_TAIL = TailRules(
    prefixes = navigation(
        verbs = "навігуй,навігація,веди,веди мене,поведи,поведи мене,керуй,прямуй,їдь,їдьмо,їдемо,поїхали,відвези," +
            "відвези мене,повези мене,вези мене,маршрут,проклади маршрут,прокласти маршрут,побудуй маршрут," +
            "покажи дорогу,покажи маршрут,построй маршрут,прокладай маршрут,прокладіть маршрут,побудуйте маршрут,дай маршрут,хочу поїхати,хочу доїхати,давай,гайда,рушаймо,рушаємо,мені треба,мені треба бути,мені потрібно,мушу бути,мушу їхати,треба доїхати",
        prepositions = "до,на,в,у,в напрямку,у напрямку",
        bare = "навігуй,веди,гайда,рушаймо,рушаємо,ціль,мета,постав ціль,постав мету,моя ціль",
        onMap = "покажи на карті дорогу до,покажи на карті дорогу на,покажи на карті маршрут до,знайди на карті,покажи на карті,шукай на карті",
    ) + prefixes(
        TailKind.APP_INSTALL,
        listOf("встанови") + combos("встанови", "застосунок,додаток") + combos("завантаж", "застосунок,додаток") +
            "знайди в магазині,шукай в магазині".split(','),
    ),
    homeWork = places(home = "дому,додому,дім", work = "роботи,роботу,робота"),
    around = TailEdges(
        reasons = words("бо,щоб,шоб,аби,тільки,але,тому,оскільки,поки,прошу,коли,найшвидше"),
        pronouns = words("щось,мені,мене,нам,нас,якусь,якийсь,якесь"),
        trailing = words("мене,мені,дай,найди,построй,прошу,давай,проклади,веди,вези,їдемо,поїхали,поруч,поряд,поблизу,швидко,зараз,будь,ласка"),
        closing = words("веди,їдемо,їдь,навігуй,поведи,поїхали,їдьмо"),
    ),
)
