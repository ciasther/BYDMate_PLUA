package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** The last look at a result: words that end a thing never start it, nor the other way round. Pure. */
internal object Direction {
    private const val NORMAL = "普通模式"
    private val DEFOG = ParseResult.Command(listOf("吹前挡"))
    private val FEET = ParseResult.Command(listOf("吹脚"))
    val PAUSE = ParseResult.Media("pause")
    private val ENDS = setOf("act.off", "act.quit", "act.stop", "is.without")

    /** Verbs an end may be said of: "przestań grzać", "bez wyciszenia". */
    private val GOES_ON = setOf("act.heat", "act.cool", "act.aim", "act.play", "act.mute", "act.defog", "act.on")
    private val OPEN_ENDED = setOf("is.q", "is.if", "is.not", "is.except", "is.instead")
    private val UNSURE = setOf("is.not", "is.except", "is.instead", "is.without", "act.quit", "act.ajar", "act.uncover", "act.cover")
    val AIR = setOf("obj.ac", "obj.fan", "obj.heat", "obj.blow", "obj.temp", "act.heat", "act.cool", "act.aim")
    val MUSIC = setOf("obj.music", "obj.track", "act.play")

    /** [said], or its opposite as a question when it goes against [lexemes]; nothing when it has none. */
    fun kept(said: Understanding, lexemes: List<Lexeme>, verbs: Int): Understanding {
        val (result, via) = when (said) {
            is Understanding.Run -> said.result to said.via
            is Understanding.Confirm -> said.result to said.via
            else -> return said
        }
        val asked = asked(lexemes, verbs)
        val ids = lexemes.flatMapTo(HashSet()) { it.ids }
        return if (asked == 0 || elsewhere(result, ids, verbs)) said else against(said, result, via, ids, asked)
    }

    /** "прибери іній зі скла" clears the glass, "прибери обдув" does not; "przestań dmuchać mi w twarz" wants the air elsewhere. */
    private fun elsewhere(result: ParseResult, ids: Set<String>, verbs: Int): Boolean =
        (result == DEFOG && verbs == 0 && ids.none { it in AIR || it == "act.defog" }) || (result == FEET && "obj.face" in ids)

    /** [said] when it goes the [asked] way. */
    private fun against(said: Understanding, result: ParseResult, via: Via, ids: Set<String>, asked: Int): Understanding {
        val meant = withoutPause(result, ids)
        val ways = Moves.parts(meant).map { Moves.way(it, ids) }.filter { it != 0 }
        return when {
            ways.isNotEmpty() && asked !in ways -> turned(meant)?.let { Understanding.Confirm(it, via) } ?: Understanding.None
            meant == result -> said
            else -> Understanding.Confirm(meant, via)
        }
    }

    /** [result] switches on or opens something [lexemes] name. */
    fun starts(result: ParseResult.Command, lexemes: List<Lexeme>): Boolean {
        val ids = lexemes.flatMapTo(HashSet()) { it.ids }
        if (result.commands.singleOrNull().let { it != NORMAL && it in DriveSense.MODES.values }) return ids.any { it.startsWith("mode.") }
        val frames = result.commands.map { CommandShape.frame(it) ?: return false }
        return frames.all { f -> Moves.switched(f, ids) == 1 || ("act.ajar" in f && f.objects.any { it in ids }) }
    }

    /** On (1), off (-1), or 0: what the known words say, then what the forms of the verbs do ([verbs]). */
    private fun asked(lexemes: List<Lexeme>, verbs: Int): Int {
        val plain = lexemes.none { it.any(UNSURE) || "act.mute" in it || MEASURED.any(it::any) }
        val mixed = verbs > 0 && lexemes.any { it.any(ENDS) }
        return if (ended(lexemes) || forbids(lexemes)) -1 else if (plain && !mixed) verbs else 0
    }

    /** The words end something and start nothing, and say nothing about how much. */
    private fun ended(lexemes: List<Lexeme>): Boolean {
        if (lexemes.any(::measures)) return false
        val said = lexemes.filterNot { it.soft }
        val starts = said.withIndex().any { (i, l) ->
            l.any("act.") && !l.any(ENDS) && !(l.any(GOES_ON) && said.getOrNull(i - 1)?.any(ENDS) == true)
        }
        return !starts && said.any { it.any(ENDS) && "act.mute" !in it }
    }

    private fun measures(l: Lexeme): Boolean {
        val counted = l.number != null || l.any("ord.") || MEASURED.any(l::any)
        return counted || l.breaks || l.any(OPEN_ENDED)
    }

    /** "żadnej muzyki teraz nie puszczaj" */
    private fun forbids(lexemes: List<Lexeme>): Boolean {
        val said = lexemes.filterNot { it.soft }
        return lexemes.none { it.breaks } && said.zipWithNext().any { (no, verb) -> "is.not" in no && "act.play" in verb } && said.count { it.any("act.") } == 1
    }

    private val MEASURED = listOf("amt.", "cmp.", "st.")

    /** "zatrzymaj światło" stops no music. */
    private fun withoutPause(result: ParseResult, ids: Set<String>): ParseResult {
        val left = (result as? ParseResult.Sequence)?.parts?.filterNot { it == PAUSE }.orEmpty()
        return if (left.isEmpty() || ids.any { it in MUSIC }) result else Results.join(left)
    }

    private fun turned(result: ParseResult): ParseResult? {
        val commands = Results.commands(result)
        return when {
            commands.any { it in DriveSense.MODES.values } -> ParseResult.Command(listOf(NORMAL)).takeIf { NORMAL !in commands }
            result is ParseResult.PlayMusic || result == ParseResult.Music -> PAUSE
            else -> Opposite.of(result)
        }
    }
}
