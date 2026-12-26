package com.bydmate.app.voice.free

import android.util.Log
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLangPack

/** One word of the lexicon as [raw] and in its [Spelling.folded] form; [stem]: any ending may follow ("okn*"). */
internal class WordPattern(val raw: String, val folded: String, val stem: Boolean) {
    fun matches(word: Word, strict: Boolean): Boolean =
        if (strict) matches(word.own, raw) else matches(word.folded, folded)

    private fun matches(word: String, own: String) = if (stem) word.startsWith(own) else word == own
}

/** A word of the utterance: as heard, as the lexicon writes it ([own]), and in the spelling the lexicon is searched by. */
internal class Word(val raw: String, val folded: String, val own: String = raw)

/** Words that name the concept [id]; [strict]: only in their own spelling, a slip could turn the meaning around. */
internal class Form(val id: String, val words: List<WordPattern>, val strict: Boolean) {
    /** How exactly the form names its words: a whole word beats a stem, a longer stem a shorter one. */
    val weight: Int = words.sumOf { if (it.stem) it.folded.length else WHOLE_WORD }

    fun at(spoken: List<Word>, start: Int): Boolean =
        start + words.size <= spoken.size && words.indices.all { words[it].matches(spoken[start + it], strict) }

    private companion object {
        const val WHOLE_WORD = 100
    }
}

/** One place of a [SetPhrase]: any of [words] or of the concepts [ids]. */
internal class Slot(val words: List<WordPattern>, val ids: Set<String>, val optional: Boolean)

/** When a set phrase is tried: before the dictionary, as a plain meaning, only as a question, or last, by what the talk is about. */
internal enum class PhraseMode { FIRST, SAY, MAYBE, ABOUT }

/** Words that in any order mean [result]. */
internal class SetPhrase(val slots: List<Slot>, val result: ParseResult, val mode: PhraseMode)

/** The words and meanings of one language ("voice/free_pl.txt", "voice/free_uk.txt"; the format is in their headers). */
internal class Lexicon(
    val pack: VoiceLangPack,
    val forms: List<Form>,
    val phrases: List<SetPhrase>,
    /** Spoken names of the options of a question, by the command they run. */
    val names: Map<String, List<String>>,
    /** Everyday and regional words by the common one that means the same ("кілько" is "скільки"). */
    private val common: Map<String, String> = emptyMap(),
    /** Words that stand around a name ("puść", "na spotify", "bo"), by their role; for [Named] only. */
    around: List<Form> = emptyList(),
) {
    /** Answers to a yes-or-no question; in a request the same words mean something else or nothing. */
    val yes: List<Form> = forms.filter { it.id == "yes" }
    val no: List<Form> = forms.filter { it.id == "no" }

    private val meant = forms - (yes + no).toSet()
    private val whole: Map<String, List<Form>> = meant.filter { !it.words[0].stem }.groupBy { it.words[0].folded }
    private val stems: Map<String, List<Form>> = meant.filter { it.words[0].stem }.groupBy { it.words[0].folded }

    /** The set phrases and the meanings of clauses, built once with the lexicon. */
    val phraseIndex = SetPhrases(phrases)
    val senses = SenseMaker(names)
    val symptoms = SymptomSense(names)
    val named = NamedRoles(around)
    val orders = Orders(pack, forms)

    /** Every whole word the lexicon holds: a word heard well, whether or not it means something by itself. */
    val spoken: Set<String> = (forms.flatMap { it.words } + phrases.flatMap { p -> p.slots.flatMap { it.words } })
        .filterNot { it.stem }.mapTo(HashSet()) { it.folded }

    /** The words of the forms by how they sound; empty where two of them sound the same. */
    val sounds: Map<String, String> by lazy {
        val (alone, inside) = meant.partition { it.words.size == 1 }
        bySound(inside.flatMap { it.words } + phrases.flatMap { p -> p.slots.flatMap { it.words } }) + bySound(alone.flatMap { it.words })
    }

    private fun bySound(words: List<WordPattern>): Map<String, String> =
        words.filterNot { it.stem || it.raw.length < MIN_SOUND }.map { it.raw }.distinctBy { Spelling.folded(it, pack) }
            .groupBy { Spelling.sound(it, pack) }.mapValues { (_, alike) -> alike.singleOrNull() ?: same(alike) }

    /** One of [words] when they all name the same thing. */
    private fun same(words: List<String>): String {
        val meanings = words.map { w -> startingWith(word(w).folded).filter { it.words.size == 1 }.mapTo(HashSet()) { it.id } }.distinct()
        return words[0].takeIf { meanings.singleOrNull()?.isNotEmpty() == true }.orEmpty()
    }

    /** The forms whose first word may be [folded]. */
    fun startingWith(folded: String): List<Form> =
        whole[folded].orEmpty() + (1..folded.length).flatMap { stems[folded.substring(0, it)].orEmpty() }

    fun word(raw: String): Word = common(raw).let { Word(raw, Spelling.folded(it, pack), it) }

    fun common(raw: String): String = common[raw] ?: raw

    companion object {
        private const val MIN_SOUND = 3
        private const val TAG = "VoiceLexicon"
        private val loaded: Map<VoiceLangPack, Lazy<Lexicon?>> =
            listOf(VoiceLangPack.PL, VoiceLangPack.UK).associateWith { pack -> lazy { loadOrNull(pack) } }

        /** The lexicon of [pack], loaded once; null when the language has none or it failed to load. */
        fun of(pack: VoiceLangPack): Lexicon? = loaded[pack]?.value

        /** Throws [IllegalArgumentException] naming the line on any error in the file. */
        fun load(pack: VoiceLangPack): Lexicon {
            val resource = if (pack == VoiceLangPack.PL) "voice/free_pl.txt" else "voice/free_uk.txt"
            val stream = requireNotNull(Lexicon::class.java.classLoader?.getResourceAsStream(resource)) { "$resource is missing" }
            return LexiconLoader(pack).read(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        }

        private fun loadOrNull(pack: VoiceLangPack): Lexicon? {
            val start = System.currentTimeMillis()
            return runCatching { load(pack) }
                .onSuccess {
                    val ms = System.currentTimeMillis() - start
                    Log.i(TAG, "loaded (${pack.language.code}): forms=${it.forms.size} phrases=${it.phrases.size} in $ms ms")
                }
                .onFailure { Log.e(TAG, "failed to load (${pack.language.code})", it) }
                .getOrNull()
        }
    }
}
