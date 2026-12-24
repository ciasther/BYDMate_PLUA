package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget

/**
 * What the climate does too much or too little: "klima za zimna" wants it warmer, unlike "zimno mi".
 * Read only when nothing else is said.
 */
internal class Complaint(private val lexicon: Lexicon) {

    fun read(words: List<Word>, lexemes: List<Lexeme>): Understanding? {
        if (lexemes.any { it.number != null || "part.outside" in it}) return null
        val plain = words.indices.map { i -> lexemes.first { i in it.from until it.to }.let { it.soft || it.any(SMALL) || it.any(DEVICE) || it.any(ELSEWHERE) } }
        val roles = lexicon.named.roles(words, ROLES, plain::get)?.takeIf { it.isNotEmpty() } ?: return null
        // "обдув ледь ледь" is how much, "ледь холодить" a complaint.
        if (lexemes.any { "amt.min" in it } && roles.none { it in MOVES }) return null
        if (denied(roles)) return Understanding.None
        if (wished(words, roles)) return null
        val remedy = Fault(roles, lexemes.flatMapTo(HashSet()) { it.ids }).remedy() ?: return null
        return if (roles.any { it in DEGREES }) Understanding.Run(remedy, Via.FREE) else Understanding.Confirm(remedy, Via.FREE)
    }

    /** "klima nie jest za zimna" is no complaint. */
    private fun denied(roles: Set<String>): Boolean = "nope" in roles && "told" !in roles && roles.any { it in DEGREES }

    /** "niech mi dmucha na twarz" is a wish. */
    private fun wished(words: List<Word>, roles: Set<String>): Boolean =
        "nope" !in roles && words.indices.any { i -> lexicon.named.at(words, i).any { it.id == "let" } }

    private companion object {
        val DEVICE = setOf("obj.ac", "obj.fan", "obj.temp", "obj.heat", "obj.blow")
        val ELSEWHERE = setOf("obj.seat", "obj.wheel", "at.passenger")
        val SMALL = setOf("prep", "is.pron", "obj.car", "obj.here", "at.me", "is.so")
        val MOVES = setOf("chills", "heats", "blows", "flows")
        val DEGREES = setOf("over", "under", "fewer")
        val ROLES = DEGREES + setOf("so", "chills", "heats", "blows", "freezes", "flows", "coldair", "hotair", "high", "low", "loud", "nope", "told", "atme", "works", "cooling", "warming")
    }
}

/** The parts the words of a complaint play ([roles]) and what it is about ([ids]). */
private class Fault(private val roles: Set<String>, private val ids: Set<String>) {
    private val device = ids.any { it in setOf("obj.ac", "obj.fan", "obj.heat", "obj.blow") }

    private companion object {
        val AIR = setOf("blows", "flows")
        val VERBS = setOf("chills", "heats", "blows")
    }

    fun remedy(): ParseResult? = when {
        "told" in roles && !excessive -> null
        "obj.wheel" in ids || "obj.seat" in ids || "at.passenger" in ids -> seat()
        else -> temperature() ?: blowing()
    }

    private val excessive: Boolean get() = roles.any { it == "over" || it == "so" || it == "fewer" } || ("atme" in roles && ("nope" in roles || (AIR.any { it in roles } && "told" !in roles)))

    /** 1 for too much, -1 for too little, 0 when nothing says so. */
    private fun degree(implied: Boolean): Int = when {
        "under" in roles || ("nope" in roles && !excessive && VERBS.any { it in roles }) -> -1
        excessive || implied -> 1
        else -> 0
    }

    private val airy: Boolean get() = device || "blows" in roles || "flows" in roles
    private val much: Boolean get() = roles.any { it == "over" || it == "under" || it == "fewer" }

    private fun cold(): Boolean = "chills" in roles || "freezes" in roles || (much && "cooling" in roles) || ("coldair" in roles && (airy || "fewer" in roles))

    private fun hot(): Boolean = "heats" in roles || (much && "warming" in roles) || ("hotair" in roles && (airy || "fewer" in roles))

    private fun temperature(): ParseResult? {
        val low = cold() || ("obj.temp" in ids && "low" in roles)
        val high = hot() || ("obj.temp" in ids && "high" in roles)
        val degree = degree(implied = "chills" !in roles && "heats" !in roles)
        return if (low == high || degree == 0) null else ParseResult.RelativeTemp(if (low) degree else -degree)
    }

    private fun blowing(): ParseResult? {
        val measured = "high" in roles || "low" in roles || "hotair" in roles || "coldair" in roles
        val degree = if (measured || !(device || "blows" in roles)) 0 else degree(implied = "loud" in roles)
        return if (degree == 0) null else if ("atme" in roles && "nope" in roles) ParseResult.Command(listOf("吹脚")) else ParseResult.Step(StepTarget.FAN, -degree)
    }

    /** "fotel za mocno grzeje", "kierownica słabo grzeje" */
    private fun seat(): ParseResult? {
        val degree = degree(implied = false)
        val hers = "at.passenger" in ids
        val target = when {
            degree == 0 || "nope" in roles -> null
            "obj.wheel" in ids -> StepTarget.WHEEL_HEAT.takeIf { "heats" in roles }
            "heats" in roles -> if (hers) StepTarget.SEAT_HEAT_PASSENGER else StepTarget.SEAT_HEAT_DRIVER
            "obj.seat" in ids && ("chills" in roles || "blows" in roles) -> if (hers) StepTarget.SEAT_VENT_PASSENGER else StepTarget.SEAT_VENT_DRIVER
            else -> null
        }
        return target?.let { ParseResult.Step(it, -degree) }
    }
}
