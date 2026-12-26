package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** What a sentence with a name comes to, and how sure that is. */
internal class NamedHit(val result: ParseResult, val trust: Trust) {
    /** The app to open, empty for another wish. */
    val app: String get() = (result as? ParseResult.AppLaunch)?.name.orEmpty()

    /** The question about the name in place of [other], what the rest of the parser made of the words; null when that stays.
     *  [glued]: the name is only words heard as one. */
    fun over(other: Understanding, forUs: Boolean, glued: Boolean): Understanding? {
        val free = if (trust == Trust.ASKED) other is Understanding.Confirm && Results.commands(other.result).isEmpty() else forUs && !glued && other == Understanding.None
        return if (free || (trust == Trust.ASKED && other == Understanding.None)) Understanding.Confirm(result, Via.FREE) else null
    }
}

/** [SURE]: done at once; [ASKED]: a question; [LOOSE]: a question once no other reader understood the words. */
internal enum class Trust { SURE, ASKED, LOOSE }

/**
 * Sentences that hold a name: what to do, maybe an app, the name and words that say nothing, in any order
 * ("na spotify puść lady pank, bo nudno", "браузер запусти мені"). Pure.
 */
internal class Named(private val lexicon: Lexicon, names: KnownNames, private val own: (ParseResult) -> ParseResult) {
    private val songs = NamedSong(WordReader(lexicon))
    private val apps = NamedApp(names.apps, NameMatch(lexicon.pack))

    /** The reading of [words]; [memory]: what was done just before. */
    fun read(words: List<Word>, lexemes: List<Lexeme>, memory: ParseResult? = null): NamedHit? {
        if (words.size < 2 && memory == null) return null
        val s = NamedWords(words, lexemes, lexicon.named, lexicon.pack)
        // "powiedz mamie, że jedziemy do domu" is said to somebody else.
        val hit = (if (s.told("is.tell")) null else find(s, memory)) ?: return null
        val trust = if (hit.trust == Trust.SURE && lexemes.any { it.any(NOT_NOW) }) Trust.ASKED else hit.trust
        return NamedHit(own(hit.result), trust)
    }

    private fun find(s: NamedWords, memory: ParseResult?): NamedHit? =
        SavedPlace.read(s) ?: Reach.read(s) ?: NamedGoal.home(s) ?: songs.inApp(s, memory) ?: apps.read(s, memory) ?: songs.read(s) ?: NamedGoal.read(s)
            ?: memory?.let { NamedNext.read(s, it) } ?: songs.loose(s)

    private companion object {
        /** Another time or somebody else's words. */
        val NOT_NOW = setOf("later", "is.cond")
    }
}

/** Songs and films. */
internal class NamedSong(private val reader: WordReader) {

    /** One asked for in the app that plays it: "youtube i kabaret ani mru mru". */
    fun inApp(s: NamedWords, memory: ParseResult?): NamedHit? {
        val (player, at) = PLAYERS.firstNotNullOfOrNull { r -> s.first(r)?.let { r to it } } ?: return null
        val app = if (at.first > 0 && s.words[at.first - 1].raw in INTO) at.first - 1..at.last else at
        if (justApp(s, inside = app != at)) return null
        val said = title(s, app)
        val again = (memory as? ParseResult.PlayMusic)?.query?.takeIf { player != VIDEO && app != at }
        val (name, alone) = said ?: again?.let { it to true } ?: return null
        val result = if (player == VIDEO) ParseResult.YouTube(name) else ParseResult.PlayMusic(name, player)
        return NamedHit(result, if (alone) Trust.SURE else Trust.ASKED)
    }

    /** "otwórz spotify, playlistę wybiorę sam", "mapę na zegary, a na środku spotify": the app itself, no song. */
    private fun justApp(s: NamedWords, inside: Boolean): Boolean {
        val opens = !inside && s.first("open")?.let { s.lexeme(it.first).any(OPENS) } == true
        val closes = s.any("close") && !s.any("play", "put")
        val bare = !s.any("play", "put", "find") && s.lexemes.any { it.any("obj.") && !it.any(MUSIC) }
        return opens || closes || bare || s.any("appword")
    }

    /** "puść lady pank", "utwór windą do nieba proszę". */
    fun read(s: NamedWords): NamedHit? {
        val asks = s.any("play") || (s.any("track", "music") && s.any("put", "polite"))
        val (name, alone) = (if (asks) title(s, null) else null) ?: return null
        val track = s.any("track")
        if (!track && s.any("music") && ahead(s, name)) return null
        val trust = when {
            (!track && vague(s, name)) || forbidden(s) -> Trust.LOOSE
            alone -> Trust.SURE
            else -> Trust.ASKED
        }
        return NamedHit(ParseResult.PlayMusic(name, null), trust)
    }

    /** Known words, words about the car or only a kind of music. */
    private fun vague(s: NamedWords, name: String): Boolean {
        val said = s.words.indices.filter { s.words[it].raw in name.split(' ') }
        return said.all(s::known) || said.any { vehicle(s, it) } || KIND_OF.matches(name)
    }

    /** The name of a song or a film, and whether nothing else was said; [app]: where the app is named. */
    private fun title(s: NamedWords, app: IntRange?): Pair<String, Boolean>? {
        val verb = VERBS.firstNotNullOfOrNull { s.first(it) }
        val taken = listOfNotNull(verb, app)
        val head = (verb ?: app)?.last?.plus(1) ?: 0
        val reason = s.reason(maxOf(head, 1))
        val end = if (between(0 until reason, taken).all { name(s, it) == null }) s.words.size else reason
        val runs = between(0 until end, taken).mapNotNull { name(s, it) }
        val chosen = runs.firstOrNull { it.first >= head } ?: runs.lastOrNull() ?: return null
        val placed = chosen.first >= head || (chosen.count() <= MAX_FRONT && chosen.count { !s.known(it) } * 2 >= chosen.count())
        val sure = runs.size == 1 && placed && !forbidden(s) && chosen.none { s.lexeme(it).any("act.") || "is.not" in s.lexeme(it) }
        return if (chosen.count() > MAX_TITLE) null else s.text(chosen) to sure
    }

    /** "żeby się dobrze jechało, puść muzykę": what stands before the wish. */
    private fun ahead(s: NamedWords, name: String): Boolean {
        val verb = VERBS.firstNotNullOfOrNull { s.first(it) } ?: return false
        return s.words.indexOfFirst { it.raw == name.substringBefore(' ') } in 0 until verb.first
    }

    private fun forbidden(s: NamedWords): Boolean {
        val verb = VERBS.firstNotNullOfOrNull { s.first(it) } ?: return false
        return s.lexemes.any { "is.not" in it && it.from < verb.first }
    }

    /** "piosenkę a potem" keeps its "a": before the word for a song nothing belongs to the name, behind it all does. */
    private fun name(s: NamedWords, run: IntRange): IntRange? {
        val bare = s.trimmed(run, ASKING + "noise") ?: return null
        val track = s.span(bare.first, "track") ?: return s.trimmed(bare, ASKING + listOf("noise", "track"))?.let { whole(s, it, bare) }
        // "piosenkę kochanie": words that say nothing are the title when nothing else is.
        if (track.last >= bare.last) return if (track.last >= run.last) null else s.edged(track.last + 1..run.last, ASKING + listOf("noise", "polite", "track"))
        // "playlista na trening" is a name as a whole.
        if (s.words[track.last + 1].raw in FOR) return track.first..bare.last
        // "пісню Відпусти мене, мамо"
        val calls = bare.last + 1 < run.last && "at.me" in s.lexeme(bare.last + 1) && !s.has(run.last, "polite")
        return s.trimmed(track.last + 1..bare.last, ASKING + "polite")?.let { if (calls) it.first..run.last else it }
    }

    /** "увімкни океан ельзи", "otwórz orlen charge": a general verb and words nobody knows. */
    fun loose(s: NamedWords): NamedHit? {
        val open = s.first("open")?.takeIf { s.lexeme(it.first).any(OPENS) }
        val verb = open ?: s.first("put") ?: return null
        val at = between(0 until s.reason(verb.last + 1), listOf(verb)).mapNotNull { name(s, it) }.singleOrNull() ?: return null
        // "chcę spokojnie posiedzieć" wants to do something, not to hear it.
        if (toDo(s, verb, at)) return null
        val strange = at.count { !s.known(it) }.let { it > 0 && it * 2 >= at.count() }
        val other = s.any("thing") || s.lexemes.any { it.any(NO_NAME) || it.number != null } || at.any { vehicle(s, it) }
        return if (at.count() > MAX_LOOSE || !strange || other) null else NamedHit(if (open != null) ParseResult.AppLaunch(s.text(at)) else ParseResult.PlayMusic(s.text(at), null), Trust.LOOSE)
    }

    /** A word about the car, or a slip away from one. */
    private fun vehicle(s: NamedWords, i: Int): Boolean =
        if (s.known(i)) s.words[i].raw.length >= MIN_VEHICLE && s.lexeme(i).any("obj.")
        else reader.read(listOf(s.words[i]), approx = true).any { it.any("obj.") || it.any("act.") }

    private companion object {
        const val VIDEO = "youtube"
        const val MAX_TITLE = 12
        const val MAX_LOOSE = 5
        const val MAX_FRONT = 3

        /** "веселеньке", "spokojnego": what kind of music, no name. */
        val KIND_OF = Regex("[^ ]+(nego|ego|ньке|ної|льну)")
        const val MIN_VEHICLE = 4
        val PLAYERS = listOf("ytmusic", "spotify", VIDEO)
        val VERBS = listOf("play", "put", "find")
        val ASKING = listOf("play", "put", "find", "music", "fresh")
        val INTO = setOf("na", "w", "z", "ze", "przez", "на", "у", "в", "з", "зі", "із", "через")
        val FOR = setOf("na", "do", "dla", "для", "на", "до")
        val OPENS = setOf("act.open")
        val MUSIC = setOf("obj.music", "obj.track")
        val NO_NAME = setOf("is.not", "is.q", "chat", "later", "is.tell", "is.cond", "is.third")
    }
}

/** "abba już hit": a word for a song behind the name belongs to it when what says nothing stands between them. */
private fun whole(s: NamedWords, name: IntRange, said: IntRange): IntRange {
    val end = (said.last downTo name.last + 1).firstOrNull { s.has(it, "track") } ?: return name
    val inside = (name.last + 1 until end).any(s::known) || name.any { s.has(it, "noise") || "is.back" in s.lexeme(it) }
    return if (inside) name.first..end else name
}

/** "spotify mi otwórz", "zakończ waze". */
internal class NamedApp(private val installed: List<String>, private val match: NameMatch) {

    fun read(s: NamedWords, memory: ParseResult?): NamedHit? {
        val leave = s.first("close") ?: s.lexemes.firstOrNull { it.any(STOPS) }?.let { it.from until it.to }
        val app = own(s) ?: s.app() ?: titled(s)
        if (app == null) return if (leave != null && memory is ParseResult.AppLaunch) that(s, leave, memory.name) else null
        val verb = leave ?: s.first("open") ?: return null
        if (s.lexemes.any { "is.not" in it && it.to == verb.first }) return null
        val from = maxOf(verb.last, app.first.last) + 1
        val left = between(0 until s.reason(from), listOf(verb, app.first)).mapNotNull { s.trimmed(it, AROUND + "noise") }
        return NamedHit(if (leave != null) ParseResult.CloseApp(app.second) else ParseResult.AppLaunch(app.second), if (left.isEmpty()) Trust.SURE else Trust.ASKED)
    }

    /** "wyłącz to już": the app opened just before. */
    private fun that(s: NamedWords, leave: IntRange, last: String): NamedHit? {
        val left = between(0 until s.reason(leave.last + 1), listOf(leave)).mapNotNull { s.trimmed(it, "noise") }
        return if (left.any { run -> run.count() > 1 || run.any(s::known) }) null else NamedHit(ParseResult.CloseApp(last), Trust.SURE)
    }

    /** An app of this car by its own name. */
    private fun own(s: NamedWords): Pair<IntRange, String>? = if (installed.isEmpty()) null else s.words.indices.firstNotNullOfOrNull { i ->
        (minOf(MAX_APP, s.words.size - i) downTo 1).firstNotNullOfOrNull { n ->
            val at = i until i + n
            if (at.all(s::known) || thing(s, at) || sung(s, at.last + 1)) null else match.find(at.map { s.words[it].raw }, installed)?.let { at to it }
        }
    }

    /** "увімкни океан ельзи": switched on, with one more strange word at [next], it is a song. */
    private fun sung(s: NamedWords, next: Int): Boolean =
        next in s.words.indices && !s.known(next) && s.forms[next].isEmpty() && s.first("open")?.let { "act.on" in s.lexeme(it.first) } == true

    /** "okna jednak": what the car has, not the app called "Okna". */
    private fun thing(s: NamedWords, at: IntRange): Boolean =
        !s.any("appword") && at.filter(s::known).let { said -> said.any { s.lexeme(it).any("obj.") } && match.find(said.map { s.words[it].raw }, installed) != null }

    /** "aplikację orlen charge": whatever follows the word for an app is its name. */
    private fun titled(s: NamedWords): Pair<IntRange, String>? {
        val from = s.first("appword")?.last?.plus(1)?.takeIf { it < s.words.size } ?: return null
        val at = s.trimmed(from until s.reason(from + 1), AROUND + "noise") ?: return null
        return if (at.count() > MAX_APP) null else at to s.text(at)
    }

    private companion object {
        const val MAX_APP = 3
        val AROUND = listOf("appword", "open", "close", "polite", "music")
        val STOPS = setOf("act.close", "act.off", "act.quit", "is.leave")
    }
}

/** "to jest dom babci, zapisz", "zapamiętaj ten adres jako teściowa": the name of the place the car stands at. Pure. */
internal object SavedPlace {
    private const val MAX_NAME = 6
    private val VEHICLE = setOf("obj.seat", "obj.seats", "obj.wheel", "obj.heat", "act.heat")
    private val AROUND = listOf("here", "noise", "polite", "save", "title", "as")

    fun read(s: NamedWords): NamedHit? {
        val title = s.first("title")
        val verb = s.first("save") ?: title ?: return null
        val mark = s.words.indices.mapNotNull { s.span(it, "as") }.firstOrNull { it.first > verb.first }
        val at = (if (mark != null) behind(s, mark.last + 1) else unmarked(s, verb, title)) ?: return null
        return if (at.count() > MAX_NAME) null else NamedHit(ParseResult.SavePlace(s.text(at)), Trust.SURE)
    }

    /** The name without "jako" before it. */
    private fun unmarked(s: NamedWords, verb: IntRange, title: IntRange?): IntRange? {
        val here = s.first("here")
        val told = s.first("thisis")?.takeIf { it.last < verb.first }
        val at = when {
            title != null -> if (here == null && told == null) null else behind(s, title.last + 1)
            told != null && told.first <= 1 -> s.trimmed(told.last + 1 until verb.first, AROUND)
            here != null && here.first > verb.first -> behind(s, here.last + 1)
            else -> null
        }
        return at?.takeIf { it.none { i -> s.lexeme(i).any(VEHICLE) } }
    }

    private fun behind(s: NamedWords, from: Int): IntRange? =
        if (from >= s.words.size) null else s.trimmed(from until s.reason(from + 1), AROUND)
}

private val WANTS = Regex("(chc|chcia|хоч|хот)[^ ]*")
private val TO_DO = Regex("[^ ]+([aieyąuę]ć|ść|źć|c się|ти|тися|тись)")

/** "chcę spokojnie posiedzieć" */
private fun toDo(s: NamedWords, verb: IntRange, at: IntRange): Boolean =
    WANTS.matches(s.words[verb.first].raw) && at.any { !s.known(it) && TO_DO.matches(s.words[it].raw) }
