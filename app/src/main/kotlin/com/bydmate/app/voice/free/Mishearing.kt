package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** Puts back the words the recognizer spelled by ear, glued together or cut apart. Pure. */
internal class Mishearing(private val lexicon: Lexicon, private val vocabulary: Set<String>) {
    private val pack = lexicon.pack

    /** "у вимкни", "світлоу вимкни" are "увімкни": the recognizer cuts off the prefix that turns the meaning around. */
    fun switchedOn(tokens: List<String>, paused: Set<String> = emptySet()): List<String> {
        if (pack != VoiceLangPack.UK) return tokens
        // "вімкни" is "увімкни" before "і" and "и" are taken for one letter.
        val spelled = tokens.map { it.replace(ON_SPELLED, ON) }
        if (spelled.none { OFF in it }) return spelled
        val out = ArrayList<String>()
        for (token in spelled) {
            val last = out.lastOrNull()
            val noun = last?.takeIf { it.endsWith(ON_TAIL) && (!whole(it) || it.dropLast(1) in OWN) }?.dropLast(1)?.takeIf { lexicon.thing(it) && pack.dropFillers(out.dropLast(1)).isEmpty() }
            when {
                !token.startsWith(OFF) || token in paused || (last !in ON_PREFIX && noun == null) -> out.add(token)
                noun != null -> out.apply { set(lastIndex, noun) }.add(ON + token.removePrefix(OFF))
                else -> out[out.lastIndex] = ON + token.removePrefix(OFF)
            }
        }
        return out
    }

    /** "закрив всі вікна": at the start of a wish the recognizer hears "закрий" so; null when it is nothing like that. */
    fun told(tokens: List<String>): List<String>? {
        val first = tokens.firstOrNull()?.takeIf { pack == VoiceLangPack.UK && tokens.size > 1 && it.endsWith(TOLD) } ?: return null
        val command = first.dropLast(1) + 'й'
        val word = listOf(lexicon.word(command))
        val moves = lexicon.startingWith(word[0].folded).any { it.id in MOVES && it.at(word, 0) }
        return if (moves) listOf(command) + tokens.drop(1) else null
    }

    /** [tokens] with the unknown ones read as the known words that sound the same. */
    fun mended(tokens: List<String>): List<String> {
        val out = ArrayList<String>()
        for (token in tokens) {
            val last = out.lastOrNull()
            val joined = last?.plus(token)?.takeIf { it.length >= MIN_JOINED && !(known(last) && known(token)) && whole(it) && part(last) && part(token) }
            when {
                joined != null -> out[out.lastIndex] = joined
                known(token) || Spelling.looksPast(token, pack) -> out.add(token)
                else -> out.addAll(alike(token)?.let(::listOf) ?: cut(token) ?: listOf(token))
            }
        }
        return out
    }

    /** "климодушно": no name, a command run together. */
    fun glued(name: String): Boolean = name.split(' ').any { word ->
        !known(word) && (MIN_GLUED..word.length - MIN_WORD).any { n -> listOf(word.takeLast(n), word.take(n)).any { named(it) || whole(it) } }
    }

    private fun alike(token: String): String? =
        lexicon.sounds[Spelling.sound(token, pack)]?.takeIf { token.length >= MIN_WORD && it.isNotEmpty() }

    /** "вочі" is "в очі", "zapasażerem" is "za pasażerem". */
    private fun cut(token: String): List<String>? {
        val prefix = PREFIXES.firstOrNull { token.startsWith(it) && token.length >= it.length + MIN_WORD && named(token.drop(it.length)) }
        return prefix?.let { listOf(it, token.drop(it.length)) }
    }

    /** "блоку і двері" is not "блокуй двері": a lone letter belongs to the next word only as a preposition. */
    private fun part(token: String): Boolean = token.length > 1 || token in PREFIXES

    private fun whole(token: String): Boolean = token in vocabulary || lexicon.word(token).folded in lexicon.spoken

    fun known(token: String): Boolean =
        whole(token) || named(token) || token.any(Char::isDigit) || pack.dropFillers(listOf(token)).isEmpty() ||
            pack.digits(listOf(token)) != listOf(token)

    private fun named(token: String): Boolean {
        val word = listOf(lexicon.word(token))
        return lexicon.startingWith(word[0].folded).any { it.at(word, 0) }
    }

    private companion object {
        const val OFF = "вимкн"
        const val ON = "увімкн"
        val ON_SPELLED = Regex("^(у|в)+вимкн|^(уви|вви)мкн|^[ув]*вімкн")
        const val TOLD = "ив"
        val MOVES = setOf("act.open", "act.close")
        const val ON_TAIL = 'у'
        const val MIN_WORD = 3
        const val MIN_GLUED = 5
        const val MIN_JOINED = 5

        /** "клімату вимкни": nobody says that of what is to be switched off. */
        val OWN = setOf("клімат", "кондиціонер", "обігрів", "підігрів", "обдув")
        val ON_PREFIX = setOf("у", "в", "ув")
        val PREFIXES = listOf("на", "за", "в", "з", "na", "za", "w", "z")
    }
}

/** What can be switched on, unlike "туман" and "світ". */
private fun Lexicon.thing(token: String): Boolean =
    listOf(word(token)).let { word -> startingWith(word[0].folded).any { it.id.startsWith("obj.") && it.words.size == 1 && it.at(word, 0) } }
