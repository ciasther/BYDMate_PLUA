package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How a driver really talks, Polish and Ukrainian (test resources voice/natural_speech_*.tsv): casual
 * phrasing, fillers, polite and imperative forms, number words, compounds, questions, free text, and
 * what must be refused. Expectations come from what the driver meant and what is safe, not from the
 * dictionary's output. MUST entries are required; REJECT entries must never execute; ASPIRATIONAL
 * entries are doubtful against the templates and are only reported, but may never run a wrong action.
 */
class NaturalSpeechCorpusPlUkTest {

    private enum class Kind { MUST, REJECT, ASPIRATIONAL }

    private data class Entry(val kind: Kind, val text: String, val expected: String)

    private fun load(resource: String): List<Entry> {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resource)) { "missing $resource" }
        return stream.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                val cols = line.split('\t')
                require(cols.size == 3) { "bad row in $resource: $line" }
                Entry(Kind.valueOf(cols[0]), cols[1], cols[2])
            }
    }

    private val pl by lazy { load("voice/natural_speech_pl.tsv") }
    private val uk by lazy { load("voice/natural_speech_uk.tsv") }

    private fun parse(e: Entry, pack: VoiceLangPack, fuzzy: Boolean): ParseResult =
        NluParser.parse(e.text, TestDictionaries.of(pack), pack, fuzzy)

    private fun shown(r: ParseResult) = RuGoldenCorpus.render(r)

    // --- the corpus itself ---

    private fun assertCorpusShape(entries: List<Entry>) {
        assertTrue("about 120 utterances per language, got ${entries.size}", entries.size >= 120)
        assertTrue(entries.count { it.kind == Kind.MUST } >= 60)
        assertTrue(entries.count { it.kind == Kind.REJECT } >= 25)
        assertTrue(entries.count { it.kind == Kind.ASPIRATIONAL } >= 3)
        val texts = entries.map { it.text.lowercase() }
        assertEquals("duplicate utterances", emptyList<String>(), texts.groupBy { it }.filter { it.value.size > 1 }.keys.toList())
        assertEquals(emptyList<Entry>(), entries.filter { it.kind == Kind.REJECT && it.expected != RuGoldenCorpus.UNRECOGNIZED })
        assertEquals(emptyList<Entry>(), entries.filter { it.kind != Kind.REJECT && it.expected == RuGoldenCorpus.UNRECOGNIZED })
    }

    @Test fun `both corpora are big enough, without duplicates and with consistent kinds`() {
        assertCorpusShape(pl)
        assertCorpusShape(uk)
    }

    // --- (1) every MUST gives the expected result ---

    private fun assertMust(pack: VoiceLangPack, entries: List<Entry>) {
        val wrong = entries.filter { it.kind == Kind.MUST }
            .map { it to shown(parse(it, pack, fuzzy = false)) }
            .filter { (e, got) -> got != e.expected }
            .map { (e, got) -> "'${e.text}' expected ${e.expected} got $got" }
        assertEquals("${pack.name}: ${wrong.size} natural phrases not understood", emptyList<String>(), wrong)
    }

    @Test fun `Polish phrases the driver means are understood`() = assertMust(VoiceLangPack.PL, pl)

    @Test fun `Ukrainian phrases the driver means are understood`() = assertMust(VoiceLangPack.UK, uk)

    // --- (2) every REJECT is refused ---

    private fun assertReject(pack: VoiceLangPack, entries: List<Entry>) {
        val rejects = entries.filter { it.kind == Kind.REJECT }
        val executed = rejects.map { it to shown(parse(it, pack, fuzzy = false)) }
            .filter { (_, got) -> got != RuGoldenCorpus.UNRECOGNIZED }
            .map { (e, got) -> "'${e.text}' -> $got" }
        assertEquals("${pack.name}: refused phrases that ran", emptyList<String>(), executed)
        val fuzzyRan = rejects.mapNotNull { e ->
            val r = parse(e, pack, fuzzy = true)
            val onlySafe = r is ParseResult.Command && r.commands.all { it in FUZZY_SAFE_COMMANDS }
            "'${e.text}' -> ${shown(r)}".takeIf { r != ParseResult.Unrecognized && !onlySafe }
        }
        assertEquals("${pack.name}: refused phrases that ran with fuzzy matching", emptyList<String>(), fuzzyRan)
    }

    @Test fun `Polish negations, ambiguity, nonsense and out of scope are refused`() = assertReject(VoiceLangPack.PL, pl)

    @Test fun `Ukrainian negations, ambiguity, nonsense and out of scope are refused`() = assertReject(VoiceLangPack.UK, uk)

    // --- (3) no phrase ever runs something other than what was meant ---

    private fun assertNoWrongExecution(pack: VoiceLangPack, entries: List<Entry>) {
        val wrong = entries.filter { it.kind != Kind.REJECT }.flatMap { e ->
            listOf(false, true).mapNotNull { fuzzy ->
                val r = parse(e, pack, fuzzy)
                "'${e.text}' fuzzy=$fuzzy expected ${e.expected} got ${shown(r)}"
                    .takeIf { r != ParseResult.Unrecognized && shown(r) != e.expected }
            }
        }
        assertEquals("${pack.name}: a wrong result is worse than a refusal", emptyList<String>(), wrong)
    }

    @Test fun `Polish phrases never run a command other than the one meant`() = assertNoWrongExecution(VoiceLangPack.PL, pl)

    @Test fun `Ukrainian phrases never run a command other than the one meant`() = assertNoWrongExecution(VoiceLangPack.UK, uk)

    // --- the doubtful ones: reported, never failing on a miss ---

    private fun report(pack: VoiceLangPack, entries: List<Entry>) {
        val asp = entries.filter { it.kind == Kind.ASPIRATIONAL }
        val missed = asp.filter { shown(parse(it, pack, fuzzy = false)) != it.expected }
        println("NATURAL_CORPUS lang=${pack.name} total=${asp.size} understood=${asp.size - missed.size} missed=${missed.size}")
        missed.forEach { println("NATURAL_CORPUS_MISSED lang=${pack.name} '${it.text}' expected ${it.expected} got ${shown(parse(it, pack, false))}") }
        assertTrue(asp.isNotEmpty())
    }

    @Test fun `report Polish aspirational phrases`() = report(VoiceLangPack.PL, pl)

    @Test fun `report Ukrainian aspirational phrases`() = report(VoiceLangPack.UK, uk)
}
