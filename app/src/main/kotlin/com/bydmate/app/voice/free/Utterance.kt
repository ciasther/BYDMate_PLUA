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
    private val and = if (pack == VoiceLangPack.UK) "і" else "i"
    private val glued = Glued(lexicon, reader, mishearing::known)
    private val grievance = Grievance(lexicon, reader)
    private val frills = Frills(lexicon, reader)
    private val added = Afterthought(lexicon, reader)
    private val reason = Reason(lexicon, reader)
    private val fact = Fact(lexicon, reader)
    private val lasting = Lasting(lexicon, reader)
    private val putOff = PutOff(lexicon, reader)
    private val judge = Judge(lexicon, reader, mishearing, forms, exit, frills::whole)
    private val interjection = Interjection(frills, judge::of)
    private val question = LastQuestion(reader, putOff, judge::of)
    private val regrouped = Regrouped(lexicon, reader, and)
    private val beside = Beside(lexicon, reader, judge::of)
    private val kept = Kept(lexicon, reader, judge::of)
    private val whose = Whose(lexicon, reader)
    private val apart = Apart(lexicon, reader, and, judge::of)
    private val series = Series(lexicon, reader, and, apart::of)

    fun read(text: String): Understanding {
        Reworded.hesitant(text)?.let { wish -> return read(wish).offered() }
        val halves = text.split(PAUSE).map { judge.slips.marked(glued.apart(mishearing.switchedOn(pack.tokens(it)))) }.filter { it.isNotEmpty() }
        val pauses = halves.drop(1).mapTo(HashSet()) { it[0] }
        val paused = regrouped.pauses(halves.flatten(), pauses)
        val heard = interjection.halfway(Aside.without(mishearing.switchedOn(halves.flatten(), paused)), half)
        interjection.stays(heard)?.let { return it }
        val revoked = interjection.revoked(heard)
        if (revoked != null && !interjection.halts(revoked)) return Understanding.Run(ParseResult.Cancel, Via.FREE)
        return beside.of(revoked ?: heard, paused).let { kept.read(it.tokens, it.paused, ::ordered) }
    }

    private fun ordered(heard: List<String>, paused: Set<String>): Understanding {
        val said = whose.without(heard)
        val told = Manner.plain(interjection.without(said, paused), half, reader::opens) { reader.heats(it) }
        Manner.most(told, judge::of)?.let { return it }
        glued.switchedOn(told)?.let { return Exit.asked(wished(it, paused)) }
        (Backdrop.begged(told) ?: Aside.unsure(told))?.let { return Exit.offered(judge.of(it)) }
        return Aside.due(told, forms.plea::turns)?.let { Exit.asked(judge.of(it)) } ?: question.behind(told, paused) { wished(it, paused) } ?: question.beside(told, paused) { wished(it, paused) } ?: wished(told, paused)
    }

    /** The command alone wins over all that is said around it: the complaint, the thanks, the reason. */
    private fun wished(told: List<String>, paused: Set<String>): Understanding {
        val wish = timed(told, paused) ?: blown(told, paused) ?: lasting.without(told)?.let { Exit.asked(wished(it, paused)) } ?: (reason.out(told, paused) ?: added.except(told))?.let { wished(it, paused) } ?: apart.behind(told, paused, ::wished) ?: regrouped.of(told, paused).let { Leading(reader.named(it.tokens, lexicon), it.paused, pack, and).read() }.let { led -> led.settled(told(led.tokens, led.paused) ?: plain(led.tokens, led.paused)) }
        // A time was said beside the command: whatever the words come to, it is not done at once.
        return if (wish.acts() && putOff.of(told, paused)?.late == true) Exit.asked(wish) else wish
    }

    /** What is to be done always, or at another time, is not done now. */
    private fun timed(told: List<String>, paused: Set<String>): Understanding? {
        val always = Standing.without(told, paused, frills.starts(told))?.let(judge::of)
        if (always?.acts() == true) return Exit.unsupported("rule_add")
        val put = putOff.of(told, paused) ?: return null
        val wish = wished(put.rest, put.paused)
        return when {
            put.waits == Waits.NOW || wish == Exit.unsupported("later") -> wish.takeIf { it != Understanding.None }
            // "скіки за неділю проїхав з понеділка"
            Exit.answers(wish) && !put.ordered -> wish.takeIf { reader.asks(told) && judge.of(told) == Understanding.None }
            !wish.acts() || (!put.ordered && wish !is Understanding.Run) -> null
            else -> if (put.waits == Waits.MAYBE) Exit.offered(wish).takeIf { it != Understanding.None } ?: Exit.unsupported("later") else Exit.unsupported("later")
        }
    }

    /** What is told ahead of a command never changes it: see [Weighed]. */
    private fun told(told: List<String>, paused: Set<String>): Understanding? {
        val cut = fact.split(told, paused) ?: return fact.behind(told, paused)?.let { why -> why.read { wished(it, paused.without(told, why.wish)) } }?.takeIf { it.acts() }
        fact.seated(cut, paused)?.let(judge::of)?.takeIf { it.acts() && Exit.result(it) != Exit.result(judge.of(cut.wish)) }?.let { return Exit.asked(it) }
        val first = judge.of(cut.before)
        val only = cut.sure || (cut.closed && first.idle())
        val wish = wished(cut.wish, paused)
        return if (only && wish != Understanding.None) wish else Weighed(cut, first, wish).over(plain(told, paused))
    }

    private fun plain(heard: List<String>, paused: Set<String>): Understanding {
        val list = reader.listed(heard, paused, and)
        if (list != heard && reader.strays(list, paused)) return apart.of(list).offered()
        val told = reader.opposed(list, paused, if (pack == VoiceLangPack.UK) "а" else "a")
        val said = changed(told) ?: sequenceOf(frills.without(told), grievance.without(told), backdrop(told)).mapNotNull { it?.let { bare -> judge.sure(bared(bare, paused), told) } }.firstOrNull { it != Understanding.None }
            ?: series.of(told, paused) ?: Manner.loud(told, judge::of) ?: apart.of(told).let { if (list != heard && told.indices.count(frills.starts(told)) > 1) it.offered() else it }
        return if (Exit.titled(said)) apart.untitled(told, paused) ?: said else said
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

/** The pauses of [told] left in [kept]: "підігрій заднє скло, скло запітніло" pauses only at the second "скло". */
private fun Set<String>.without(told: List<String>, kept: List<String>): Set<String> =
    told.getOrNull(kept.zip(told).takeWhile { (a, b) -> a == b }.size)?.let { this - it } ?: this

private fun WordReader.named(tokens: List<String>, lexicon: Lexicon): NamedWords = words(tokens).let { NamedWords(it, read(it), lexicon.named, lexicon.pack) }

internal fun WordReader.opens(tokens: List<String>): Boolean = read(words(tokens)).any { "act.open" in it }

private fun WordReader.asks(tokens: List<String>): Boolean = read(words(tokens)).any { "is.q" in it }

private fun WordReader.heats(tokens: List<String>): Boolean = read(words(tokens)).let { l -> l.any { "act.heat" in it || "obj.heat" in it } }

/** Something for the car to do. */
internal fun Understanding.acts(): Boolean = this != Understanding.None && !Exit.answers(this) && !Exit.stops(this)

/** At most a question, when it is something to do. */
internal fun Understanding.offered(): Understanding = if (acts()) Exit.asked(this) else this

/** No wish: nothing at all, "mi się nie chce", or a guess at the music from "nie lubię hałasu". */
private fun Understanding.idle(): Boolean = when (this) {
    Understanding.None -> true
    is Understanding.Run -> result == ParseResult.Cancel
    is Understanding.Confirm -> result is ParseResult.Media || result is ParseResult.Volume
    else -> false
}

/** A command with something told ahead of it: [alone] is the command by itself, [first] what the rest comes to. Pure. */
private class Weighed(private val cut: Told, private val first: Understanding, private val alone: Understanding) {

    /** What is a question already stays one. */
    private val offered: Understanding get() = if (alone is Understanding.Run) Exit.offered(alone) else alone

    /** "падає сніг, розблокуй машину": the snow is told, no mode is wanted. */
    private val weather: Boolean = first is Understanding.Confirm && cut.closed && cut.before.any(Cause::weather) && result(alone) != null

    /** What to do, given what [whole] the words come to. */
    fun over(whole: Understanding): Understanding = if (weather && result(whole) != result(alone)) Exit.asked(alone) else counted(whole)

    /** [whole], what all the words come to, if the rest adds nothing to it but a wish of its own; else the command is offered. */
    private fun counted(whole: Understanding): Understanding {
        if (alone is Understanding.Which || (whole is Understanding.Which && alone is Understanding.Run)) return offered
        val said = result(whole) ?: return whole
        val wish = result(alone) ?: return if (cut.numbered && whole is Understanding.Run) Exit.offered(whole) else whole
        val both = if (cut.numbered || Exit.titled(first)) null else Several.join(listOf(first, alone))?.let(::result)
        return if (said == wish || said == both || Exit.answers(whole)) whole else offered
    }

    private fun result(u: Understanding): ParseResult? = (u as? Understanding.Run)?.result ?: (u as? Understanding.Confirm)?.result
}
