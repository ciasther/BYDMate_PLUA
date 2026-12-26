package com.bydmate.app.voice.free

import com.bydmate.app.voice.ChoiceOption
import com.bydmate.app.voice.NEVER_SUGGESTED_COMMANDS
import com.bydmate.app.voice.Near
import com.bydmate.app.voice.NluParser
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceDictionary
import com.bydmate.app.voice.VoiceLangPack
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceTailCommands

/**
 * What a Polish or Ukrainian driver means, in the words the driver chose: the built-in dictionary first,
 * then the lexicon of concepts, then near misses of the recognizer. Local and pure; other languages get
 * [Understanding.None]. Opening, unlocking and driving stay behind the gates of the dispatcher.
 */
internal class LocalUnderstanding(private val names: () -> KnownNames = { KnownNames.NONE }) {

    /** Never throws. [memory]: what the previous turn of this session did, null when nothing or too old. */
    fun understand(text: String, language: VoiceLanguage, memory: TurnMemory? = null): Understanding = runCatching {
        val pack = VoiceLangPack.of(language)?.takeIf { language.localOnly }
        val lexicon = pack?.let(Lexicon::of)
        val dictionary = pack?.let(NluParser::dictionary)
        if (lexicon == null || dictionary == null) return@runCatching Understanding.None
        val said = Polite(lexicon).plain(Reworded.greeted(text))
        Asker.answered(said, Slip(memory) { words, last -> Turn(lexicon, dictionary, names(), last).read(words) }.of(said))
    }.getOrDefault(Understanding.None)

    companion object {
        /** True when a word of [text] in the script of [language] means something in it; [verb]: only a wish or a verb counts. */
        fun knowsWord(text: String, language: VoiceLanguage, verb: Boolean = false): Boolean {
            val lexicon = VoiceLangPack.of(language)?.let(Lexicon::of) ?: return false
            val reader = WordReader(lexicon)
            return reader.read(reader.words(lexicon.pack.tokens(text))).any { if (verb) it.any("act.") || "is.want" in it else it.known }
        }
    }
}

/** One utterance on its way through the readers, from the surest to the boldest. */
private class Turn(
    private val lexicon: Lexicon,
    private val dictionary: VoiceDictionary,
    names: KnownNames,
    private val memory: TurnMemory?,
) {
    private val pack = lexicon.pack
    private val phrases = lexicon.phraseIndex
    private val own = OwnWords(lexicon, dictionary.vocabulary, names)
    private val called = Called(lexicon, names)
    private val named = Named(lexicon, names, own::known)
    private val sentences = SentenceReader(ClauseReader(phrases, lexicon.senses, own), lexicon)
    private val reader = WordReader(lexicon)
    private val mishearing = Mishearing(lexicon, dictionary.vocabulary)
    private val nearest = Nearest(lexicon, dictionary, reader)
    private val forms = VerbForms.of(pack)
    private val wish = PlainWish(lexicon, forms, ::read)
    private val complaint = Complaint(lexicon)
    private val exit = Exit(Brake(lexicon), WeakSign(lexicon), Kernel(lexicon, forms, ::read), { words, lexemes -> first(words, lexemes) ?: complaint.read(words, lexemes) }, reader, ::read)

    /** The utterance at every depth of reading it. */
    private inner class Heard(val tokens: List<String>, val spoken: List<String>) {
        val words = reader.words(tokens)
        val lexemes = reader.read(words)
        val forUs = !sentences.notForUs(words, lexemes, memory != null)
        val reading = sentences.read(words, lexemes, memory?.result)

        /** What [reading] comes to when every word of it is understood. */
        val clear: Understanding? = reading?.takeIf { it.unknown == 0 }?.let(Outcome::of)

        /** Nothing certain yet, so a name may be among the words. */
        val nameless: Boolean = clear == null || (clear is Understanding.Confirm && clear.result is ParseResult.NavigateSearch)

        /** The wish inside a longer speech. */
        val drawn: Understanding? by lazy { sentences.drawn(words, lexemes)?.let(Outcome::of) }
    }

    fun read(text: String): Understanding {
        if (Reworded.leaves(text)) return Understanding.None
        val put = Reworded.of(text, pack == VoiceLangPack.UK, alone = memory == null)
        val short = After(lexicon, reader)
        if (memory != null && short.unclear(pack.tokens(put), memory.result)) return Understanding.None
        val after = memory?.let { short.read(pack.tokens(put), it.result) }
        if (after != null) return Understanding.Run(after, Via.CONTEXT)
        val said = utterance(put)
        return when {
            Reworded.asksHow(text) && plays(said) -> Understanding.None
            memory != null && After.corrects(pack.tokens(put), memory.result, said) -> Understanding.Run((said as Understanding.Confirm).result, said.via)
            else -> said
        }
    }

    private fun utterance(text: String): Understanding {
        if (called.refused(reader.words(pack.tokens(text.substringBefore(','))))) return Understanding.None
        // "otwórz Mapy i nawigacja": the whole name comes before its parts.
        return called.app(reader.words(pack.tokens(text)))?.let { Understanding.Run(it, Via.FREE) } ?: Utterance(lexicon, reader, mishearing, forms, exit).read(text)
    }

    /** What the words come to before [Brake] has its say. */
    private fun read(tokens: List<String>): Understanding {
        val words = reader.words(tokens)
        val spoken = pack.words(tokens.joinToString(" ", transform = lexicon::common))
        val lexemes = reader.read(words)
        sure(words, lexemes, spoken)?.let { return it }
        val heard = Heard(tokens, spoken)
        val hit = if (heard.nameless) named.read(words, lexemes, memory?.result) else null
        if (hit?.trust == Trust.SURE) return Understanding.Run(hit.result, Via.FREE)
        val read = (free(heard) ?: if (heard.forUs) guess(heard) else heard.drawn) ?: Understanding.None
        val settled = called.orUnknownRule(words, topic(phrases, words, lexemes, read) ?: read)
        return hit?.over(settled, heard.forUs, mishearing.glued(hit.app)) ?: settled
    }

    private fun sure(words: List<Word>, lexemes: List<Lexeme>, spoken: List<String>): Understanding? =
        called.named(words) ?: first(words, lexemes) ?: refused(lexemes) ?: complaint.read(words, lexemes) ?: exact(spoken, dictionary, pack)
            ?: Courtesies.read(words, lexemes, lexicon)?.let { Understanding.Run(it, Via.FREE) } ?: wish.read(words, lexemes)
            ?: called.app(words)?.let { Understanding.Run(it, Via.FREE) }

    /** Several clauses, then a destination, then one clause. */
    private fun free(heard: Heard): Understanding? {
        if (heard.clear != null && requireNotNull(heard.reading).clauses > 1) return heard.clear
        val tail = if (heard.forUs) VoiceTailCommands.parse(heard.tokens, pack, dictionary.vocabulary)?.let(own::known) else null
        return if (tail is ParseResult.NavigateSearch) place(heard, tail) else tail?.let { Understanding.Run(it, Via.FREE) } ?: heard.clear
    }

    /** A destination, unless its words are none or go on with another wish. */
    private fun place(heard: Heard, goal: ParseResult.NavigateSearch): Understanding = when {
        OwnWords.noPlace(heard.lexemes) -> heard.clear ?: guess(heard)
        OwnWords.goesOn(heard.lexemes) -> heard.clear ?: heard.drawn ?: Understanding.Confirm(goal, Via.FREE)
        else -> Understanding.Run(goal, Via.FREE)
    }

    /** What must win over the dictionary: "cofnij to" is not "cofnij". */
    private fun first(words: List<Word>, lexemes: List<Lexeme>): Understanding? {
        phrases.find(words, lexemes, PhraseMode.FIRST)?.takeIf { it.extra == 0 }?.let {
            val said = Understanding.Run(it.result, Via.FREE)
            return if (Caution.risky(it.result) || Results.commands(it.result).any(Opening::ajar)) Exit.asked(said) else said
        }
        if (lexemes.any { "is.revoke" in it } && lexemes.all { it.soft || "is.revoke" in it }) return Understanding.Run(ParseResult.Undo, Via.FREE)
        val back = lexemes.any { "is.back" in it } && lexemes.all { it.soft || "is.back" in it || "join" in it }
        if (!back) return null
        val opposite = memory?.let { Opposite.of(it.result) } ?: return Understanding.None
        return if (Caution.risky(opposite)) Understanding.Confirm(opposite, Via.CONTEXT) else Understanding.Run(opposite, Via.CONTEXT)
    }

    /** What takes itself back or only ends a movement: no other reader may find a wish in it. */
    private fun refused(lexemes: List<Lexeme>): Understanding? = when {
        Halt.stills(lexemes) -> stopped(Halt.read(emptyList(), memory?.result)).takeIf { it != Understanding.None }
        Correction.callsOff(lexemes) -> Understanding.Run(ParseResult.Cancel, Via.FREE)
        !Halt.ends(lexemes) -> null
        else -> stopped(Halt.read(lexemes, memory?.result))
    }

    private fun guess(heard: Heard): Understanding {
        val near = nearest.of(heard.spoken, heard.words, heard.lexemes)
        val guessed = slipped(heard)
        if (near is Near.Run) return Outcome.near(near.result, guessed)
        if (heard.lexemes.count { !it.known } > 1 || guessed == null) heard.drawn?.let { return it }
        VoiceTailCommands.parse(heard.tokens, pack, dictionary.vocabulary, approx = true)?.let { return Understanding.Confirm(own.known(it), Via.NEAR) }
        VoiceTailCommands.parseApp(heard.tokens, pack, dictionary.vocabulary)?.let { return Understanding.Run(own.known(it), Via.FREE) }
        return guessed ?: heard.reading?.let(Outcome::of) ?: when {
            near !is Near.Ask || !nearest.offers(near, heard.words, heard.lexemes) -> Understanding.None
            near.result is ParseResult.Choice -> Understanding.Which(near.result.options, Via.NEAR)
            else -> Understanding.Confirm(near.result, Via.NEAR)
        }
    }

    /** The utterance with its unknown words taken for the nearest concepts. */
    private fun slipped(heard: Heard): Understanding? {
        val slipped = reader.read(heard.words, approx = true)
        return if (slipped.any { it.approx }) sentences.read(heard.words, slipped, memory?.result)?.let(Outcome::of) else null
    }

    private companion object {
        fun stopped(sense: Sense?): Understanding =
            (sense as? Sense.Do)?.let { Understanding.Run(it.result, Via.FREE) } ?: Understanding.None
    }
}

/** What a reading comes to: done at once, asked about, or nothing. */
private object Outcome {
    private const val MANY_UNKNOWN = 2
    private const val UNKNOWN_SHARE = 3

    /** Too many unknown words are nothing at all. */
    fun of(reading: Reading): Understanding? {
        val via = if (reading.leaned) Via.CONTEXT else Via.FREE
        if (reading.unknown >= MANY_UNKNOWN && reading.unknown * UNKNOWN_SHARE >= reading.meaningful) return null
        return when (val sense = reading.sense) {
            null -> null
            is Sense.Pick -> Understanding.Which(sense.options, via)
            is Sense.Number -> Understanding.HowMuch(sense.slot)
            is Sense.Do -> if (sure(sense, reading)) Understanding.Run(sense.result, via) else Understanding.Confirm(sense.result, via)
        }
    }

    private fun sure(sense: Sense.Do, reading: Reading): Boolean {
        val clear = reading.unknown == 0 && !reading.approx
        return sense.result is ParseResult.Unsupported || (clear && (harmless(sense.result) || (!sense.ask && !Caution.risky(sense.result))))
    }

    /** An answer moves nothing: better a needless one than "did you mean". */
    private fun harmless(result: ParseResult): Boolean = result is ParseResult.Ask || result is ParseResult.Unsupported

    /** What a question is only about: "jak jechać oszczędnie" is no wish to change the drive mode, "czy pod górę" may be one. */
    fun about(result: ParseResult, lexemes: List<Lexeme>, clear: Boolean): Understanding? {
        val first = lexemes.firstOrNull { !it.soft }?.ids.orEmpty()
        val risky = Caution.risky(result)
        val question = ("is.q" in first || "is.if" in first) && Results.commands(result).isNotEmpty()
        return when {
            risky && "is.q" in first -> null
            clear && !risky && !question -> Understanding.Run(result, Via.FREE)
            else -> Understanding.Confirm(result, Via.FREE)
        }
    }

    /** A dictionary phrase a slip away; asked about when the words themselves come to something else. */
    fun near(result: ParseResult, guessed: Understanding?): Understanding = when {
        result is ParseResult.Choice -> Understanding.Which(result.options, Via.NEAR)
        guessed is Understanding.Confirm && guessed.result != result -> guessed
        else -> Understanding.Run(result, Via.NEAR)
    }
}

/** What is asked about however clear the words are. */
internal object Caution {
    private val SENTRY_OFF = ResultCode.parse("ACTION:sentry_off")

    /** Never done on own words alone: unlocking, trunks, drive modes, the spoiler, daytime lights off. */
    private val ALWAYS_ASKED: Set<String> = NEVER_SUGGESTED_COMMANDS + "尾翼自动模式"

    /** Locking too when the words had to be mended: a lost prefix makes it out of unlocking. */
    private val ASKED_WHEN_MENDED = ALWAYS_ASKED + "车门上锁"

    fun risky(result: ParseResult, commands: Set<String> = ALWAYS_ASKED): Boolean = Results.commands(result).any { it in commands } ||
        result == SENTRY_OFF || (result as? ParseResult.Sequence)?.parts.orEmpty().any { risky(it, commands) }

    fun mended(u: Understanding): Understanding =
        if (u is Understanding.Run && risky(u.result, ASKED_WHEN_MENDED)) Understanding.Confirm(u.result, u.via) else u
}

/** What a question no other reader is sure of is about; asked unless every word is accounted for. */
private fun topic(phrases: SetPhrases, words: List<Word>, lexemes: List<Lexeme>, read: Understanding): Understanding? {
    val asks = lexemes.any { "is.q" in it || "is.if" in it }
    val unsure = read == Understanding.None || (read is Understanding.Confirm && (asks || read.result is ParseResult.Ask))
    val hit = (if (unsure) phrases.find(words, lexemes, PhraseMode.ABOUT) else null) ?: return null
    val result = Tires.named(hit.result, lexemes)
    return Outcome.about(result, lexemes, clear = hit.extra == 0 && asks)
}

private fun exact(spoken: List<String>, dictionary: VoiceDictionary, pack: VoiceLangPack): Understanding? {
    if (spoken.isEmpty()) return null
    val result = NluParser.exact(spoken, dictionary, pack) ?: return null
    return if (result is ParseResult.Choice) Understanding.Which(result.options, Via.EXACT) else Understanding.Run(result, Via.EXACT)
}

/** Music, asked about or not. */
private fun plays(u: Understanding): Boolean =
    ((u as? Understanding.Run)?.result ?: (u as? Understanding.Confirm)?.result).let { it == ParseResult.Music || it is ParseResult.PlayMusic }
