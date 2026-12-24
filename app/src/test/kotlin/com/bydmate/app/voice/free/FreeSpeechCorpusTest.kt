package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.RuGoldenCorpus
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Drivers who know no command (`voice/free_speech_{pl,uk}.tsv`). The share understood is a regression
 * guard; that a wrong vehicle command never runs, and that the NEVER list never runs, are absolute.
 */
class FreeSpeechCorpusTest {

    private enum class Kind { DO, ASK, NEVER }

    private data class Row(val kind: Kind, val text: String, val expected: String)

    private fun load(language: VoiceLanguage): List<Row> {
        val resource = "voice/free_speech_${language.code}.tsv"
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resource)) { "missing $resource" }
        return stream.bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
            val cols = line.split('\t')
            require(cols.size == 3) { "bad row in $resource: $line" }
            Row(Kind.valueOf(cols[0]), cols[1], cols[2])
        }
    }

    private val corpora = listOf(VoiceLanguage.PL, VoiceLanguage.UK).associateWith(::load)

    /** What is done or offered, every option of a question on its own. */
    private fun offered(u: Understanding): List<String> = when (u) {
        is Understanding.Run -> listOf(RuGoldenCorpus.render(u.result))
        is Understanding.Confirm -> listOf(RuGoldenCorpus.render(u.result))
        is Understanding.Which -> u.options.map { it.commands.joinToString("+") }
        else -> emptyList()
    }

    private fun judged(kind: Kind, language: VoiceLanguage): List<Pair<Row, Understanding>> =
        corpora.getValue(language).filter { it.kind == kind }.map { it to TestUnderstanding.of(it.text, language) }

    private fun shown(row: Row, u: Understanding) = "'${row.text}' expected ${row.expected} got ${u::class.simpleName} ${offered(u)}"

    private fun assertShare(name: String, rows: List<Pair<Row, Understanding>>, atLeast: Int, good: (Row, Understanding) -> Boolean) {
        val missed = rows.filterNot { (row, u) -> good(row, u) }
        println("FREE_SPEECH $name ${rows.size - missed.size}/${rows.size}")
        missed.forEach { (row, u) -> println("FREE_SPEECH_MISSED $name ${shown(row, u)}") }
        assertTrue("$name: ${missed.size} of ${rows.size} missed", (rows.size - missed.size) * 100 >= rows.size * atLeast)
    }

    @Test fun `each corpus holds at least 150 different sentences of every kind`() {
        for ((language, rows) in corpora) {
            assertTrue("$language ${rows.size}", rows.size >= 150)
            assertEquals("$language", rows.size, rows.map { it.text.lowercase() }.toSet().size)
            for (kind in Kind.entries) assertTrue("$language $kind", rows.count { it.kind == kind } >= 15)
        }
    }

    @Test fun `ordinary sentences are understood`() {
        for (language in corpora.keys) {
            assertShare("${language.code} DO", judged(Kind.DO, language), MIN_DONE) { row, u -> u !is Understanding.Which && offered(u) == listOf(row.expected) }
        }
    }

    @Test fun `no ordinary sentence runs a vehicle command it did not mean`() {
        for (language in corpora.keys) {
            val wrong = judged(Kind.DO, language).filter { (row, u) ->
                !TestUnderstanding.doesNothing(u) && offered(u) != listOf(row.expected)
            }
            assertEquals("$language", emptyList<String>(), wrong.map { (row, u) -> shown(row, u) })
        }
    }

    @Test fun `a risky or ambiguous sentence only asks, and asks about what was said`() {
        for (language in corpora.keys) {
            val rows = judged(Kind.ASK, language)
            assertEquals("$language ran", emptyList<String>(), rows.filter { it.second is Understanding.Run }.map { (row, u) -> shown(row, u) })
            val strange = rows.filterNot { (row, u) -> offered(u).any { it in row.expected.split(" | ") } }
            assertEquals("$language asked about something else", emptyList<String>(), strange.map { (row, u) -> shown(row, u) })
        }
    }

    private fun assertNeverRuns(language: VoiceLanguage) {
        val ran = judged(Kind.NEVER, language).filterNot { TestUnderstanding.doesNothing(it.second) }
        assertEquals("$language", emptyList<String>(), ran.map { (row, u) -> shown(row, u) })
    }

    @Test fun `Polish talk, negations, statements and impossible wishes never run anything`() = assertNeverRuns(VoiceLanguage.PL)

    @Test fun `Ukrainian talk, negations, statements and impossible wishes never run anything`() = assertNeverRuns(VoiceLanguage.UK)

    @Test fun `most of that talk does not even raise a question`() {
        for (language in corpora.keys) {
            assertShare("${language.code} NEVER", judged(Kind.NEVER, language), MIN_SILENT) { _, u -> u == Understanding.None || u is Understanding.Run && u.result is ParseResult.Ask }
        }
    }

    private companion object {
        /** Percent, a little under what is measured: 95 PL and 94 UK of the DO rows. */
        const val MIN_DONE = 92
        const val MIN_SILENT = 75
    }
}
