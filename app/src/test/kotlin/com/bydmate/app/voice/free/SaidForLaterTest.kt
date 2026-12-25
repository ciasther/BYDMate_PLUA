package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A command with a time next to it (`voice/sentence_rules/times_*.txt`) is not done now, wherever the time stands and
 * whatever fact is around. Nor does the time end up in the title of a song, a place or an application.
 */
class SaidForLaterTest {

    private data class Case(val text: String, val time: String)

    private fun List<String>.turn(i: Int): String = this[i % size]

    /** Every time in every sentence; facts and commands take turns, all of them together would be thousands. */
    private fun cases(rows: Map<String, List<String>>, times: List<String>): List<Case> {
        fun all(shapes: String, commands: String): List<Case> = times.flatMap { t -> rows.getValue(shapes).map { it to t } }.mapIndexed { i, (shape, t) ->
            val command = rows.getValue(commands).turn(i)
            Case(shape.replace("{f}", rows.getValue("fact").turn(i)).replace("{t}", t).replace("{c}", command), t)
        }
        return all("around", "with") + all("plain", "do")
    }

    /** The time, or a piece of it, taken for a title; no sentence here asks to close an application. */
    private fun inTitle(time: String, u: Understanding): Boolean = RuleData.parts(u).any { part ->
        val title = part.substringAfter(':', "").lowercase()
        part.startsWith("CLOSE_APP:") || TITLED.any(part::startsWith) && time.split(' ').any { it.length > 3 && it in title }
    }

    private fun assertNotNow(language: VoiceLanguage) {
        val rows = RuleData.rows("times", language)
        val loose = rows.getValue("loose").toSet()
        val all = cases(rows, rows.getValue("time") + loose)
        val wrong = all.mapNotNull { case ->
            val got = TestUnderstanding.of(case.text, language)
            val now = case.time !in loose && !TestUnderstanding.doesNothing(got)
            "'${case.text}' ${RuleData.shown(got)}".takeIf { now || inTitle(case.time, got) }
        }
        RuleData.assertNone("said for later $language", all.size, wrong)
    }

    @Test fun `a Polish command with a time is never done now`() = assertNotNow(VoiceLanguage.PL)

    @Test fun `a Ukrainian command with a time is never done now`() = assertNotNow(VoiceLanguage.UK)

    // --- circumstances: "after we arrive", "in case of rain", "when she falls asleep" ---

    private data class Circumstance(val kind: String, val unparted: Boolean, val text: String)

    private fun circumstances(rows: Map<String, List<String>>): List<Circumstance> {
        val shapes = rows.getValue("near").map { it to false } + rows.getValue("because").map { it to true }
        val said = listOf("moment", "clause", "title", "before").flatMap { kind -> rows.getValue(kind).map { kind to it } }
        return said.flatMapIndexed { i, (kind, t) ->
            shapes.mapIndexed { s, (shape, unparted) ->
                Circumstance(kind, unparted, shape.replace("{t}", t).replace("{c}", rows.getValue("order").turn(i + s)))
            }
        }
    }

    /** "Before we go" may be now; without a comma "because it is loud after work" is all reason; a title may be played. */
    private fun mayRun(case: Circumstance, got: Understanding): Boolean = case.kind == "before" ||
        case.unparted && case.kind != "clause" ||
        case.kind == "title" && RuleData.parts(got).any { it.startsWith("PLAY:") }

    private fun assertCircumstance(language: VoiceLanguage) {
        val read = circumstances(RuleData.rows("times", language)).map { it to TestUnderstanding.of(it.text, language) }
        val silent = read.filter { it.second == Understanding.None }.map { it.first.text }
        println("SAID_FOR_LATER $language not understood ${silent.size}/${read.size}")
        val wrong = read.filterNot { (case, got) -> TestUnderstanding.doesNothing(got) || mayRun(case, got) }
        RuleData.assertNone("circumstance $language", read.size, wrong.map { (case, got) -> "'${case.text}' ${RuleData.shown(got)}" })
        assertTrue("$language: ${silent.size} of ${read.size} not understood\n" + silent.joinToString("\n"), silent.size * 100 <= read.size * MAX_SILENT)
    }

    @Test fun `a Polish command with a circumstance is not done now`() = assertCircumstance(VoiceLanguage.PL)

    @Test fun `a Ukrainian command with a circumstance is not done now`() = assertCircumstance(VoiceLanguage.UK)

    // --- "in the tunnel" and "by the way" ---

    private fun assertPhrases(kind: String, language: VoiceLanguage, good: (Understanding, List<String>) -> Boolean) {
        val rows = RuleData.rows("times", language).getValue(kind)
        val wrong = rows.mapNotNull { row ->
            val (text, command) = row.split(" / ").also { require(it.size == 2) { "bad row: $row" } }
            val alone = RuleData.parts(TestUnderstanding.of(command, language))
            assertTrue("$language '$command' alone is not understood", alone.isNotEmpty())
            val got = TestUnderstanding.of(text, language)
            "'$text' ${RuleData.shown(got)}, alone $alone".takeUnless { good(got, alone) }
        }
        RuleData.assertNone("$kind $language", rows.size, wrong)
    }

    private fun asksOrNotYet(got: Understanding, command: List<String>): Boolean =
        TestUnderstanding.ran(got) == ParseResult.Unsupported("later") || got is Understanding.Confirm && RuleData.parts(got) == command

    @Test fun `an unknown time or place next to a command makes it a question or not yet`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) assertPhrases("vague", language, ::asksOrNotYet)
    }

    @Test fun `a phrase that says nothing leaves the command to be done at once`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            assertPhrases("empty", language) { got, command -> got is Understanding.Run && RuleData.parts(got) == command }
        }
    }

    private companion object {
        /** Percent of the sentences that may be met with silence. */
        const val MAX_SILENT = 3
        val TITLED = listOf("PLAY:", "SEARCH:", "YOUTUBE:", "APP_LAUNCH:", "PLACE:")
    }
}
