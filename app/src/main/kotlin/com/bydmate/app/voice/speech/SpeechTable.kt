package com.bydmate.app.voice.speech

import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VoiceLanguage

/** How one command is asked about, announced and named on a button. */
internal class SpeechRow(val question: SpeechPart, val doing: SpeechPart, val option: String)

/** The wording of one language (`voice/speech_<code>.tsv`, format in its header). Pure. */
internal class SpeechTable private constructor(private val rows: Map<Set<String>, SpeechRow>) {

    /** Sets said as one thing ("oba fotele"), the largest first. */
    private val groups = rows.keys.filter { it.size > 1 }.sortedByDescending { it.size }

    fun row(key: String): SpeechRow? = rows[setOf(key)]

    /** The rows that say [commands] in order, known sets as one; null when some command has no wording. */
    fun rows(commands: List<String>): List<SpeechRow>? {
        val left = commands.toMutableSet()
        val found = sortedMapOf<Int, SpeechRow>()
        for (group in groups) {
            if (left.size < group.size || !left.containsAll(group)) continue
            found[commands.indexOfFirst { it in group }] = rows.getValue(group)
            left -= group
        }
        for (command in left) found[commands.indexOf(command)] = row(command) ?: return null
        return found.values.toList()
    }

    companion object {
        private const val COLUMNS = 4
        private val RANGE = Regex("""\{(-?\d+)\.\.(-?\d+)\}""")
        private val UNKNOWN_SLOT = Regex("""\{(?!name\})[^}]*\}""")

        fun load(language: VoiceLanguage): SpeechTable {
            val resource = "voice/speech_${language.code}.tsv"
            val stream = requireNotNull(SpeechTable::class.java.classLoader?.getResourceAsStream(resource)) { "$resource is missing" }
            return parse(stream.bufferedReader(Charsets.UTF_8).use { it.readText() }, language)
        }

        /** Throws [IllegalArgumentException] naming the line on any error in [text]. */
        fun parse(text: String, language: VoiceLanguage): SpeechTable {
            val rows = HashMap<Set<String>, SpeechRow>()
            text.lineSequence().forEachIndexed { i, line ->
                if (line.isBlank() || line.startsWith("#")) return@forEachIndexed
                try {
                    for ((key, row) in expand(line, language)) require(rows.put(key, row) == null) { "duplicate $key" }
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("line ${i + 1}: ${e.message}", e)
                }
            }
            return SpeechTable(rows)
        }

        private fun expand(line: String, language: VoiceLanguage): List<Pair<Set<String>, SpeechRow>> {
            val columns = line.split('\t')
            require(columns.size == COLUMNS && columns.none { it.isBlank() }) { "$COLUMNS filled columns expected" }
            val ranges = RANGE.findAll(columns[0]).map { it.groupValues[1].toInt()..it.groupValues[2].toInt() }.toSet()
            require(ranges.size <= 1 && ranges.none { it.isEmpty() }) { "one range expected in \"${columns[0]}\"" }
            return (ranges.singleOrNull() ?: listOf(null)).map { n -> entry(columns, n, language) }
        }

        private fun entry(columns: List<String>, n: Int?, language: VoiceLanguage): Pair<Set<String>, SpeechRow> {
            val key = columns[0].split(" + ").map { RANGE.replace(it, n.toString()) }
            val (question, doing, option) = columns.drop(1).map { fill(it, n, language) }
            return key.toSet() to SpeechRow(SpeechPart.parse(question), SpeechPart.parse(doing), option)
        }

        private fun fill(text: String, n: Int?, language: VoiceLanguage): String {
            val filled = if (n == null) text else SpeechNumbers.fill(text, n, language)
            require(!UNKNOWN_SLOT.containsMatchIn(filled)) { "unknown slot in \"$text\"" }
            return filled
        }
    }
}

/** The number slots of the table in the right grammatical form. */
private object SpeechNumbers {
    fun fill(text: String, n: Int, language: VoiceLanguage): String {
        val uk = language == VoiceLanguage.UK
        val degrees = if (uk) VehicleQuestion.ukDegrees(n) else VehicleQuestion.plDegrees(n)
        val percent = if (uk) VehicleQuestion.plural(n, "відсоток", "відсотки", "відсотків") else "procent"
        val levels = if (uk) {
            VehicleQuestion.plural(n, "рівень", "рівні", "рівнів")
        } else {
            VehicleQuestion.plPlural(n, "poziom", "poziomy", "poziomów")
        }
        return text.replace("{n}", "$n").replace("{deg}", degrees).replace("{pct}", "$n $percent").replace("{lvl}", "$n $levels")
    }
}
