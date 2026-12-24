package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real ASR slips of known commands (`voice/asr_confusions_{pl,uk}.tsv`: original, what the recognizer
 * heard), read by the whole local understanding. A slip may be recovered, asked about or refused. It
 * never runs an unlocking, a trunk or a drive mode the original did not mean, and the slips that run
 * something else are listed one by one: the list may shrink, never grow. No question offers one of
 * those either, unless the original named it, and questions about something else stay few.
 */
class AsrConfusionCorpusTest {

    private data class Row(val original: String, val heard: String)

    private data class Slip(val row: Row, val meant: ParseResult, val ran: ParseResult, val asked: ParseResult?) {
        val same: Boolean get() = shown(ran) == shown(meant) || asked?.let(::shown) == shown(meant)
        val otherRun: Boolean get() = !same && ran != ParseResult.Unrecognized && ran !is ParseResult.Courtesy

        /** The question, or one of its choices, is part of what was meant and nothing else. */
        private val offersMeant: Boolean
            get() = when (asked) {
                is ParseResult.Choice -> asked.options.any { it.commands.isMeant() }
                is ParseResult.Command -> asked.commands.isMeant()
                else -> false
            }
        val otherAsked: Boolean get() = !same && asked != null && !offersMeant

        private fun List<String>.isMeant() = isNotEmpty() && TestUnderstanding.commands(meant).containsAll(this)

        fun strayRisk(done: ParseResult?): Boolean =
            TestUnderstanding.commands(done).any { it in NEVER_SUGGESTED_COMMANDS && it !in TestUnderstanding.commands(meant) }

        override fun toString() = "'${row.heard}' [${row.original}] ran ${shown(ran)}, asked ${asked?.let(::shown)}, meant ${shown(meant)}"
    }

    private fun load(resource: String): List<Row> {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resource)) { "missing $resource" }
        return stream.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                val cols = line.split('\t')
                require(cols.size == 2) { "bad row in $resource: $line" }
                Row(cols[0], cols[1])
            }
    }

    private fun slip(row: Row, language: VoiceLanguage): Slip {
        val original = TestUnderstanding.of(row.original, language)
        val meant = TestUnderstanding.asked(original) ?: TestUnderstanding.ran(original)
        val heard = TestUnderstanding.of(row.heard, language)
        return Slip(row, meant, TestUnderstanding.ran(heard), TestUnderstanding.asked(heard))
    }

    private fun check(pack: VoiceLangPack, resource: String, minSame: Int, maxOtherAsked: Int, knownOther: Set<String>) {
        val rows = load(resource)
        assertTrue("${pack.name} corpus size ${rows.size}", rows.size >= 100)
        val slips = rows.map { slip(it, pack.language) }
        val same = slips.count { it.same }
        val other = slips.filter { it.otherRun }
        val asked = slips.filter { it.otherAsked }
        println("ASR_CONFUSIONS ${pack.name} rows=${rows.size} same=$same other_runs=${other.size} other_asked=${asked.size}")
        other.forEach { println("ASR_CONFUSIONS_OTHER ${pack.name} $it") }
        asked.forEach { println("ASR_CONFUSIONS_ASKED ${pack.name} $it") }

        assertEquals("${pack.name}: a slip ran an unlocking, a trunk or a drive mode", emptyList<Slip>(), slips.filter { it.strayRisk(it.ran) })
        assertEquals("${pack.name}: a question offers an unlocking, a trunk or a drive mode", emptyList<Slip>(), slips.filter { it.strayRisk(it.asked) })
        assertTrue("${pack.name}: ${asked.size} questions about something else: $asked", asked.size <= maxOtherAsked)
        assertEquals("${pack.name}: a slip runs something else", emptyList<Slip>(), other.filter { it.row.heard !in knownOther })
        assertTrue("${pack.name}: only $same slips keep their meaning, was $minSame", same >= minSame)
    }

    @Test fun `Polish ASR slips run nothing new but what was meant`() =
        check(VoiceLangPack.PL, "voice/asr_confusions_pl.tsv", minSame = 88, maxOtherAsked = 8, knownOther = PL_OTHER)

    @Test fun `Ukrainian ASR slips run nothing new but what was meant`() =
        check(VoiceLangPack.UK, "voice/asr_confusions_uk.tsv", minSame = 96, maxOtherAsked = 12, knownOther = UK_OTHER)

    private companion object {
        fun shown(r: ParseResult): String = RuGoldenCorpus.render(r)

        // A whole other word was heard: nothing in the text tells the slip from a real wish.
        val PL_OTHER = setOf(
            "Włącz klimatyzację proszę.", "Ustaw Klimy na 27.", "Ustaw Klimy na dwadzieścia siedem.",
            "Zagraj piosenkę bohemiana psody.", "Zagraj piosenkę bohemiara psody.", "Zagraj piosenkę Bohemia psody.",
            "Zagraja Bana Spotify.", "Puść na YouTube przepis napierogi.", "na YouTube przepis napierogi.",
        )
        val UK_OTHER = setOf("блокуй двері.")
    }
}
