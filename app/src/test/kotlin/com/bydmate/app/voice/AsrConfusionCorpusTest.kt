package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Real ASR slips of known commands (`voice/asr_confusions_{pl,uk}.tsv`: original, what the recognizer
 * heard). A slip may be recovered, asked about or refused; it must never run or offer anything the
 * original did not mean, and nothing from the never-suggested list.
 */
class AsrConfusionCorpusTest {

    private data class Row(val original: String, val heard: String)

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

    private fun parse(text: String, pack: VoiceLangPack, fuzzy: Boolean) =
        NluParser.parse(text, TestDictionaries.of(pack), pack, fuzzy)

    private fun plain(r: ParseResult): ParseResult = if (r is ParseResult.Choice) r.copy(approx = false) else r

    private fun commandsOf(r: ParseResult?): Set<String> = when (r) {
        is ParseResult.Command -> r.commands.toSet()
        is ParseResult.Choice -> r.options.flatMap { it.commands }.toSet()
        else -> emptySet()
    }

    private val localOnly = { r: ParseResult ->
        r is ParseResult.Command || r is ParseResult.Choice || r is ParseResult.Ask ||
            r is ParseResult.RelativeTemp || r is ParseResult.Volume || r is ParseResult.AppLaunch ||
            r is ParseResult.AppInstall || r is ParseResult.Unsupported || r is ParseResult.Help || r is ParseResult.AppAction
    }

    private fun numbersOf(text: String, pack: VoiceLangPack): List<String> =
        pack.words(text).filter { w -> w.any(Char::isDigit) }

    private enum class Kind { NOT_LOCAL, EXACT, EXACT_OTHER, NUMBER_SLIP, RUN_OK, RUN_OTHER, ASK_OK, ASK_OTHER, NONE }

    private data class Verdict(val kind: Kind, val note: String = "", val never: Boolean = false)

    private fun classifyRun(row: Row, ran: ParseResult, meant: ParseResult): Verdict {
        val never = commandsOf(ran).any { it in NEVER_SUGGESTED_COMMANDS && it !in commandsOf(meant) }
        return if (plain(ran) == plain(meant)) {
            Verdict(Kind.RUN_OK, "'${row.heard}' ran $ran", never)
        } else {
            Verdict(Kind.RUN_OTHER, "'${row.heard}' ran $ran, meant $meant", never)
        }
    }

    private fun classifyAsk(row: Row, asked: Near.Ask, meant: ParseResult): Verdict {
        val never = commandsOf(asked.result).any { it in NEVER_SUGGESTED_COMMANDS }
        val offered = commandsOf(asked.result)
        val same = plain(asked.result) == plain(meant) || (offered.isNotEmpty() && commandsOf(meant).containsAll(offered))
        return if (same) {
            Verdict(Kind.ASK_OK, "'${row.heard}' offered ${asked.result}", never)
        } else {
            Verdict(Kind.ASK_OTHER, "'${row.heard}' asked '${asked.phrase}' -> ${asked.result}, meant $meant", never)
        }
    }

    private fun classifyFuzzy(row: Row, pack: VoiceLangPack, meant: ParseResult): Verdict {
        val ran = parse(row.heard, pack, fuzzy = true)
        if (ran != ParseResult.Unrecognized) return classifyRun(row, ran, meant)
        val asked = NluParser.suggest(row.heard, pack.language) ?: return Verdict(Kind.NONE)
        return classifyAsk(row, asked, meant)
    }

    private fun classify(row: Row, pack: VoiceLangPack): Verdict {
        val meant = parse(row.original, pack, fuzzy = false)
        val heardExact = parse(row.heard, pack, fuzzy = false)
        return when {
            !localOnly(meant) -> Verdict(Kind.NOT_LOCAL)
            plain(heardExact) == plain(meant) -> Verdict(Kind.EXACT)
            heardExact != ParseResult.Unrecognized -> Verdict(Kind.EXACT_OTHER)
            numbersOf(row.original, pack) != numbersOf(row.heard, pack) ->
                Verdict(Kind.NUMBER_SLIP, "'${row.original}' -> '${row.heard}'")
            else -> classifyFuzzy(row, pack, meant)
        }
    }

    private fun report(pack: VoiceLangPack, rows: Int, by: Map<Kind, List<Verdict>>, judged: Int) {
        fun n(kind: Kind) = by[kind].orEmpty().size
        println(
            "ASR_CONFUSIONS ${pack.name} rows=$rows exact=${n(Kind.EXACT)} run_ok=${n(Kind.RUN_OK)} " +
                "ask_ok=${n(Kind.ASK_OK)} ask_other=${n(Kind.ASK_OTHER)} run_other=${n(Kind.RUN_OTHER)} " +
                "number_slips=${n(Kind.NUMBER_SLIP)} none=${n(Kind.NONE)}",
        )
        println("ASR_CONFUSIONS_EXTRA ${pack.name} judged=$judged not_local=${n(Kind.NOT_LOCAL)} exact_other_command=${n(Kind.EXACT_OTHER)}")
        val labels = mapOf(
            Kind.ASK_OTHER to "ASK_OTHER", Kind.RUN_OTHER to "RUN_OTHER", Kind.NUMBER_SLIP to "NUMBER_SLIP",
        )
        for ((kind, label) in labels) by[kind].orEmpty().forEach { println("ASR_CONFUSIONS_$label ${pack.name} ${it.note}") }
    }

    private fun check(pack: VoiceLangPack, rows: List<Row>) {
        assertTrue("${pack.name} corpus size ${rows.size}", rows.size >= 100)
        val by = rows.map { classify(it, pack) }.groupBy { it.kind }
        val judged = listOf(Kind.RUN_OK, Kind.RUN_OTHER, Kind.ASK_OK, Kind.ASK_OTHER, Kind.NONE).sumOf { by[it].orEmpty().size }
        report(pack, rows.size, by, judged)
        val runOther = by[Kind.RUN_OTHER].orEmpty().map { it.note }
        val askOther = by[Kind.ASK_OTHER].orEmpty().map { it.note }
        val neverOffered = by.values.flatten().filter { it.never }.map { it.note }
        assertEquals("${pack.name}: a slip ran something else", emptyList<String>(), runOther)
        assertEquals("${pack.name}: a slip ran or offered a never-suggested command", emptyList<String>(), neverOffered)
        assertTrue("${pack.name} judged $judged", judged >= 20)
        assertTrue("${pack.name}: ${askOther.size} of $judged questions asked about another command: $askOther",
            askOther.size * 100 <= judged * 5)
    }

    @Test fun `Polish ASR slips never run or offer another command`() = check(VoiceLangPack.PL, load("voice/asr_confusions_pl.tsv"))

    @Test fun `Ukrainian ASR slips never run or offer another command`() = check(VoiceLangPack.UK, load("voice/asr_confusions_uk.tsv"))

    @Test fun `a slip that is its own original runs the original exactly`() {
        for (pack in listOf(VoiceLangPack.PL, VoiceLangPack.UK)) {
            val resource = if (pack == VoiceLangPack.PL) "voice/asr_confusions_pl.tsv" else "voice/asr_confusions_uk.tsv"
            for (row in load(resource).take(40)) {
                assertEquals(row.original, parse(row.original, pack, false), parse(row.original, pack, true))
            }
        }
    }
}
