package com.bydmate.app.voice

import com.bydmate.app.data.automation.MusicApps
import com.bydmate.app.data.automation.RouteNavigatorUris

/**
 * Language-specific offline command pack: normalization, number words, fillers, compound joiners,
 * and the built-in command table resource. Only languages with an offline table have a pack;
 * online-only languages resolve to null in [of] and go straight to the agent. Pure.
 */
enum class VoiceLangPack(
    val language: VoiceLanguage,
    val resource: String,
    internal val selfTestPhrase: String,
) {
    RU(VoiceLanguage.RU, VoiceDictionary.RESOURCE, "закрой люк") {
        override fun tokens(text: String): List<String> = VoiceNormalizer.tokens(text)
        override fun digits(tokens: List<String>): List<String> = VoiceNormalizer.digits(tokens)
        override fun dropFillers(tokens: List<String>): List<String> =
            tokens.filterNot { it in VoiceDictionary.FILLERS }

        override fun split(words: List<String>): List<List<String>> = splitByJoiners(words, RU_JOINERS)
    },
    EN(VoiceLanguage.EN, "voice/en_commands.txt", "close the sunroof") {
        override fun tokens(text: String): List<String> = enTokens(text)
        override fun digits(tokens: List<String>): List<String> = enDigits(tokens)
        override fun dropFillers(tokens: List<String>): List<String> =
            dropFillers(tokens, EN_SINGLE_FILLERS, EN_FILLER_SEQUENCES)

        override fun split(words: List<String>): List<List<String>> = splitByJoiners(words, EN_JOINERS)
    },
    ES(VoiceLanguage.ES, "voice/es_commands.txt", "cierra el techo") {
        override fun tokens(text: String): List<String> = esTokens(text)
        override fun digits(tokens: List<String>): List<String> = esDigits(tokens)
        override fun dropFillers(tokens: List<String>): List<String> =
            dropFillers(tokens, ES_SINGLE_FILLERS, ES_FILLER_SEQUENCES)

        override fun split(words: List<String>): List<List<String>> = splitByJoiners(words, ES_JOINERS)
    },
    PL(VoiceLanguage.PL, "voice/pl_commands.txt", "jaki jest poziom baterii") {
        override fun tokens(text: String) = LocalVoiceWords.tokens(text, language)
        override fun digits(tokens: List<String>) = LocalVoiceWords.digits(tokens, language)
        override fun dropFillers(tokens: List<String>) =
            dropFillers(tokens, PL_SINGLE_FILLERS, PL_FILLER_SEQUENCES)
        override fun split(words: List<String>) = splitByJoiners(words, PL_JOINERS)
    },
    UK(VoiceLanguage.UK, "voice/uk_commands.txt", "який заряд батареї") {
        override fun tokens(text: String) = LocalVoiceWords.tokens(text, language)
        override fun digits(tokens: List<String>) = LocalVoiceWords.digits(tokens, language)
        override fun dropFillers(tokens: List<String>) =
            dropFillers(tokens, UK_SINGLE_FILLERS, UK_FILLER_SEQUENCES)
        override fun split(words: List<String>) = splitByJoiners(words, UK_JOINERS)
    };

    abstract fun tokens(text: String): List<String>
    abstract fun digits(tokens: List<String>): List<String>
    abstract fun dropFillers(tokens: List<String>): List<String>
    abstract fun split(words: List<String>): List<List<String>>

    /** The words matching reads: [tokens] without fillers, number words as digits. */
    fun words(text: String): List<String> = digits(dropFillers(tokens(text)))

    /** Words a fuzzy match must never change, in the form [words] yields them. */
    internal val protectedWords: Set<String>
        get() = when (this) {
            PL -> PL_PROTECTED
            UK -> UK_PROTECTED
            else -> emptySet()
        }

    /** Negations (in the form [words] yields them): an utterance holding one is never a near miss. */
    internal val negations: Set<String>
        get() = when (this) {
            PL -> PL_NEGATIONS
            UK -> UK_NEGATIONS
            else -> emptySet()
        }

    /** Closed lists (in the form [words] yields them) of a spoken yes and no to a suggestion. */
    internal val yesAnswers: Set<String>
        get() = when (this) {
            PL -> PL_YES
            UK -> UK_YES
            else -> emptySet()
        }
    internal val noAnswers: Set<String>
        get() = when (this) {
            PL -> PL_NO
            UK -> UK_NO
            else -> emptySet()
        }

    /** Prefixes of the free-text commands ([VoiceTailCommands]); null where there are none. */
    internal val tail: TailRules?
        get() = when (this) {
            PL -> PL_TAIL
            UK -> UK_TAIL
            else -> null
        }

    internal fun suggestionQuestion(phrase: String): String =
        if (this == UK) "Ви мали на увазі: $phrase?" else "Czy chodziło o: $phrase?"

    /** "Which: A, B or C?" over the spoken names [names] (two or more) of the options of a choice. */
    internal fun choiceQuestion(names: List<String>): String {
        val (asking, or) = if (this == UK) "Котре" to "чи" else "Które" to "czy"
        return "$asking: ${names.dropLast(1).joinToString(", ")} $or ${names.last()}?"
    }

    internal fun numberQuestion(slot: NumberSlot): String = when {
        this == UK && slot == NumberSlot.TEMP -> "На скільки градусів?"
        this == UK -> "Яка потужність, від 1 до 7?"
        slot == NumberSlot.TEMP -> "Na ile stopni?"
        else -> "Jaka siła, od 1 do 7?"
    }

    /** [app]: a RouteNavigatorUris or MusicApps value, or "youtube"; said when it is not installed. */
    internal fun appNotInstalled(app: String): String {
        val name = APP_NAMES.getValue(app)
        return if (this == UK) "$name не встановлено." else "Aplikacja $name nie jest zainstalowana."
    }

    internal val chooseMusicApp: String
        get() = if (this == UK) "Оберіть музичний застосунок у налаштуваннях." else "Wybierz aplikację muzyczną w ustawieniach."

    internal val declined: String get() = if (this == UK) "Гаразд." else "Dobrze."

    companion object {
        fun of(language: VoiceLanguage): VoiceLangPack? = entries.firstOrNull { it.language == language }
    }
}

private val APP_NAMES: Map<String, String> = mapOf(
    RouteNavigatorUris.YANDEX to "Yandex Navigator", RouteNavigatorUris.DGIS to "2GIS",
    RouteNavigatorUris.MAPS to "Yandex Maps", RouteNavigatorUris.WAZE to "Waze",
    RouteNavigatorUris.GMAPS to "Google Maps", MusicApps.SPOTIFY to "Spotify",
    MusicApps.YTMUSIC to "YouTube Music", MusicApps.YANDEX to "Yandex Music", "youtube" to "YouTube",
)

private val PL_YES: Set<String> =
    "tak,tak tak,potwierdzam,zgadza się,dokładnie,no tak".split(',').map(VoiceText::fold).toSet()
private val PL_NO: Set<String> = "nie,nie nie,anuluj,nieważne".split(',').map(VoiceText::fold).toSet()
private val UK_YES: Set<String> =
    "так,так так,підтверджую,саме так,авжеж".split(',').map(VoiceText::fold).toSet()
private val UK_NO: Set<String> = "ні,ні ні,скасуй,неважливо".split(',').map(VoiceText::fold).toSet()

private val PL_NEGATIONS: Set<String> = setOf("nie")
private val UK_NEGATIONS: Set<String> = "не,ні".split(',').map(VoiceText::fold).toSet()

private val PL_PROTECTED: Set<String> = (
    "nie włącz wyłącz otwórz zamknij odblokuj zablokuj zwiększ zmniejsz podnieś opuść uchyl " +
        "włączyć włączcie włączaj uruchom uruchomić załącz załączyć odpal odpalić zapal zapalić zaświeć " +
        "wyłączyć wyłączcie wyłączaj zgaś zgasić otworzyć otwórzcie otwieraj opuścić opuśćcie " +
        "zamknąć zamknijcie zamykaj podnieść podnieście uchylić uchylcie uchylaj " +
        "lewy lewa lewe lewą lewego lewej prawy prawa prawe prawą prawego prawej " +
        "przedni przednia przednie przednią przedniego przedniej przód przodu " +
        "tylny tylna tylne tylną tylnego tylnej tył tyłu kierowcy pasażera wszystkie " +
        "cieplej chłodniej zimniej więcej mniej " +
        "odsuń spuść zjedź zasuń domknij podciągnij zasłoń odsłoń zaciągnij rozsuń wszystko " +
        "podgrzej podgrzać ogrzej ogrzać nagrzej grzej schłodź chłodź wentyluj przewietrz odmroź odparuj odszroń " +
        "pogłośnij podgłoś przycisz ucisz ścisz wycisz wyciszyć daj dawaj chcę " +
        "puść zagraj graj odtwórz odtwarzaj wrzuć zatrzymaj wstrzymaj cofnij pokaż " +
        "zarygluj wracam wracajmy jadę wieź " +
        "przymknij przymknąć wywietrz zapodaj przestań skończ grzać podgrzewać zmień zmienić przełącz przełączyć " +
        "podkręć skręć przykręć obniż obniżyć mocniej słabiej bardziej dogrzej osusz usuń zdejmij zabezpiecz poświeć " +
        "dół górę góry przewiń skip skipnij pomiń wcześniejszą wcześniejszy wstecz odcisz odciszyć " +
        "spauzuj puszczaj odpauzuj wróć wracaj lecimy spadamy zbieramy ruszamy ruszajmy pojedźmy wracać wrócić " +
        "jedź jedziemy jedźmy przejdź być mieć " +
        "otworzysz opuścisz zamkniesz podniesiesz uchylisz pozamykaj pozamykać pootwieraj pootwierać " +
        "pouchylaj pouchylać włączysz uruchomisz wyłączysz odpalisz zablokujesz zaklucz zakluczyć " +
        "zatrzaśnij unieś wyświetl wyświetlaj ukryj dmuchaj wiej skieruj wpuść odetnij rozgrzej " +
        "przygotuj przygotować rozmroź rozmrozić odparowywać odmrażać zbij podbij przerzuć omiń " +
        "zmutuj zmutować odmutuj mute unmute leć wal wróćmy zmykamy uciekamy zawijamy zwijamy " +
        "maksymalnie maksymalny minimalny najmniejszy najsłabszy największy oścież " +
        "oszczędny oszczędzania dynamiczny zimowy zwyczajny domyślny codzienny standardowego " +
        "zwykłego normalnego grać ochłodź schowaj wysuń kontynuuj"
    ).split(' ').map(VoiceText::fold).toSet()
private val UK_PROTECTED: Set<String> = (
    "не увімкни вимкни відкрий закрий розблокуй заблокуй збільш зменш підніми опусти " +
        "ввімкни увімкнути ввімкнути увімкніть включи включити включіть вмикай включай " +
        "вимкнути вимкніть вимикай виключи виключити виключай відключи відключити погаси погасити " +
        "відкрити відчини відчинити відкривай опустити закрити зачини зачинити закривай підійми підняти " +
        "прочини прочинити привідкрий привідкрити приспусти приспустити " +
        "лівий ліва ліве ліву лівого лівої правий права праве праву правого правої " +
        "передній передня переднє передню переднього передньої задній задня заднє задню заднього задньої " +
        "водія пасажира всі усі тепліше холодніше більше менше все усе " +
        "спусти спускай опускай піднімай підтягни зашторь затули засунь затягни відсунь розсунь " +
        "підігрій підігріти нагрій погрій зігрій відігрій розморозь охолоди охолодити провітри провентилюй " +
        "вруби врубай запускай вирубай вируби дай давай хочу додай піддай підкрути притиши приглуши убав заглуши " +
        "пусти заграй відтвори закинь грай відтворюй покажи замкни їду повертаюсь повертаюся повертаємось повертаємося " +
        "відпотій обдуй знеміст призупини відмотай постав " +
        "причини причинити прикрий прикрити вивітри вниз вгору донизу догори наверх перестань припини досить годі " +
        "гріти зміни бути грій сильніше слабше охолоджуй просуши висуши прибери забери підвищ знизь прикрути " +
        "накрути прибав поверни верни перемотай скіп скіпни пропусти перемкни переключи перейди зніми пускай " +
        "рушаймо рушаємо вертаємось вертаємося вертаюсь вертаюся повертайся вертайся повернутися вернутися " +
        "їхати гайда погнали вези відвези їдь їдьмо їдемо посвіти засвіти запали кинь остуди " +
        "ввімкнеш включиш вимкнеш виключиш відкриєш відчиниш закриєш зачиниш замкнеш заблокуєш " +
        "піднімеш опустиш прочиниш привідкриєш позакривай позачиняй повідкривай повідчиняй " +
        "захлопни хлопни висунь впусти перекрий направ спрямуй дуй подуй виведи показуй сховай " +
        "прогрій розігрій підготуй підготувати розморожувати підсиль скрути перекинь перескоч " +
        "оминь жени валяй мют замють розмють анмют mute unmute мушу вернімося повернімося " +
        "вертаймося вертатися повертатися валимо звалюємо тікаємо поїхати навстіж " +
        "максимальний мінімальний найменший найсильніший найслабший динамічний економний ощадний " +
        "зимовий стандартний стандарт режиму економії заощадження звичайного нормального " +
        "щоденний замовчуванням зима громче погромче тихше потихше грати увімкнеш вернись повернись"
    ).split(' ').map(VoiceText::fold).toSet()

private val EN_DEGREE = Regex("°[cC]?")
private val EN_MINUS = Regex("(?<![\\p{L}\\p{Nd}])[-\\u2212](?=\\d)")
private val EN_AC = Regex("(?<![\\p{L}\\p{Nd}])[aA]\\s*/\\s*[cC](?![\\p{L}\\p{Nd}])")

private val EN_UNITS: Map<String, Int> = mapOf(
    "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4,
    "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
)
private val EN_TEENS: Map<String, Int> = mapOf(
    "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
    "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19,
)
private val EN_TENS: Map<String, Int> = mapOf(
    "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
    "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
)

private val EN_SINGLE_FILLERS: Set<String> = setOf(
    "please", "hey", "thanks", "okay", "ok", "the", "a", "an", "me", "just",
)
private val EN_FILLER_SEQUENCES: List<List<String>> = listOf(
    listOf("thank", "you"),
    listOf("can", "you"),
    listOf("could", "you"),
    listOf("would", "you"),
    listOf("will", "you"),
    listOf("i", "want", "to"),
    listOf("i", "would", "like", "to"),
    listOf("id", "like", "to"),
)

// "mi" (PL) and "мені" / "зараз" (UK) stay out: existing phrases use them ("zimno mi", "мені холодно").
private val PL_SINGLE_FILLERS: Set<String> = setOf(
    "proszę", "poproszę", "dziękuję", "hej", "powiedz", "możesz", "mógłbyś", "bardzo", "no", "to", "weź",
    "teraz", "słuchaj", "dobra", "okej", "ej", "halo", "już", "szybko", "natychmiast", "prosiłbym", "prosiłabym",
    "chciałbym", "chciałabym", "mogłabyś", "może", "kochana", "kochany",
    "cześć", "siema", "hejka", "ok", "oki", "dobrze", "dzięki", "uprzejmie", "ładnie", "pięknie",
    "kurde", "kurczę", "kurna", "kurwa", "cholera", "jezu", "oj", "ojej",
    "ech", "uff", "znowu", "znów", "ponownie", "wreszcie", "zaraz", "można", "ten", "tę", "tą", "te", "tego",
    "ta", "tej", "tych", "więc", "zatem", "właśnie", "posłuchaj", "błagam", "plis", "please", "łaskawie",
    "asystencie", "asystentko", "kolego", "szefie", "mistrzu", "migiem", "szybciutko", "prędko", "spróbuj",
    "umiesz", "potrafisz",
)
private val PL_FILLER_SEQUENCES: List<List<String>> = listOf(
    listOf("czy", "mógłbym", "prosić", "o"), listOf("czy", "mogę", "prosić", "o"), listOf("mogę", "prosić", "o"),
    listOf("poproszę", "o"), listOf("prosiłbym", "o"), listOf("prosiłabym", "o"), listOf("proszę", "o"),
    listOf("bądź", "tak", "miła"), listOf("bądź", "tak", "dobra"),
    listOf("jakbyś", "mógł"), listOf("jakbyś", "mogła"), listOf("gdybyś", "mógł"), listOf("gdybyś", "mogła"),
    listOf("czy", "dałoby", "się"), listOf("dałoby", "się"), listOf("czy", "da", "się"), listOf("da", "się"),
    listOf("czy", "można"), listOf("z", "łaski", "swojej"), listOf("od", "razu"),
    listOf("na", "chwilę"), listOf("na", "chwilkę"), listOf("na", "moment"), listOf("z", "powrotem"),
    listOf("po", "prostu"), listOf("wiesz", "co"), listOf("w", "końcu"),
    listOf("bo", "zimno", "mi"), listOf("bo", "mi", "zimno"), listOf("bo", "mi", "gorąco"), listOf("bo", "zimno"),
    listOf("bo", "wieje", "mi"), listOf("bo", "wieje"), listOf("bo", "pada"), listOf("bo", "leje"), listOf("bo", "głośno"), listOf("bo", "hałas"),
    listOf("bo", "gorąco"), listOf("bo", "duszno"), listOf("bo", "śmierdzi"), listOf("bo", "ciemno"),
    listOf("czy", "możesz", "mi"), listOf("czy", "mógłbyś", "mi"), listOf("czy", "mogłabyś", "mi"),
    listOf("czy", "mogłabyś"), listOf("możesz", "mi"), listOf("mógłbyś", "mi"), listOf("mogłabyś", "mi"),
    listOf("proszę", "cię"), listOf("bądź", "tak", "miły"), listOf("bądź", "tak", "dobry"),
    listOf("jeśli", "możesz"), listOf("jak", "możesz"),
    listOf("powiedz", "mi"), listOf("czy", "możesz"), listOf("czy", "mógłbyś"),
    listOf("w", "tej", "chwili"), listOf("jak", "najszybciej"), listOf("na", "szybko"),
    listOf("jeśli", "można"), listOf("jeśli", "łaska"), listOf("byłbym", "wdzięczny"), listOf("byłabym", "wdzięczna"),
    listOf("będę", "wdzięczny"), listOf("będę", "wdzięczna"), listOf("mam", "taką", "prośbę"), listOf("mam", "prośbę"),
    listOf("mam", "pytanie"), listOf("czy", "dasz", "radę"), listOf("czy", "da", "radę"), listOf("dasz", "radę"),
    listOf("da", "radę"), listOf("czy", "umiesz"), listOf("czy", "potrafisz"), listOf("tak", "w", "ogóle"),
    listOf("w", "ogóle"), listOf("przy", "okazji"), listOf("na", "razie"), listOf("wielkie", "dzięki"),
    listOf("dzięki", "wielkie"), listOf("z", "góry", "dzięki"),
    listOf("bo", "słońce", "razi"), listOf("bo", "słońce"), listOf("bo", "razi"), listOf("bo", "jest", "zimno"),
    listOf("bo", "jest", "gorąco"), listOf("bo", "jest", "duszno"), listOf("bo", "jest", "ciemno"),
    listOf("bo", "jest", "głośno"), listOf("bo", "tu", "zimno"), listOf("bo", "tu", "gorąco"),
    listOf("bo", "tu", "duszno"), listOf("bo", "tu", "ciemno"), listOf("bo", "mi", "duszno"),
    listOf("bo", "mi", "wieje"), listOf("bo", "marznę"), listOf("bo", "zmarzłem"), listOf("bo", "zmarzłam"),
    listOf("bo", "ciągnie"), listOf("bo", "przeciąg"), listOf("bo", "za", "głośno"), listOf("bo", "za", "cicho"),
    listOf("bo", "za", "zimno"), listOf("bo", "za", "gorąco"), listOf("bo", "za", "ciepło"),
    listOf("bo", "hałasuje"), listOf("bo", "szumi"), listOf("bo", "huczy"), listOf("bo", "kapie"),
    listOf("bo", "mokro"), listOf("bo", "śnieg"), listOf("bo", "deszcz"), listOf("bo", "upał"), listOf("bo", "mróz"),
)
private val UK_SINGLE_FILLERS: Set<String> = setOf(
    "дякую", "скажи", "гей", "прошу", "можеш", "ану", "ну", "слухай", "добре", "окей",
    "ей", "агов", "вже", "швидко", "негайно", "можна", "кохана", "коханий",
    "привіт", "ок", "спасибі", "пліз", "блін", "ой", "ех", "знову",
    "знов", "нарешті", "швиденько", "терміново", "просто", "цей", "цю", "це", "ці", "цього",
    "ця", "цієї", "отже", "значить", "якраз", "послухай", "благаю", "плиз", "асистенте", "асистентко", "шефе",
    "хутко", "хутенько", "мерщій", "спробуй", "вмієш", "умієш", "зможеш", "взагалі", "заздалегідь", "якнайшвидше",
    "ж", "же", "но",
)
private val UK_FILLER_SEQUENCES: List<List<String>> = listOf(
    listOf("чи", "не", "могла", "б", "ти"), listOf("чи", "могла", "б", "ти"), listOf("могла", "б", "ти"),
    listOf("чи", "не", "можна"), listOf("можна", "попросити"), listOf("якщо", "не", "важко"), listOf("якщо", "можна"),
    listOf("будь", "така", "ласкава"), listOf("будь", "такий", "ласкавий"), listOf("будь", "така", "добра"),
    listOf("будь", "такий", "добрий"), listOf("на", "хвилинку"), listOf("на", "хвилину"), listOf("на", "секунду"),
    listOf("бо", "мені", "холодно"), listOf("бо", "холодно"), listOf("бо", "дме"), listOf("бо", "дує"),
    listOf("бо", "дощ"), listOf("бо", "шумно"), listOf("бо", "жарко"), listOf("бо", "душно"),
    listOf("бо", "спекотно"), listOf("бо", "смердить"), listOf("бо", "темно"),
    listOf("чи", "не", "міг", "би", "ти"), listOf("чи", "міг", "би", "ти"), listOf("міг", "би", "ти"),
    listOf("чи", "можеш", "мені"), listOf("можеш", "мені"), listOf("чи", "можна"), listOf("прошу", "тебе"),
    listOf("якщо", "можеш"), listOf("будь", "ласкавий"), listOf("будь", "добрий"),
    listOf("будь", "ласка"), listOf("скажи", "мені"), listOf("чи", "можеш"),
    listOf("якщо", "твоя", "ласка"), listOf("буду", "вдячний"), listOf("буду", "вдячна"), listOf("був", "би", "вдячний"),
    listOf("була", "б", "вдячна"), listOf("маю", "прохання"), listOf("є", "прохання"), listOf("маю", "питання"),
    listOf("є", "питання"), listOf("чи", "зможеш"), listOf("чи", "вмієш"), listOf("чи", "умієш"),
    listOf("до", "речі"), listOf("між", "іншим"), listOf("поки", "що"), listOf("дуже", "дякую"),
    listOf("щиро", "дякую"), listOf("велике", "спасибі"), listOf("якомога", "швидше"), listOf("чим", "швидше"),
    listOf("прямо", "зараз"),
    listOf("бо", "сонце", "сліпить"), listOf("бо", "сонце"), listOf("бо", "сліпить"), listOf("бо", "мені", "жарко"),
    listOf("бо", "мені", "душно"), listOf("бо", "мені", "спекотно"), listOf("бо", "мені", "дме"),
    listOf("бо", "мені", "дує"), listOf("бо", "я", "змерзла"), listOf("бо", "я", "змерз"), listOf("бо", "змерзла"),
    listOf("бо", "змерз"), listOf("бо", "мерзну"), listOf("бо", "протяг"), listOf("бо", "тягне"),
    listOf("бо", "шумить"), listOf("бо", "гуде"), listOf("бо", "гучно"), listOf("бо", "голосно"), listOf("бо", "тихо"),
    listOf("бо", "парко"), listOf("бо", "мокро"), listOf("бо", "капає"), listOf("бо", "ллє"), listOf("бо", "сніг"),
    listOf("бо", "мороз"), listOf("бо", "спека"), listOf("бо", "занадто", "голосно"),
    listOf("бо", "занадто", "холодно"), listOf("бо", "занадто", "жарко"), listOf("бо", "надто", "холодно"),
    listOf("бо", "надто", "жарко"), listOf("бо", "тут", "холодно"), listOf("бо", "тут", "жарко"),
    listOf("бо", "тут", "душно"), listOf("бо", "тут", "темно"),
)

private val PL_JOINERS: List<List<String>> = listOf(
    listOf("a", "potem", "jeszcze"), listOf("i", "potem", "jeszcze"), listOf("potem", "jeszcze"),
    listOf("a", "potem"), listOf("i", "potem"), listOf("potem"),
    listOf("a", "następnie"), listOf("i", "następnie"), listOf("następnie"),
    listOf("a", "później"), listOf("i", "później"), listOf("później"), listOf("po", "czym"),
    listOf("a", "także"), listOf("i", "jeszcze"), listOf("a", "jeszcze"), listOf("oraz", "jeszcze"),
    listOf("i", "też"), listOf("a", "też"), listOf("jak", "również"), listOf("i"), listOf("oraz"),
)
private val UK_JOINERS: List<List<String>> = listOf(
    listOf("а", "потім", "ще"), listOf("і", "потім", "ще"), listOf("потім", "ще"),
    listOf("а", "потім"), listOf("і", "потім"), listOf("потім"), listOf("а", "тоді"), listOf("і", "тоді"),
    listOf("а", "пізніше"), listOf("і", "пізніше"), listOf("пізніше"), listOf("а", "також"),
    listOf("і", "ще"), listOf("а", "ще"), listOf("та", "ще"), listOf("і", "також"), listOf("також"),
    listOf("і"), listOf("й"), listOf("та"),
)
private val RU_JOINERS: List<List<String>> = listOf(listOf("а", "также"), listOf("и"))
private val EN_JOINERS: List<List<String>> = listOf(listOf("and", "also"), listOf("and", "then"), listOf("and"))
private val ES_JOINERS: List<List<String>> = listOf(listOf("y", "tambien"), listOf("y"))

private fun splitByJoiners(words: List<String>, joiners: List<List<String>>): List<List<String>> {
    val parts = mutableListOf(mutableListOf<String>())
    var i = 0
    while (i < words.size) {
        val joiner = joiners.firstOrNull { matchesAt(words, i, it) }
        if (joiner != null) {
            parts.add(mutableListOf())
            i += joiner.size
        } else {
            parts.last().add(words[i])
            i++
        }
    }
    return parts
}

private fun enTokens(text: String): List<String> {
    val pre = text
        .replace(EN_DEGREE, " degrees ")
        .replace("%", " percent ")
        .replace("+", " plus ")
        .replace(EN_MINUS, " minus ")
        .replace(EN_AC, " ac ")
    return VoiceText.fold(pre).split(' ').filter { it.isNotEmpty() }
}

private fun enDigits(tokens: List<String>): List<String> {
    val out = ArrayList<String>(tokens.size)
    var i = 0
    while (i < tokens.size) {
        val pair = enCompoundDigit(tokens[i], tokens.getOrNull(i + 1))
        if (pair != null) {
            out.add(pair)
            i += 2
        } else {
            out.add(enSingleDigit(tokens[i]) ?: tokens[i])
            i++
        }
    }
    return out
}

private fun enCompoundDigit(first: String, second: String?): String? {
    if (second == null) return null
    val unit = EN_UNITS[first]
    if (unit != null && unit > 0 && second == "hundred") return (unit * 100).toString()
    val tens = EN_TENS[first]
    val nextUnit = EN_UNITS[second]
    if (tens != null && nextUnit != null && nextUnit > 0) return (tens + nextUnit).toString()
    return null
}

private fun enSingleDigit(token: String): String? = when (token) {
    "hundred" -> "100"
    else -> (EN_TENS[token] ?: EN_TEENS[token] ?: EN_UNITS[token])?.toString()
}

private fun dropFillers(
    tokens: List<String>,
    singleFillers: Set<String>,
    sequences: List<List<String>>,
): List<String> {
    val out = ArrayList<String>(tokens.size)
    var i = 0
    while (i < tokens.size) {
        val seq = sequences.firstOrNull { matchesAt(tokens, i, it) }
        if (seq != null) {
            i += seq.size
        } else {
            if (tokens[i] !in singleFillers) out.add(tokens[i])
            i++
        }
    }
    return out
}

private fun matchesAt(tokens: List<String>, start: Int, seq: List<String>): Boolean =
    start + seq.size <= tokens.size && seq.indices.all { tokens[start + it] == seq[it] }

private val ES_UNITS: Map<String, Int> = mapOf(
    "cero" to 0, "uno" to 1, "una" to 1, "un" to 1, "dos" to 2, "tres" to 3,
    "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9,
)
private val ES_TEENS: Map<String, Int> = mapOf(
    "diez" to 10, "once" to 11, "doce" to 12, "trece" to 13, "catorce" to 14,
    "quince" to 15, "dieciseis" to 16, "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19,
    "veinte" to 20, "veintiuno" to 21, "veintiun" to 21, "veintidos" to 22, "veintitres" to 23,
    "veinticuatro" to 24, "veinticinco" to 25, "veintiseis" to 26,
    "veintisiete" to 27, "veintiocho" to 28, "veintinueve" to 29,
)
private val ES_TENS: Map<String, Int> = mapOf(
    "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50,
    "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90,
)
private val ES_SINGLE_FILLERS: Set<String> = setOf("oye", "hola", "gracias", "quiero")
private val ES_FILLER_SEQUENCES: List<List<String>> = listOf(listOf("por", "favor"))

private val ES_MINUS = Regex("""(?<![\p{L}\p{N}])[-−]\s*(?=\d)""")

private fun esTokens(text: String): List<String> {
    val pre = text
        .replace(EN_DEGREE, " grados ")
        .replace("%", " por ciento ")
        .replace(ES_MINUS, " menos ")
    val folded = VoiceText.fold(pre)
        .replace('á', 'a')
        .replace('é', 'e')
        .replace('í', 'i')
        .replace('ó', 'o')
        .replace('ú', 'u')
        .replace('ü', 'u')
        .replace('ñ', 'n')
    return folded.split(' ').filter { it.isNotEmpty() }
}

private fun esDigits(tokens: List<String>): List<String> {
    val out = ArrayList<String>(tokens.size)
    var i = 0
    while (i < tokens.size) {
        val t = tokens[i]
        val tens = ES_TENS[t]
        val unitIdx = if (tokens.getOrNull(i + 1) == "y") i + 2 else i + 1
        val unit = if (tens != null) tokens.getOrNull(unitIdx)?.let(ES_UNITS::get) else null
        if (tens != null && unit != null && unit > 0) {
            out.add((tens + unit).toString())
            i = unitIdx + 1
        } else {
            out.add(esSingleDigit(t, prev = out.lastOrNull()) ?: t)
            i++
        }
    }
    return out
}

private fun esSingleDigit(token: String, prev: String?): String? = when {
    token == "cien" || (token == "ciento" && prev != "por") -> "100"
    else -> (ES_TENS[token] ?: ES_TEENS[token] ?: ES_UNITS[token])?.toString()
}
