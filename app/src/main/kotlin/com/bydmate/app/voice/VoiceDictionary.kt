package com.bydmate.app.voice

import com.bydmate.app.data.automation.AppActions

/**
 * The built-in Russian command dictionary (Java resource [RESOURCE]): a closed list of phrase
 * templates, expanded at load into every phrase they accept. A phrase runs offline only when it
 * equals one of them word for word after [words]; the file header documents the format. Numbers
 * stay symbolic in the expansion ("#"), each place keeping the values it accepts. Pure.
 */
class VoiceDictionary internal constructor(
    internal val byKey: Map<String, List<DictPhrase>>,
    /** Template lines in the file. */
    val templateCount: Int,
) {

    /** Distinct word-sequence keys the dictionary indexes phrases under. */
    val keyCount: Int get() = byKey.size

    /**
     * What [words] (already normalized by [words]) runs, or null when no phrase equals them or two
     * phrases disagree. [inCompound]: the words are one part of "A и B", where a `solo` template
     * (a phrase without its own verb) never matches.
     */
    fun match(words: List<String>, inCompound: Boolean = false): ParseResult? {
        val numbers = words.mapNotNull { VoiceNormalizer.number(it) }
        val key = words.joinToString(" ") { if (VoiceNormalizer.number(it) != null) NUM else it }
        return byKey[key].orEmpty()
            .filter { !inCompound || !it.template.solo }
            .mapNotNull { it.resolve(numbers) }
            .distinct()
            .singleOrNull()
    }

    /** Every word the command keys are made of. */
    internal val vocabulary: Set<String> by lazy { byKey.keys.flatMapTo(HashSet()) { it.split(' ') } }

    /** Every phrase the dictionary accepts with what it runs; a phrase two templates share is
     *  listed once per template. */
    fun phrases(): Sequence<Pair<String, ParseResult>> = byKey.asSequence().flatMap { (key, list) ->
        list.asSequence().flatMap { p ->
            p.tuples().asSequence().mapNotNull { t -> p.resolve(t)?.let { spell(key, t) to it } }
        }
    }

    /** Phrases two templates accept with different results, one line each; empty when none. */
    fun conflicts(): List<String> = byKey.flatMap { (key, list) ->
        list.flatMapIndexed { i, a -> list.drop(i + 1).mapNotNull { b -> conflict(key, a, b) } }
    }

    private fun conflict(key: String, a: DictPhrase, b: DictPhrase): String? {
        val shared = b.tuples().toSet()
        val t = a.tuples().firstOrNull { it in shared && a.resolve(it) != b.resolve(it) } ?: return null
        return "\"${spell(key, t)}\": line ${a.template.line} => ${a.resolve(t)}, line ${b.template.line} => ${b.resolve(t)}"
    }

    internal fun spell(key: String, numbers: List<Int>): String {
        val next = numbers.iterator()
        return key.split(' ').joinToString(" ") { if (it == NUM) next.next().toString() else it }
    }

    companion object {
        const val RESOURCE = "voice/ru_commands.txt"
        internal const val NUM = "#"

        /** Politeness and address words: dropped from the utterance anywhere, never in a template. */
        val FILLERS: Set<String> = VoicePhrase.FILLERS + setOf("спасибо", "хочу", "я")

        fun load(pack: VoiceLangPack = VoiceLangPack.RU): VoiceDictionary {
            val stream = requireNotNull(VoiceDictionary::class.java.classLoader?.getResourceAsStream(pack.resource)) {
                "${pack.resource} is missing"
            }
            return parse(stream.bufferedReader(Charsets.UTF_8).use { it.readText() }, pack)
        }

        /** Throws [IllegalArgumentException] naming the line on any error in [text]. */
        fun parse(text: String, pack: VoiceLangPack = VoiceLangPack.RU): VoiceDictionary =
            VoiceDictionaryLoader(text, pack).build()

        /** The words matching reads: [pack] tokens without fillers, numbers as digits. */
        fun words(text: String, pack: VoiceLangPack = VoiceLangPack.RU): List<String> =
            pack.words(text)
    }
}

/** A number the phrase holds at one place: the values accepted there and the `range` slot it
 *  fills with the number itself, or null when a list or the template fixes the value. */
internal class Num(val range: IntRange, val slot: String?)

internal class DictTemplate(val line: Int, val solo: Boolean, val output: CommandExpr)

/** One expanded phrase: the numbers it accepts, the slot values its words chose, its template. */
internal class DictPhrase(val nums: List<Num>, val values: Map<String, String>, val template: DictTemplate) {

    fun resolve(numbers: List<Int>): ParseResult? {
        if (numbers.size != nums.size || nums.indices.any { numbers[it] !in nums[it].range }) return null
        val ranged = nums.indices.mapNotNull { i -> nums[i].slot?.let { it to numbers[i].toString() } }
        return template.output.resolve(values + ranged)
    }

    /** Every number combination the phrase accepts (one empty list when it holds no number). */
    fun tuples(): List<List<Int>> =
        nums.fold(listOf(emptyList())) { acc, n -> acc.flatMap { t -> n.range.map { t + it } } }
}

/** The command side of a template line. */
internal sealed interface CommandExpr {
    fun resolve(values: Map<String, String>): ParseResult

    class Temp(private val sign: Int) : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.RelativeTemp(sign)
    }

    class Vol(private val payload: String) : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.Volume(fill(payload, values).single())
    }

    class Ask(private val question: VehicleQuestion) : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.Ask(question)
    }

    object Music : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.Music
    }

    class Media(private val key: String) : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.Media(key)
    }

    /** [go]: «поехали» starts the route; «маршрут» only builds it and leaves the start to the driver. */
    class Navigate(private val shortcut: String, private val go: Boolean) : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.Navigate(fill(shortcut, values).single(), go)
    }

    class Unsupported(private val id: String) : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.Unsupported(id)
    }

    class Action(id: String) : CommandExpr {
        private val result = ParseResult.AppAction(requireNotNull(AppActions.voice(id)))
        override fun resolve(values: Map<String, String>) = result
    }

    object Help : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.Help
    }

    object OpenNavigator : CommandExpr {
        override fun resolve(values: Map<String, String>) = ParseResult.OpenNavigator
    }

    /**
     * [alternatives] are the parts of the output split at " ? "; more than one, or a slot value "a?b",
     * asks the driver which is meant ([ParseResult.Choice]), each option named by its entry of [labels].
     */
    class Commands(
        private val alternatives: List<List<String>>,
        private val labels: Map<String, List<String>>,
    ) : CommandExpr {
        private val slots = alternatives.flatten().flatMap { t -> SLOT_REF.findAll(t).map { it.groupValues[1] } }.toSet()

        override fun resolve(values: Map<String, String>): ParseResult {
            val either = slots.filter { '?' in values[it].orEmpty() }
            require(either.size <= 1 && (either.isEmpty() || alternatives.size == 1)) { "more than one choice in the output" }
            require(either.isEmpty() || slots.none { ',' in values[it].orEmpty() }) { "a choice with a multi-valued slot" }
            val slot = either.singleOrNull()
            return when {
                slot != null -> choice(values.getValue(slot).split('?').map { symbol ->
                    symbol to fillAll(alternatives.single(), values + (slot to symbol))
                })
                alternatives.size > 1 -> choice(alternatives.map { it.joinToString(" + ") to fillAll(it, values) })
                else -> ParseResult.Command(fillAll(alternatives.single(), values))
            }
        }

        private fun fillAll(terms: List<String>, values: Map<String, String>) = terms.flatMap { fill(it, values) }

        private fun choice(options: List<Pair<String, List<String>>>) = ParseResult.Choice(
            options.map { (name, commands) -> ChoiceOption(requireNotNull(labels[name]) { "no label for \"$name\"" }, commands) },
        )
    }

    companion object {
        private val MEDIA_KEYS = setOf("play", "pause", "toggle", "next", "prev")
        internal val SLOT_REF = Regex("\\{([a-z0-9_]+)\\}")

        fun parse(text: String, labels: Map<String, List<String>> = emptyMap()): CommandExpr = parseBuiltin(text) ?: when {
            text.startsWith("NAVIGATE ") -> Navigate(text.removePrefix("NAVIGATE ").trim(), go = true)
            text.startsWith("ROUTE ") -> Navigate(text.removePrefix("ROUTE ").trim(), go = false)
            text.startsWith("VOL ") -> Vol(text.removePrefix("VOL ").trim())
            text.startsWith("ASK ") -> text.removePrefix("ASK ").trim().let { id ->
                Ask(requireNotNull(VehicleQuestion.of(id)) { "unknown question \"$id\" in \"$text\"" })
            }
            else -> Commands(text.split(" ? ").map { part ->
                part.split(" + ").map { it.trim() }.onEach {
                    require(it.isNotEmpty() && it.none(Char::isWhitespace)) { "bad command \"$it\" in \"$text\"" }
                }
            }, labels)
        }

        private fun parseBuiltin(text: String): CommandExpr? = when {
            text == "TEMP +1" -> Temp(1)
            text == "TEMP -1" -> Temp(-1)
            text == "MUSIC" -> Music
            text == "OPEN_NAVIGATOR" -> OpenNavigator
            text == "HELP" -> Help
            text.startsWith("ACTION ") -> text.removePrefix("ACTION ").trim().let { id ->
                require(AppActions.voice(id) != null) { "unknown action \"$id\" in \"$text\"" }
                Action(id)
            }
            text.startsWith("UNSUPPORTED ") -> text.removePrefix("UNSUPPORTED ").trim().let { id ->
                require(VoiceUnsupported.isKnown(id)) { "unknown unsupported feature \"$id\" in \"$text\"" }
                Unsupported(id)
            }
            text.startsWith("MEDIA ") -> text.removePrefix("MEDIA ").trim().let { key ->
                require(key in MEDIA_KEYS) { "unknown media key \"$key\" in \"$text\"" }
                Media(key)
            }
            else -> null
        }

        /** [term] with each {slot} replaced by its value; a value "a,b" repeats the term per symbol. */
        fun fill(term: String, values: Map<String, String>): List<String> {
            val filled = SLOT_REF.findAll(term).map { it.groupValues[1] }.toSet().associateWith { name ->
                requireNotNull(values[name]) { "{$name} has no value in \"$term\"" }.split(',').map { it.trim() }
            }
            val fan = filled.filterValues { it.size > 1 }.keys
            require(fan.size <= 1) { "more than one multi-valued slot in \"$term\"" }
            val base = filled.filterKeys { it !in fan }.entries.fold(term) { t, (n, v) -> t.replace("{$n}", v.single()) }
            val multi = fan.singleOrNull() ?: return listOf(base)
            return filled.getValue(multi).map { base.replace("{$multi}", it) }
        }
    }
}
