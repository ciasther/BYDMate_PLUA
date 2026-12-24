package com.bydmate.app.voice.free

/** Settles "nie X, tylko Y", "nie, Y" and "zamiast X Y". Pure. */
internal object Correction {
    /** The words that count and the clause they lean on; null when the sentence only forbids something. */
    fun read(lexemes: List<Lexeme>, memory: Frame?): Pair<List<Lexeme>, Frame?>? {
        val no = lexemes.indexOfFirst { "is.not" in it }
        if (no < 0) return lexemes to memory
        val head = lexemes.take(no)
        val rest = lexemes.drop(no + 1)
        val fix = fixAt(rest)
        return when {
            excepts(head, rest) -> head.dropLast(1) + wishAfter(rest) to memory
            fix != null -> wish(rest.drop(fix + 1), before(head + rest.take(fix), memory), told = rest.any { "is.only" in it })
            // "otwórz okno, a nie zamknij"
            head.lastOrNull()?.contains("join") == true && meant(head) -> head.dropLast(1) to memory
            else -> {
                // "nie, niech lepiej grzeje" corrects, "nie grzej" forbids.
                val told = rest.firstOrNull()?.let { "is.want" in it || "is.rather" in it } == true
                if (!told && Frame.of(rest).hasAct) null else wish(rest, before(head, memory), told)
            }
        }
    }

    /** "otwórz okno, ale nie dach": the wish stands before, only the exception is refused. */
    private fun excepts(head: List<Lexeme>, rest: List<Lexeme>): Boolean {
        if (head.lastOrNull()?.contains("is.only") != true || rest.any { "is.only" in it }) return false
        val wish = Frame.of(head)
        val refused = Frame.of(rest.takeWhile { !it.breaks })
        // "ściszyj, ale nie wyłączaj" refuses something else than it asks for.
        val other = refused.acts.none { it in wish.acts } && refused.objects.all { it in wish.objects }
        return if (refused.hasAct) other && (wish.hasAct || wish.ids.any { it.startsWith("cmp.") }) else wish.hasAct
    }

    /** The next wish behind a refused part: "... ale nie dach i włącz klimę". */
    private fun wishAfter(rest: List<Lexeme>): List<Lexeme> =
        rest.dropWhile { !it.breaks }.takeIf { Frame.of(it).hasAct }.orEmpty()

    private fun wish(tail: List<Lexeme>, before: Frame?, told: Boolean): Pair<List<Lexeme>, Frame?>? =
        if (!meant(tail) || (before == null && !told)) null else tail to before

    /** Where the correction starts: at "tylko", or at a joiner with the wish behind it. */
    private fun fixAt(rest: List<Lexeme>): Int? =
        rest.indexOfFirst { "is.only" in it }.takeIf { it >= 0 } ?: rest.indexOfFirst { "join" in it }.takeIf { it >= 0 && turns(rest, it) }

    /** What the correction leans on: the [refused] words without how much and where, over [memory]. */
    private fun before(refused: List<Lexeme>, memory: Frame?): Frame? {
        val f = Frame.of(refused).copy(places = emptyList(), spared = emptyList(), number = null).without("amt.").without("is.").let(::denied)
        val empty = !f.hasAct && !f.hasObject
        return if (memory == null) f.takeUnless { empty } else if (empty) memory else Leaning.lean(f, memory) ?: f
    }

    /** "nie kierowcy a pasażera", "nie zamykaj a uchyl": what follows the joiner at [at] is the wish. */
    private fun turns(rest: List<Lexeme>, at: Int): Boolean =
        !Frame.of(rest.take(at)).hasAct || rest.drop(at).let { after -> Frame.of(after).hasAct && after.none { "is.not" in it } }

    /** After "nie" the Polish and Ukrainian "okna", "вікна" may be one window as well as all: the smaller is meant. */
    private fun denied(f: Frame): Frame =
        if ("obj.windows" in f && f.places.isEmpty()) f.copy(ids = f.ids - "obj.windows" + "obj.window") else f

    private fun meant(lexemes: List<Lexeme>): Boolean = lexemes.any { !it.soft && it.known && "join" !in it }

    /** True when the end takes everything back: "otwórz okno, a nie, jednak nie". */
    fun callsOff(lexemes: List<Lexeme>): Boolean {
        val end = lexemes.lastOrNull() ?: return false
        val before = lexemes.dropLast(1)
        val turned = before.lastOrNull()?.let { it.soft || "is.not" in it || it.breaks } == true
        // "otwórz okno, anuluj", but "trasę anuluj" names what to call off.
        if ("is.revoke" in end) return before.any { it.any("act.") }
        return ("is.retract" in end || ("is.not" in end && turned)) && before.any { it.any("act.") || it.any("obj.") }
    }
}

/** True for a word that starts another part of the sentence. */
internal val Lexeme.breaks: Boolean get() = "join" in this || "is.only" in this
