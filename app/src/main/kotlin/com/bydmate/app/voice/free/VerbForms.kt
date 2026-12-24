package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** Which way a verb turns something: [UP] on or open, [DOWN] off or closed. */
internal enum class Way(val sign: Int) { UP(1), DOWN(-1) }

/** A verb of starting or ending in any of its forms: [stem] is how all of them begin. */
internal class TurningVerb(row: String) {
    private val stem = Regex("^(${row.substringBefore(' ')})")
    val command: String = row.split(' ')[1]
    val named: String = row.split(' ')[2]
    val way: Way = if (row.endsWith("+")) Way.UP else Way.DOWN

    fun matches(word: String): Boolean = stem.containsMatchIn(word)
}

/** The endings of one language and the small words that go with them. */
internal interface VerbShape {
    /** "wyłączyłbyś", or the past next to one of [by]. */
    val would: Regex
    val mine: Regex
    val by: Set<String>
    val me: Set<String>
    val past: Regex
    val we: Regex
    val itself: Regex
    val state: Regex
    val deed: Regex

    /** "włącz", "zamknij", "wyłączcie" */
    val order: Regex
    val future: Regex
    val let: Set<String>
    val self: Set<String>
    val being: Set<String>
    val whether: Set<String>
    val not: String
    val wish: String

    /** "ile można", "kiedy wreszcie": the wish of somebody tired of asking. */
    val urges: Regex
    val who: Set<String>
    val tired: Set<String>

    /** "przypadkiem", and what puts right what happened so. */
    val slip: Regex
    val undo: Map<String, String>
    val no: Set<String>

    /** "dałbyś radę" before an infinitive. */
    val able: Regex
    val alone: String

    /** "niech same się włączają" is about every time. */
    val repeats: Regex
}

/** The turning verbs of one language and what their endings say. Pure. */
internal class TurningVerbs(private val verbs: List<TurningVerb>, private val shape: VerbShape) {
    val on: String = verbs.first { it.way == Way.UP }.command
    val off: String = verbs.first { it.way == Way.DOWN }.command

    fun at(word: String): TurningVerb? = verbs.firstOrNull { it.matches(word) }

    /** "wyłączył", "zamknięte": told or finished, no order. */
    fun told(word: String): Boolean = shape.past.matches(word) || shape.state.matches(word)

    /** "włącz", "zamykaj", "вимкніть" */
    fun orders(word: String): Boolean = at(word) != null && shape.order.matches(word)

    /** "się wyłączy", "вимкнеться", "żeby się wyłączyło" */
    fun alone(tokens: List<String>, i: Int): Boolean =
        at(tokens[i]) != null && shape.itself.matches(tokens[i]) && (ITSELF.any(tokens[i]::endsWith) || tokens.any { it in shape.self })

    fun would(tokens: List<String>): Boolean = tokens.any { it in shape.by || shape.would.matches(it) }

    fun conditional(tokens: List<String>, i: Int): Boolean = shape.would.matches(tokens[i]) ||
        (shape.past.matches(tokens[i]) && (maxOf(0, i - REACH)..minOf(tokens.lastIndex, i + REACH)).any { tokens[it] in shape.by })

    fun mine(tokens: List<String>, i: Int): Boolean = shape.mine.matches(tokens[i]) || tokens.any { it in shape.me }

    private companion object {
        const val REACH = 2
        val ITSELF = listOf("ся", "лась", "лось", "лись")
    }
}

/**
 * "wyłączyłbyś", "вимкнув би ти", "niech się wyłączy", "ma być zamknięte", "kończymy": whatever the form, the verb keeps
 * its direction, so it is read as the plain command. The past without "by" stays a story. Pure.
 */
internal class VerbForms(private val verbs: TurningVerbs, private val shape: VerbShape) {
    private val chatter = VerbChatter(verbs, shape)
    val plea = Plea(verbs, shape, chatter)
    val on: String get() = verbs.on
    val off: String get() = verbs.off

    /** How a sentence bends its verbs. */
    private class Mood(val state: Boolean, val itself: Boolean, val urged: Boolean, val would: Boolean)

    fun plain(said: List<String>): List<String> {
        if (said.none { verbs.at(it) != null }) return if (verbs.would(said)) chatter.asking(said) else said
        chatter.slipped(said)?.let { return it }
        val asked = chatter.asking(said)
        val tokens = chatter.unurged(asked)
        val mood = mood(tokens, urged = tokens.size < asked.size)
        return tokens.indices.flatMap { plain(tokens, it, mood) }.ifEmpty { said }
    }

    private fun mood(tokens: List<String>, urged: Boolean): Mood {
        val turning = tokens.indices.filter { verbs.at(tokens[it]) != null }
        val lets = tokens.any { it in shape.let }
        val always = tokens.any { it.startsWith(shape.alone) } && turning.any { shape.repeats.matches(tokens[it]) }
        return Mood(
            state = lets && tokens.any { it in shape.being } && turning.any { shape.state.matches(tokens[it]) },
            itself = lets && !always && turning.any { verbs.alone(tokens, it) },
            urged = urged,
            would = turning.any { verbs.conditional(tokens, it) },
        )
    }

    private fun plain(tokens: List<String>, i: Int, mood: Mood): List<String> {
        val word = tokens[i]
        val verb = verbs.at(word)
        return when {
            verb == null -> if (dropped(word, mood)) emptyList() else listOf(word)
            verbs.conditional(tokens, i) -> if (verbs.mine(tokens, i)) listOf(shape.wish, verb.named) else listOf(verb.command)
            turned(word, mood) -> listOf(verb.command)
            else -> listOf(word)
        }
    }

    private fun turned(word: String, mood: Mood): Boolean {
        val past = shape.past.matches(word)
        val itself = mood.itself && (past || shape.itself.matches(word))
        val urged = mood.urged && !past && (shape.future.matches(word) || shape.deed.matches(word))
        return shape.we.matches(word) || (mood.state && shape.state.matches(word)) || itself || urged
    }

    private fun dropped(word: String, mood: Mood): Boolean {
        val lets = (mood.state || mood.itself) && (word in shape.let || word in shape.self || word in SO)
        return lets || (mood.state && word in shape.being) || (mood.would && word in shape.by)
    }

    /** The one way all verbs of [words] turn; 0 when there is none or they disagree. Told and finished things do not count. */
    fun way(words: List<String>): Int =
        words.filterNot(verbs::told).mapNotNullTo(HashSet()) { verbs.at(it)?.way }.singleOrNull()?.sign ?: 0

    /** The plain command of [words] when all their verbs turn one way; null when none does. */
    fun command(words: List<String>): String? = if (way(words) == 0) null else words.filterNot(verbs::told).firstNotNullOfOrNull { verbs.at(it)?.command }

    /** How many verbs of starting or ending [words] hold. */
    fun count(words: List<String>): Int = words.count { verbs.at(it) != null && !verbs.told(it) }

    companion object {
        private val SO = setOf("tak", "так")

        fun of(pack: VoiceLangPack): VerbForms = if (pack == VoiceLangPack.PL) POLISH else UKRAINIAN

        private val POLISH = VerbForms(TurningVerbs(PL_VERBS.map(::TurningVerb), PolishShape), PolishShape)
        private val UKRAINIAN = VerbForms(TurningVerbs(UK_VERBS.map(::TurningVerb), UkrainianShape), UkrainianShape)
    }
}
