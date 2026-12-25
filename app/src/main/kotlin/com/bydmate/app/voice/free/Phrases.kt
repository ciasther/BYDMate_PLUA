package com.bydmate.app.voice.free

/** "z naszym zespołem", "у нашої бабусі": the words that hang on a preposition name something, they never tell. Pure. */
internal object Phrases {
    private val PREPOSITIONS = setOf(
        "z", "ze", "za", "pod", "nad", "przed", "w", "we", "na", "do", "od", "u", "o", "po", "przy", "przez", "koło", "obok", "bez", "dla",
        "з", "із", "зі", "за", "під", "над", "перед", "в", "у", "на", "до", "від", "о", "об", "по", "при", "через", "біля", "коло", "без", "для", "про", "після",
    )
    private val DESCRIBES = Regex("\\S+(?:ym|im|ą|ej|ich|ych|им|ім|ою|єю|ій|ої|их)")
    private val WHO = setOf("nim", "nią", "mną", "tobą", "nami", "nich", "niej", "ним", "нею", "мною", "тобою", "них", "ній")

    /** "jadę", "padało", "будемо": somebody does it or it happens; written out, for a word taken wrong would do now what is meant for later. */
    private val TELLS = (
        "jest jestem jesteś jesteśmy są mam masz mamy ma mają gra grają zaczyna zaczynam zaczynamy kończy kończę kończymy śpi śpię leci lecę lecimy stoi stoję stoimy czeka czekam działa boli bolą " +
            "jadę jedziesz jedzie jedziemy jadą wracam wraca wracamy idę idzie idziemy idą wyjeżdżam wyjeżdża wyjeżdżamy przyjeżdża przyjeżdżają przyjdzie przyjedzie pracuję pracujemy muszę musi musimy chce " +
            "będzie będę będziemy będą zacznie pada leje wieje grzeje świeci robi " +
            "był była było byli byłem byłam byliśmy byłyśmy spał spała spałem spałam padał padało napadało nasypało lało wiało wróciłem wróciłam zmarzłem zmarzłam jechałem jechałam piłem piłam jadłem jadłam " +
            "є маю маєш має маємо мають грає грають починаю починає починається починаємо закінчую закінчує закінчується закінчуємо сплю спить лечу летить летимо стою стоїть стоїмо чекаю чекає працює болить болять " +
            "їду їдеш їде їдемо їдуть повертаюсь повертаюся повертається повертаємось повертаємося іду йду іде йде ідемо йдемо виїжджаю виїжджає виїжджаємо приїжджає приїжджають приїде прийде працюю працюємо мушу мусить мусимо " +
            "буде буду будемо будуть почне почнеться ллє дме віє гріє світить " +
            "був була було були спав спала спали падав падало лило дув дуло намело насипало розтануло похолодало потепліло повернувся повернулась повернулася змерз змерзла їхав їхала"
        ).split(' ').toSet()

    /** "mamy gości", unlike "w pracy mojej mamy". */
    private val MOTHER = setOf("mamy", "mam")

    /** The word [i] hangs on the preposition ahead of it. */
    fun hangs(words: List<String>, i: Int): Boolean {
        val before = words.getOrNull(i - 1) ?: return false
        return before in PREPOSITIONS || (before !in WHO && DESCRIBES.matches(before) && hangs(words, i - 1))
    }

    /** The words of [words] that are no preposition and hang on none. */
    fun loose(words: List<String>): List<Int> = words.indices.filter { words[it] !in PREPOSITIONS && !hangs(words, it) }

    /** The word [i] of the member [words] surely tells what somebody does or what happens. */
    fun tells(words: List<String>, i: Int): Boolean = words[i] in TELLS && !(words[i] in MOTHER && (0 until i).any { words[it] in PREPOSITIONS })
}
