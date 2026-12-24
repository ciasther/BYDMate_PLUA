package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack

/** A thing of the car with only a sign beside it: "chcę klimę" is "włącz klimę", "dość muzyki" is "wyłącz muzykę". */
internal class PlainWish(private val lexicon: Lexicon, private val forms: VerbForms, private val read: (List<String>) -> Understanding) {
    private val polish = lexicon.pack == VoiceLangPack.PL

    /** Null when anything more is said, or when switching it so comes to nothing. A bare name is only asked about. */
    fun read(words: List<Word>, lexemes: List<Lexeme>): Understanding? {
        val ids = lexemes.filter(::names).flatMapTo(HashSet()) { it.ids }
        if (!oneThing(words, lexemes, ids)) return null
        val sign = sign(words, lexemes) ?: return null
        val result = switched(words, lexemes, ids, on = sign == Sign.WISH || sign == Sign.NONE)?.takeIf(::ofTheCar) ?: return null
        return if (sign in ASKED || (result as? Understanding.Run)?.let { Caution.risky(it.result) } == true) Exit.asked(result) else result
    }

    /** One thing by its name and no more than one verb, number or window: those have readers of their own. */
    private fun oneThing(words: List<Word>, lexemes: List<Lexeme>, ids: Set<String>): Boolean {
        val named = ids.any { it !in PARTS && !it.startsWith("at.") } || (ids.any { it in PARTS } && lexemes.any { feel(words, it) != null })
        val opens = ids.any { it in WINDOWS } && ids.none { it in AT_WINDOW }
        return named && !opens && forms.count(words.map { it.raw }) <= 1 && lexemes.none { it.number != null || it.any("ord.") }
    }

    /** [LESS]: "nie grzej fotela" may be about later too. */
    private enum class Sign { WISH, END, LESS, REFUSAL, NONE }

    /** What the words beside the things say; null when they say something else as well. */
    private fun sign(words: List<Word>, lexemes: List<Lexeme>): Sign? {
        val beside = lexemes.filter { !names(it) || "at.me" in it }.flatMap { l -> (l.from until l.to).map { words[it] to plain(l) } }
        val roles = lexicon.named.roles(beside.map { it.first }, SIGNS) { beside[it].second } ?: return null
        // "wyłącz nawiew bez chłodzenia" ends nothing by its "bez", "usuń szron" is no "usuń klimę".
        if (words.withIndex().any { (i, w) -> w.raw in WITHOUT && lexemes.any { it.to <= i && names(it) } }) return null
        val told = lexemes.any { it.any(GOES_ON) || "act.defog" in it }
        return if ("clears" in roles) Sign.END.takeIf { lexemes.none { "act.defog" in it } } else sign(roles, told, words.any { it.raw in MORE })
    }

    /** Says nothing of its own beside a sign. */
    private fun plain(l: Lexeme): Boolean = (l.soft && "is.q" !in l) || l.any(SMALL) || l.any(GOES_ON) || "at.me" in l

    /** [told]: the words name what the thing does; [more]: "więcej" is no "dość". */
    private fun sign(roles: Set<String>, told: Boolean, more: Boolean): Sign? {
        val nomore = "nomore" in roles
        return when {
            "end" in roles || ("refuse" in roles && nomore) -> Sign.END
            // "nie grzej już fotela"
            "cease" in roles -> (if (nomore) Sign.END else Sign.LESS).takeIf { told }
            "refuse" in roles -> Sign.REFUSAL
            nomore && ("wish" !in roles || more) -> null
            "wish" in roles -> Sign.WISH
            else -> Sign.NONE.takeIf { !told }
        }
    }

    private fun switched(words: List<Word>, lexemes: List<Lexeme>, ids: Set<String>, on: Boolean): Understanding? {
        if (ids.all { it == "obj.music" || it == "at.me" }) return Understanding.Run(if (on) ParseResult.Music else PAUSE, Via.FREE)
        val verb = if (on) forms.on else forms.off
        val cooling = words.any { COOLING.containsMatchIn(it.raw) } && ids.none { it in PARTS || it == "obj.fridge" }
        if (cooling) return read(listOf(verb, if (polish) "klimatyzację" else "кондиціонер"))
        val told = listOf(verb) + name(words, lexemes, ids)
        return if (told == words.map { it.raw }) null else read(told)
    }

    /** The thing as the driver called it, "ciepły fotel" as "ogrzewanie fotela". */
    private fun name(words: List<Word>, lexemes: List<Lexeme>, ids: Set<String>): List<String> {
        val from = lexemes.first(::names).from
        val feel = if (ids.any { it in HEATED }) null else lexemes.firstNotNullOfOrNull { feel(words, it) }
        val seated = ids.any { it in PARTS } && ids.none { (it in AT_WINDOW && it != "obj.heat") || it in Rear.GLASS }
        val name = lexemes.filter { l -> feel(words, l) == null && (names(l) || (l.from > from && l.any(SMALL))) && (seated || "at.me" !in l) }
        return listOfNotNull(feel) + name.flatMap { l -> (l.from until l.to).map { words[it].raw } }
    }

    /** "ciepły fotel" is wanted heated, "chłodne siedzenie" aired. */
    private fun feel(words: List<Word>, l: Lexeme): String? {
        val hits = lexicon.named.at(words, l.from).map { it.id }
        return when {
            "warmth" in hits || "act.heat" in l -> if (polish) "ogrzewanie" else "підігрів"
            "coolness" in hits || "act.cool" in l -> if (polish) "wentylację" else "вентиляцію"
            else -> null
        }
    }

    /** "stop" sounds like "stóp", but is no thing. */
    private fun names(l: Lexeme): Boolean = "act.stop" !in l && (l.any(THINGS) || l.any("mode.") || l.any("at."))

    private companion object {
        val HEATED = setOf("obj.heat", "obj.blow")
        val COOLING = Regex("^(chłodzeni|охолодженн)")
        val PAUSE = ParseResult.Media("pause")
        val ASKED = setOf(Sign.NONE, Sign.REFUSAL, Sign.LESS)
        val MORE = setOf("więcej", "більше")
        val WITHOUT = setOf("bez", "без")
        val GOES_ON = setOf("act.heat", "act.cool")
        val SIGNS = setOf("wish", "end", "clears", "cease", "refuse", "nomore", "warmth", "coolness")
        val SMALL = setOf("prep", "is.pron", "unit.to")
        val WINDOWS = setOf("obj.window", "obj.windows")
        val AT_WINDOW = setOf("obj.heat", "obj.fan", "obj.blow", "obj.hud", "act.defog")

        /** Words that only say of which thing or where. */
        val PARTS = setOf(
            "obj.car", "obj.here", "obj.window", "obj.windows", "obj.mode", "obj.seat", "obj.seats", "obj.body", "obj.wheel", "obj.mirrors",
            "obj.glass", "obj.feet", "obj.face", "obj.battery",
        )
        val THINGS = PARTS + setOf(
            "obj.ac", "obj.fan", "obj.heat", "obj.blow", "obj.massage", "obj.lights", "obj.lamp", "obj.cabin", "obj.drl", "obj.ambient",
            "obj.hazard", "obj.logo", "obj.inner", "obj.outer", "obj.music", "obj.hotspot", "obj.sentry", "obj.fridge", "obj.hud",
            "obj.screen", "obj.cluster", "obj.split", "obj.nav", "act.defog",
        )
    }
}

private val SWITCHED = setOf(ParseResult.Media("pause"), ParseResult.Music, ParseResult.CloseNavigator, ParseResult.OpenNavigator)

private fun ofTheCar(u: Understanding): Boolean = when (u) {
    is Understanding.Run -> ofTheCar(u.result)
    is Understanding.Confirm -> ofTheCar(u.result)
    is Understanding.Which -> true
    else -> false
}

private fun ofTheCar(r: ParseResult): Boolean = Results.commands(r).isNotEmpty() || r in SWITCHED || r is ParseResult.AppAction ||
    r is ParseResult.Volume || r is ParseResult.RelativeTemp || r is ParseResult.Step
