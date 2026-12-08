package com.bydmate.app.voice

/** Where a number a command lacks goes: [command] is the dispatch command for it. */
internal enum class NumberSlot(val range: IntRange, private val prefix: String) {
    TEMP(16..33, "设置温度"),
    FAN(1..7, "风量");

    fun command(n: Int): String = "$prefix$n"
}

/** What a question waits for; [ttlMs] is how long the answer is still valid. */
internal sealed interface PendingKind {
    val ttlMs: Long

    /** "Did you mean [phrase]?": yes runs [result]. */
    class Suggest(val phrase: String, val result: ParseResult, val language: VoiceLanguage) : PendingKind {
        override val ttlMs = VoiceContext.SUGGESTION_TTL_MS
    }

    /** "Which: A or B?": naming one of [options] runs its commands. */
    class Choice(val options: List<ChoiceOption>, val language: VoiceLanguage) : PendingKind {
        override val ttlMs = VoiceContext.SUGGESTION_TTL_MS
    }

    /** "How many degrees?": a bare number in [slot]'s range is the answer. */
    class Number(val slot: NumberSlot) : PendingKind {
        override val ttlMs = VoiceContext.MAX_AGE_MS
    }
}

/**
 * The little the local assistant remembers between two utterances of one session: the last
 * relative step ("jeszcze" repeats it) for [MAX_AGE_MS]. Never a command that opens or unlocks.
 */
internal class VoiceContext(private val clock: () -> Long) {

    sealed interface Step {
        data class Temp(val sign: Int) : Step
        data class Volume(val payload: String) : Step
    }

    @Volatile private var step: Step? = null
    @Volatile private var stepAtMs = 0L

    fun remember(step: Step) {
        this.step = step
        stepAtMs = clock()
    }

    fun clear() {
        step = null
    }

    /** The step [words] ask to repeat, when one was made less than [MAX_AGE_MS] ago. */
    fun repeatStep(words: List<String>, pack: VoiceLangPack): Step? =
        step?.takeIf { clock() - stepAtMs <= MAX_AGE_MS && words.joinToString(" ") in repeatPhrases(pack) }

    companion object {
        const val MAX_AGE_MS = 30_000L
        const val SUGGESTION_TTL_MS = 15_000L

        private val PL_REPEAT = setOf("jeszcze", "jeszcze trochę", "bardziej", "jeszcze raz")
        private val UK_REPEAT = setOf("ще", "ще трохи", "ще раз")

        private fun repeatPhrases(pack: VoiceLangPack): Set<String> = when (pack) {
            VoiceLangPack.PL -> PL_REPEAT
            VoiceLangPack.UK -> UK_REPEAT
            else -> emptySet()
        }

        private fun phrases(verbs: String, objects: String): Set<String> =
            verbs.split(',').flatMap { v -> objects.split(',').map { VoiceText.fold("$v $it") } }.toSet()

        private val PL_SLOTS: Map<NumberSlot, Set<String>> = mapOf(
            NumberSlot.TEMP to phrases("ustaw,ustawić,zmień", "temperaturę,temperaturę klimatyzacji"),
            NumberSlot.FAN to phrases(
                "ustaw,ustawić", "siłę nawiewu,moc nawiewu,prędkość nawiewu,prędkość wentylatora,wentylator",
            ),
        )
        private val UK_SLOTS: Map<NumberSlot, Set<String>> = mapOf(
            NumberSlot.TEMP to phrases("встанови,постав,вистав,зміни", "температуру,температуру клімату"),
            NumberSlot.FAN to phrases("встанови,постав,вистав", "швидкість вентилятора,швидкість обдуву,вентилятор"),
        )

        /** True when [words] are one of the phrases that repeat the last step ("jeszcze"). */
        fun isRepeatPhrase(words: List<String>, pack: VoiceLangPack): Boolean = words.joinToString(" ") in repeatPhrases(pack)

        /** The number [words] ask to set without saying it ("ustaw temperaturę"), or null. */
        fun missingNumber(words: List<String>, pack: VoiceLangPack): NumberSlot? {
            val slots = when (pack) {
                VoiceLangPack.PL -> PL_SLOTS
                VoiceLangPack.UK -> UK_SLOTS
                else -> return null
            }
            val phrase = words.joinToString(" ")
            return slots.entries.firstOrNull { phrase in it.value }?.key
        }

        /** The one option of [options] that [words] name: some label of it is [words] or a run of them. */
        fun answerChoice(words: List<String>, options: List<ChoiceOption>, pack: VoiceLangPack): ChoiceOption? =
            options.filter { o -> o.labels.any { label -> pack.words(label).let { it.isNotEmpty() && words.containsRun(it) } } }
                .singleOrNull()

        private fun List<String>.containsRun(run: List<String>): Boolean =
            (0..size - run.size).any { subList(it, it + run.size) == run }

        /** The answer to a number question: [words] are one number inside [slot]'s range, else null. */
        fun answerNumber(words: List<String>, slot: NumberSlot): Int? =
            words.singleOrNull()?.let(VoiceNormalizer::number)?.takeIf { it in slot.range }
    }
}
