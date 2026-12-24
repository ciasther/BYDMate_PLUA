package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack

/** From what was heard to plain words: put right, without courtesy and reasons, the verbs as commands; and back to how sure it is. Pure. */
internal class Utterance(
    private val lexicon: Lexicon,
    private val reader: WordReader,
    private val mishearing: Mishearing,
    private val forms: VerbForms,
    exit: Exit,
) {
    private val pack = lexicon.pack
    private val half = if (pack == VoiceLangPack.UK) "наполовину" else "do połowy"
    private val glued = Glued(lexicon, reader, mishearing::known)
    private val grievance = Grievance(lexicon, reader)
    private val frills = Frills(lexicon, reader)
    private val added = Afterthought(lexicon, reader)
    private val reason = Reason(lexicon, reader)
    private val fact = Fact(lexicon, reader)
    private val lasting = Lasting(lexicon, reader)
    private val putOff = PutOff(lexicon, reader)
    private val judge = Judge(lexicon, reader, mishearing, forms, exit)
    private val series = Series(lexicon, reader, judge::of)

    fun read(text: String): Understanding {
        val halves = text.split(PAUSE).map { judge.slips.marked(glued.apart(mishearing.switchedOn(pack.tokens(it)))) }.filter { it.isNotEmpty() }
        val paused = halves.drop(1).mapTo(HashSet()) { it[0] }
        val told = Manner.plain(Aside.without(mishearing.switchedOn(halves.flatten())), half, reader::opens) { reader.heats(it) }
        Manner.most(told, judge::of)?.let { return it }
        glued.switchedOn(told)?.let { return Exit.asked(wished(it, paused)) }
        Backdrop.begged(told)?.let { return Exit.offered(judge.of(it)) }
        Aside.unsure(told)?.let { return Exit.offered(judge.of(it)) }
        return Aside.due(told, forms.plea::turns)?.let { Exit.asked(judge.of(it)) } ?: wished(told, paused)
    }

    /** The command alone wins over all that is said around it: the complaint, the thanks, the reason. */
    private fun wished(told: List<String>, paused: Set<String>): Understanding =
        timed(told, paused) ?: blown(told, paused) ?: lasting.without(told)?.let { Exit.asked(wished(it, paused)) } ?: (reason.out(told, paused) ?: added.except(told))?.let { wished(it, paused) } ?: told(told, paused) ?: plain(told, paused)

    /** What is to be done always, or at another time, is not done now. */
    private fun timed(told: List<String>, paused: Set<String>): Understanding? {
        val always = Standing.without(told, paused, frills.starts(told))?.let(judge::of)
        if (always?.acts() == true) return Exit.unsupported("rule_add")
        val put = putOff.of(told, paused) ?: return null
        val wish = wished(put.rest, put.paused)
        return when {
            put.waits == Waits.NOW || wish == Exit.unsupported("later") -> wish.takeIf { it != Understanding.None }
            !wish.acts() || (!put.ordered && wish !is Understanding.Run) -> null
            else -> if (put.waits == Waits.MAYBE) Exit.offered(wish) else Exit.unsupported("later")
        }
    }

    /** What is told ahead of a command never changes it: see [Weighed]. */
    private fun told(told: List<String>, paused: Set<String>): Understanding? {
        val cut = fact.split(told, paused) ?: return null
        val first = judge.of(cut.before)
        val only = cut.sure || (cut.closed && first.idle())
        val wish = wished(cut.wish, paused)
        return if (only && wish != Understanding.None) wish else Weighed(cut, first, wish).over(plain(told, paused))
    }

    private fun plain(told: List<String>, paused: Set<String>): Understanding {
        val said = changed(told) ?: sequenceOf(frills.without(told), grievance.without(told), backdrop(told)).mapNotNull { it?.let { bare -> bared(bare, paused) } }.firstOrNull { it != Understanding.None }
            ?: series.of(told, paused) ?: Manner.loud(told, judge::of) ?: judge.of(told)
        return if (Exit.titled(said)) untitled(told, paused) ?: said else said
    }

    /** "włącz muzykę, słońce świeci mi w oczy": what follows the pause is no title when the command is whole without it. */
    private fun untitled(told: List<String>, paused: Set<String>): Understanding? {
        val wish = told.take(told.indices.firstOrNull { it > 1 && told[it] in paused } ?: return null)
        val more = told.indices.any { it >= wish.size && frills.starts(told)(it) }
        return if (more || !frills.whole(wish)) null else judge.of(wish).takeIf { it is Understanding.Run && !Exit.titled(it) }
    }

    /** "za mocno wieje, włącz radio" is two wishes. */
    private fun blown(told: List<String>, paused: Set<String>): Understanding? =
        fact.blown(told)?.let { (felt, wish) -> wished(wish, paused).let { Several.join(listOf(judge.of(felt), it)) ?: it } }

    /** Null when nothing said beside the command puts it off or takes its place. */
    private fun changed(told: List<String>): Understanding? =
        added.waits(told)?.let(judge::of)?.takeIf { it != Understanding.None }?.let { Exit.unsupported("later") }
            ?: added.instead(told)?.let(judge::of)?.takeIf { it is Understanding.Run }

    /** Only what is done without asking needs no better reason. */
    private fun backdrop(told: List<String>): List<String>? =
        Backdrop.without(told, frills.starts(told), frills.others(told))?.takeIf { said -> judge.of(said).let { it is Understanding.Run && !Caution.risky(it.result) } }

    private fun bared(told: List<String>, paused: Set<String>): Understanding {
        val wish = grievance.without(told) ?: told
        return series.of(wish, paused) ?: Manner.loud(wish, judge::of) ?: judge.of(wish)
    }

    private companion object {
        /** Not the comma of "21,5". */
        val PAUSE = Regex("[,.;:!?](?!\\d)")
    }
}

internal fun WordReader.opens(tokens: List<String>): Boolean = read(words(tokens)).any { "act.open" in it }

private fun WordReader.heats(tokens: List<String>): Boolean = read(words(tokens)).let { l -> l.any { "act.heat" in it || "obj.heat" in it } }

/** Something for the car to do. */
private fun Understanding.acts(): Boolean = this != Understanding.None && !Exit.answers(this) && !Exit.stops(this)

/** No wish: nothing at all, "mi się nie chce", or a guess at the music from "nie lubię hałasu". */
private fun Understanding.idle(): Boolean = when (this) {
    Understanding.None -> true
    is Understanding.Run -> result == ParseResult.Cancel
    is Understanding.Confirm -> result is ParseResult.Media || result is ParseResult.Volume
    else -> false
}

/** A command with something told ahead of it: [alone] is the command by itself, [first] what the rest comes to. Pure. */
private class Weighed(private val cut: Told, private val first: Understanding, private val alone: Understanding) {

    /** [whole], what all the words come to, if the rest adds nothing to it but a wish of its own; else the command is offered. */
    fun over(whole: Understanding): Understanding {
        if (alone is Understanding.Which || (whole is Understanding.Which && alone is Understanding.Run)) return Exit.offered(alone)
        val said = result(whole) ?: return whole
        val wish = result(alone) ?: return if (cut.numbered && whole is Understanding.Run) Exit.offered(whole) else whole
        val both = if (cut.numbered || Exit.titled(first)) null else Several.join(listOf(first, alone))?.let(::result)
        return if (said == wish || said == both || Exit.answers(whole)) whole else Exit.offered(alone)
    }

    private fun result(u: Understanding): ParseResult? = (u as? Understanding.Run)?.result ?: (u as? Understanding.Confirm)?.result
}
