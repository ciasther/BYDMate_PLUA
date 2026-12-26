package com.bydmate.app.voice.free

/** A command said with its reason: [wish] alone, [closer] with the thing or the person the reason names. */
internal class Why(val wish: List<String>, private val closer: List<String>) {

    /** "włącz ogrzewanie, kierownica zimna": what only the reason names is asked about. */
    fun read(judged: (List<String>) -> Understanding): Understanding {
        val alone = judged(wish)
        val near = if (closer == wish) null else judged(closer).takeIf { said -> Exit.result(said).let { it != null && it != Exit.result(alone) } && !Exit.answers(said) }
        return near?.let(Exit::asked) ?: alone
    }
}

/** What [said], the reason, adds to this command: whose the window or the seat is, or what is to be heated, cooled, blown at; only the names, nothing of the complaint. */
internal fun NamedWords.closer(said: NamedWords, paused: Set<String>): List<String> {
    if (lexemes.any { "join" in it || it.any("at.") } || words.drop(1).any { it.raw in paused }) return emptyList()
    val things = lexemes.flatMap { l -> l.ids.filter { it.startsWith("obj.") } }.toSet()
    val places = said.lexemes.filter { it.any("at.") && "at.me" !in it }
    val where = places.filter { "at.passenger" !in it }.ifEmpty { places }
    // "jej fotel jest zimny, zamknij okno": only whose.
    if ("obj.window" in things || "obj.seat" in things) return where.flatMap { l -> said.raw(l).filter { !l.any("obj.") || it in THEIRS } }
    val turns = if ("obj.fan" in things) TURNS - "act.off" else TURNS
    val what = GENERAL[things.singleOrNull()].orEmpty().takeIf { lexemes.any { it.any(turns) } }.orEmpty()
    // "słońce świeci mi w oczy" is nothing to blow at.
    val named = said.lexemes.filter { l -> l.any(what) && said.raw(l).none { it in EYES } }
    val whose = if (named.isEmpty() && "obj.massage" !in things) emptyList() else where
    return if (what.isEmpty()) emptyList() else said.lexemes.filter { it in named || it in whose }.flatMap(said::raw)
}

private fun NamedWords.raw(l: Lexeme): List<String> = (l.from until l.to).map { words[it].raw }

private val EYES = setOf("oczy", "oczach", "очі", "очах")
private val TURNS = setOf("act.on", "act.off", "act.more", "act.set")

/** A thing that does not say of what, and what it may be of. */
private val GENERAL = mapOf(
    "obj.heat" to setOf("obj.seat", "obj.seats", "obj.wheel", "obj.window", "obj.windows", "obj.glass", "obj.mirrors", "obj.feet", "obj.body"),
    "obj.blow" to setOf("obj.seat", "obj.seats", "obj.body"),
    "obj.fan" to setOf("obj.window", "obj.windows", "obj.glass", "obj.feet", "obj.face"),
    "obj.massage" to setOf("obj.body", "obj.seat"),
)

/** "jej fotel jest zimny", "żona marznie"; not how it is to be: "ale cicho", "na zimno", and no place: "зліва" is no "злива". */
internal fun NamedWords.hurts(): Boolean {
    if (DEGREE.matches(words.joinToString(" ") { it.raw })) return false
    val told = words.indices.any { (!lexeme(it).any("at.") || words[it].raw in RAIN) && (has(it, "grievance") || lexeme(it).any("sym.") || Backdrop.happens(words[it].raw)) }
    return told || (words.size > 1 && FEELS.matches(words.last().raw))
}

/** Sounds like "зліва". */
private val RAIN = setOf("злива", "зливи")
private val DEGREE = Regex("(?:ale|lecz|tylko|byle|але|тільки|лише|аби) .*|(?:na|на) \\S+|cicho|cichutko|głośno|тихо|тихенько|голосно|гучно")
private val FEELS = Regex("(?:zimn|lodowat|gorąc)[yaei]|(?:холодн|крижан|льодян|гаряч)(?:ий|а|е|і)")
