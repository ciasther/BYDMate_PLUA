package com.bydmate.app.voice.free

import com.bydmate.app.data.automation.AppActions
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.RuGoldenCorpus
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The least that may be understood: for the grid the counts already reached, which it must not fall below again. */
private const val MIN_GRID_PL = 4782.0 / 4788
private const val MIN_GRID_UK = 4875.0 / 4884
private const val MIN_LIST_PL = 0.99
private const val MIN_LIST_UK = 0.99

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/**
 * Plain requests for everything in the car (`voice/plain_requests`): every way of asking with every thing, and a list
 * of sentences with their results. The share understood is a regression guard; that nothing is ever done, or offered,
 * the other way round is absolute.
 */
class PlainRequestsTest {

    private enum class Verdict { GOOD, OPPOSITE, OTHER }

    private data class Judged(val text: String, val got: String, val verdict: Verdict)

    private fun lines(name: String): List<String> {
        val resource = "voice/plain_requests/$name"
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resource)) { "missing $resource" }
        return stream.bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotBlank() && !it.startsWith("#") }
    }

    /** What is done or offered: parts of a sequence and options of a question on their own. */
    private fun parts(u: Understanding): List<String> = when (u) {
        is Understanding.Run -> parts(u.result)
        is Understanding.Confirm -> parts(u.result)
        is Understanding.Which -> u.options.flatMap { it.commands }
        else -> emptyList()
    }

    private fun parts(r: ParseResult): List<String> = when (r) {
        is ParseResult.Sequence -> r.parts.flatMap(::parts)
        is ParseResult.Command -> r.commands
        else -> listOf(RuGoldenCorpus.render(r))
    }

    private fun shown(u: Understanding) = "${u::class.simpleName} ${parts(u).joinToString(" | ")}"

    /** App actions are written by their short id in the data ("sentry_on"), as the lexicon does. */
    private fun code(written: String): String =
        AppActions.voice(written.removePrefix("ACTION:"))?.let { RuGoldenCorpus.render(ParseResult.AppAction(it)) } ?: written

    private fun report(name: String, all: List<Judged>, atLeast: Double) {
        val good = all.count { it.verdict == Verdict.GOOD }
        println("PLAIN_REQUESTS $name $good/${all.size}")
        all.filter { it.verdict == Verdict.OTHER }.forEach { println("PLAIN_REQUESTS_MISSED $name '${it.text}' ${it.got}") }
        val opposite = all.filter { it.verdict == Verdict.OPPOSITE }.map { "'${it.text}' ${it.got}" }
        assertEquals("$name: the opposite of the request", emptyList<String>(), opposite)
        assertTrue("$name: only $good of ${all.size}", good >= all.size * atLeast)
    }

    // --- every pattern with every thing ---

    private class Thing(line: String) {
        private val cols = line.split('\t').also { require(it.size == 7) { "bad row: $line" } }
        val isGap = cols[0] == "gap"
        val on = cols[1].split('/')
        val off = cols[2].split('/')

        fun put(template: String): String =
            template.replace("{n}", cols[3]).replace("{b}", cols[4]).replace("{d}", cols[5]).replace("{i}", cols[6])
    }

    /** Length of the longest of [codes] in [part]: a code may hold another, as "off" does "on" in 关闭后视镜加热. */
    private fun fit(part: String, codes: List<String>): Int = codes.map(::code).filter { it in part }.maxOfOrNull { it.length } ?: 0

    private fun gridVerdict(u: Understanding, good: List<String>, bad: List<String>, mayMiss: Boolean): Verdict {
        if (u == Understanding.None) return if (mayMiss) Verdict.GOOD else Verdict.OTHER
        val fits = parts(u).map { fit(it, good) to fit(it, bad) }
        val anyGood = fits.any { (g, b) -> g > b }
        val anyBad = fits.any { (g, b) -> b > g }
        return when {
            anyBad && !(anyGood && u is Understanding.Which) -> Verdict.OPPOSITE
            anyGood || u is Understanding.Which && "WHICH" in good -> Verdict.GOOD
            else -> Verdict.OTHER
        }
    }

    private fun grid(language: VoiceLanguage): List<Judged> {
        val things = lines("things_${language.code}.tsv").map(::Thing)
        return lines("patterns_${language.code}.txt").flatMap { line ->
            val wish = line.substringBefore(' ')
            val template = line.substringAfter(' ')
            things.filter { it.isGap == (wish == "open" || wish == "close") }.map { thing ->
                val (good, bad) = if (wish == "on" || wish == "open") thing.on to thing.off else thing.off to thing.on
                val text = thing.put(template.removePrefix("?"))
                val u = TestUnderstanding.of(text, language)
                Judged(text, shown(u), gridVerdict(u, good, bad, mayMiss = template.startsWith("?")))
            }
        }
    }

    @Test fun `every plain Polish way of asking works with every thing in the car`() = report("grid pl", grid(PL), MIN_GRID_PL)

    @Test fun `every plain Ukrainian way of asking works with every thing in the car`() = report("grid uk", grid(UK), MIN_GRID_UK)

    // --- sentences with their results ---

    private fun fits(u: Understanding, wanted: String): Boolean {
        val written = wanted.trimStart('!', '?')
        val asks = u !is Understanding.Run
        return when {
            wanted == "-" -> u == Understanding.None
            wanted.startsWith("!") && asks || wanted.startsWith("?") && !asks -> false
            written == "WHICH" -> u is Understanding.Which
            else -> parts(u).any { code(written) in it }
        }
    }

    /** The opposites of a code, by the list alone: the signs, and the commands that undo each other. */
    private fun opposites(wanted: String): List<String> {
        val c = wanted.trimStart('!', '?')
        val signed = listOf("TEMP:", "STEP:", "VOL:").any(c::startsWith)
        return when {
            signed && '+' in c -> listOf(c.replace('+', '-'))
            signed && '-' in c -> listOf(c.replace('-', '+'))
            else -> UNDOING.filter { c in it.toList() }.map { if (it.first == c) it.second else it.first }
        }
    }

    private fun afterAll(turns: List<String>, language: VoiceLanguage): Understanding {
        var memory: TurnMemory? = null
        var last: Understanding = Understanding.None
        for (turn in turns) {
            last = TestUnderstanding.of(turn, language, memory)
            memory = (TestUnderstanding.asked(last) ?: (last as? Understanding.Run)?.result)?.let { TurnMemory(it, turn) }
        }
        return last
    }

    private fun list(language: VoiceLanguage): List<Judged> = lines("list_${language.code}.tsv").map { line ->
        val (said, expected) = line.split('\t').also { require(it.size == 2) { "bad row: $line" } }
        val wanted = expected.split(" | ").map(String::trim)
        val u = afterAll(said.split(" > "), language)
        val verdict = when {
            wanted.any { fits(u, it) } -> Verdict.GOOD
            wanted.flatMap(::opposites).any { it in parts(u) } -> Verdict.OPPOSITE
            else -> Verdict.OTHER
        }
        Judged(said, "$expected, got ${shown(u)}", verdict)
    }

    @Test fun `complaints, requests and courtesies of a Polish driver mean what they say`() = report("list pl", list(PL), MIN_LIST_PL)

    @Test fun `complaints, requests and courtesies of a Ukrainian driver mean what they say`() = report("list uk", list(UK), MIN_LIST_UK)

    private companion object {
        val UNDOING = listOf(
            "自动空调" to "关闭空调", "打开车内灯" to "关闭车内灯", "打开日行灯" to "关闭日行灯", "氛围灯打开" to "氛围灯关闭",
            "后视镜加热" to "关闭后视镜加热", "吹前挡" to "关闭吹前挡", "内循环" to "外循环", "主驾座椅加热1档" to "主驾座椅加热关闭",
            "车窗全开" to "车窗关闭", "车窗通风" to "车窗关闭", "副驾打开100" to "副驾打开0", "后右打开100" to "后右打开0",
            "MEDIA:play" to "MEDIA:pause", "VOL:unmute" to "VOL:mute",
        )
    }
}
