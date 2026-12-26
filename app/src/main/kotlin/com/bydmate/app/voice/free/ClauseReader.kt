package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** Reads the words between two joiners: a set phrase, a frame of concepts, own words, or two clauses in a row. */
internal class ClauseReader(
    private val phrases: SetPhrases,
    private val maker: SenseMaker,
    private val own: OwnWords,
) {

    /** What was already read: the halves of a long sentence come back for every cut before them. */
    private val done = HashMap<Pair<List<Lexeme>, Frame?>, Clause?>()

    /** [base]: the clause this one may take its missing verb, object, place or amount from. */
    fun read(words: List<Word>, lexemes: List<Lexeme>, base: Frame?): Clause? {
        val key = lexemes.toList() to base
        if (key !in done) done[key] = fresh(words, lexemes, base)
        return done[key]
    }

    private fun fresh(words: List<Word>, lexemes: List<Lexeme>, base: Frame?): Clause? {
        if (lexemes.all { it.soft }) return null
        return phrase(words, lexemes, maxExtra = 0) ?: whole(words, lexemes, base)?.takeIf { it.unknown == 0 }
            ?: cut(words, lexemes, base) ?: ownWords(words, lexemes)
            ?: phrase(words, lexemes, maxExtra = 1) ?: whole(words, lexemes, base)
    }

    /** A clause that needs nothing around it: a set phrase that asks for something, or a verb with what it is about. */
    fun complete(words: List<Word>, lexemes: List<Lexeme>): Clause? {
        val acts = lexemes.any { it.any("act.") || "is.want" in it }
        val clause = phrase(words, lexemes, maxExtra = 0)?.takeIf { acts || !it.felt }
            ?: if (acts && lexemes.none { "is.not" in it }) whole(words, lexemes, base = null) else null
        return clause?.takeIf { it.unknown == 0 && !it.approx }
    }

    fun phrase(words: List<Word>, lexemes: List<Lexeme>, maxExtra: Int): Clause? {
        val hit = phrases.find(words, lexemes, PhraseMode.MAYBE, PhraseMode.SAY)?.takeIf { it.extra <= maxExtra } ?: return null
        // "zadzwoń do Marka" is not worth a guess: the car cannot do either.
        if (hit.extra > 0 && hit.result is ParseResult.Unsupported) return null
        val result = Tires.named(hit.result, lexemes).takeIf { it == Rear.named(it, lexemes) } ?: return null
        val felt = lexemes.none { it.any("act.") } && relieves(hit.result)
        val complaint = felt && Results.commands(result).isNotEmpty() && lexemes.none { "is.want" in it || "is.wish" in it || it.any("obj.") }
        val sense = Sense.Do(result, ask = hit.mode == PhraseMode.MAYBE || complaint)
        return Clause(listOf(sense), Recall.frame(hit.result), hit.extra, hit.approx, felt = felt)
    }

    /** The clause as one frame: by itself when it is complete, else leaning on [base]. */
    private fun whole(words: List<Word>, lexemes: List<Lexeme>, base: Frame?): Clause? {
        val frame = Frame.of(lexemes)
        if (StateSense.tells(frame, lexemes)) {
            return StateSense.read(frame)?.let { Clause(listOf(it), frame, lexemes.count { l -> !l.known }, lexemes.any { l -> l.approx }) }
        }
        val alone = lexemes.none { "is.q" in it } && lexemes.count { it.number != null } <= 1
        if (!alone || nameless(lexemes, frame)) return null
        val asks = lexemes.any { "is.if" in it || "is.may" in it }
        // "вимкний" after "увімкни" is no wish to switch it on again.
        val spoken = lexemes.filter { !it.known }.map { words[it.from].folded }
        val leaned = base?.takeIf { it.any(TURN_OFF) || spoken.none { w -> Spelling.undoes(w) } }
        return Leaning.candidates(frame, leaned).firstNotNullOfOrNull { f ->
            maker.read(f)?.let { sense ->
                val asked = if (asks && sense is Sense.Do) sense.copy(ask = true) else sense
                Clause(listOf(asked), f, lexemes.count { !it.known || aside(it) }, lexemes.any { it.approx } || torn(lexemes))
            }
        }
    }

    /** "zatrzymaj pralkę": the unknown word is what it is about. */
    private fun nameless(lexemes: List<Lexeme>, f: Frame): Boolean =
        lexemes.any { !it.known } && !f.hasObject && f.places.isEmpty() && !f.hasDegree

    /** Two clauses said without a joiner ("zamknij okna włącz klimę"): the first cut both halves survive. */
    private fun cut(words: List<Word>, lexemes: List<Lexeme>, base: Frame?): Clause? {
        if (lexemes.firstOrNull { !it.soft }?.let { "is.if" in it || "is.q" in it } == true) return null
        return (1 until lexemes.size).filter { k -> !lexemes[k].soft && HEADS.any { lexemes[k].any(it) } }.firstNotNullOfOrNull { halves(words, lexemes, it, base) }
    }

    private fun halves(words: List<Word>, lexemes: List<Lexeme>, at: Int, base: Frame?): Clause? {
        val left = lexemes.subList(0, at)
        if (oneThing(left, lexemes[at]) && !mine(left, lexemes.drop(at))) return null
        val first = phrase(words, left, maxExtra = 0) ?: whole(words, left, base)?.takeIf { it.unknown == 0 && !vague(it) } ?: return null
        val second = read(words, lexemes.subList(at, lexemes.size), first.frame)?.takeIf { it.unknown == 0 && !it.ownWords } ?: return null
        val told = lexemes.drop(at).any { it.any("act.") || it.any("cmp.") || it.any("is.want") || it.number != null }
        return if (told || second.felt) first + second else (first + second).asked()
    }

    /** "podgrzej" or "włącz podgrzewanie" on its own: what follows says what. */
    private fun vague(c: Clause): Boolean {
        val f = c.frame?.takeIf { it.places.isEmpty() && !it.hasDegree } ?: return false
        return if (f.hasObject) f.only(Leaning.HEATING) else f.any("act.heat", "act.cool")
    }

    private fun ownWords(words: List<Word>, lexemes: List<Lexeme>): Clause? =
        own.read(words, lexemes)?.let {
            val unsure = when (it) {
                is ParseResult.PlayMusic -> lexemes.none { l -> SONG.any { it in l } }
                is ParseResult.NavigateSearch -> OwnWords.goesOn(lexemes)
                else -> false
            }
            Clause(listOf(Sense.Do(it, unsure)), null, ownWords = true)
        }

    private companion object {
        val SONG = listOf("act.play", "obj.track", "obj.music")
        val PAUSE = ParseResult.Media("pause")
        val BLOWN_AT = setOf("obj.glass", "obj.feet", "obj.face")
        val AIR = setOf("obj.fan", "obj.blow", "act.aim")
        val PLACED = setOf("obj.window", "obj.windows", "obj.seat", "obj.seats")
        val SEVERAL = setOf("obj.windows", "obj.seats")
        val HEADS = listOf("act.", "obj.", "cmp.", "at.")

        fun relieves(result: ParseResult): Boolean = when (result) {
            is ParseResult.RelativeTemp, is ParseResult.Volume, is ParseResult.Step, PAUSE -> true
            else -> Results.commands(result).isNotEmpty()
        }

        /** "chciał otworzyć okno, ale deszcz": a complaint next to a wish is not a part of it. */
        fun aside(l: Lexeme): Boolean = l.ids.isNotEmpty() && l.ids.all { it.startsWith("sym.") || it.startsWith("part.") }

        /** "fotele | moje okno", "mój fotel | tylną szybę": several things, or one that has its place, leave the next place to the thing behind it. */
        fun mine(left: List<Lexeme>, next: List<Lexeme>): Boolean {
            val several = left.last().any(SEVERAL) && "at.me" in next[0]
            return (several || left.any { it.any("at.") }) && next[0].any("at.") && next.getOrNull(1)?.any("obj.") == true
        }

        /** "kierownicę | grzej na trójkę", "nadmuch | na szybę", "okno | pasażera": the verb belongs to the name before it, the place to the thing. */
        fun oneThing(left: List<Lexeme>, next: Lexeme): Boolean {
            val named = left.any { it.any("obj.") } && left.none { it.any("act.") || "is.want" in it }
            return (next.any("act.") && named) || (next.any(BLOWN_AT) && left.lastOrNull { !it.soft }?.any(AIR) == true) || (next.any("at.") && left.last().any(PLACED))
        }
    }
}

/** "двадцять по ту градус": a number torn from its degrees was heard wrong. */
private fun torn(lexemes: List<Lexeme>): Boolean =
    lexemes.zipWithNext().any { (number, next) -> number.number != null && "prep" in next } &&
        lexemes.dropWhile { it.number == null }.drop(1).dropWhile { it.soft || "prep" in it }.firstOrNull()?.let { "unit.degree" in it } == true
