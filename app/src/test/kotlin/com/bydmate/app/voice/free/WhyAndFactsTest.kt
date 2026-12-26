package com.bydmate.app.voice.free

import com.bydmate.app.voice.RuGoldenCorpus
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/**
 * Why the driver wants something (`voice/sentence_rules/because_*.txt`): numbers, places, "so that it does not" and
 * plain facts belong to the reason, never to the command. Commands times reasons, compared with the command alone.
 */
class WhyAndFactsTest {

    private data class Case(val text: String, val command: String, val reason: String)

    private class Data(val language: VoiceLanguage) {
        private val rows = RuleData.rows("because", language)
        private val every = rows.getValue("do")
        private val anyOf = every + rows.getValue("more")
        val wishes = rows.getValue("wish").toSet()
        val mayAsk = rows["ask"].orEmpty().toSet()
        val routes = rows.getValue("route").toSet()

        /** The sentences whose fact tells what is meant, with the action asked about. */
        val clearer: Map<String, String> = rows.getValue("clearer").associate { it.substringBefore(" / ") to it.substringAfter(" / ") }

        /** Each command with each "why", and one command in turn with every other reason. */
        val pairs: List<Pair<String, String>> = rows.getValue("why").flatMap { why -> every.map { it to why } } +
            (rows.getValue("once") + mayAsk).mapIndexed { i, why -> anyOf[i % anyOf.size] to why }

        private val alone = anyOf.associateWith { TestUnderstanding.of(it, language) }

        fun alone(command: String): Understanding = alone.getValue(command).also {
            assertTrue("$language '$command' alone is not understood", RuleData.parts(it).isNotEmpty())
        }
    }

    /** The reason as a bare fact, or null for "so that ...", which cannot stand on its own. */
    private fun fact(reason: String): String? = BECAUSE.firstOrNull(reason::startsWith)?.let(reason::removePrefix)

    private fun assertCases(name: String, data: Data, cases: List<Case>, good: (Case, Understanding, Understanding) -> Boolean) {
        val wrong = cases.mapNotNull { case ->
            val got = TestUnderstanding.of(case.text, data.language)
            val alone = data.alone(case.command)
            "'${case.text}' ${RuleData.shown(got)}, alone ${RuleData.shown(alone)}".takeUnless { good(case, got, alone) }
        }
        RuleData.assertNone("$name ${data.language}", cases.size, wrong)
    }

    // --- the command, then why ---

    private fun assertReasonAfter(language: VoiceLanguage) {
        val data = Data(language)
        val cases = data.pairs.mapIndexed { i, (command, why) -> Case(command + SEPARATORS[i % 2] + why, command, why) }
        assertCases("reason after", data, cases) { case, got, alone ->
            RuleData.shown(got) == RuleData.shown(alone) || case.reason in data.mayAsk && TestUnderstanding.doesNothing(got)
        }
    }

    @Test fun `a Polish command does the same with a reason after it`() = assertReasonAfter(PL)

    @Test fun `a Ukrainian command does the same with a reason after it`() = assertReasonAfter(UK)

    // --- a fact, then the command ---

    /** What a fact that is itself a wish does when said alone, by the reason; empty for a plain fact. */
    private fun ownWishes(data: Data): (String) -> List<String> {
        val own = data.wishes.associateWith { RuleData.parts(TestUnderstanding.of(requireNotNull(fact(it)), data.language)) }
        return { own[it].orEmpty() }
    }

    private fun factCases(data: Data, separator: String): List<Case> =
        data.pairs.mapNotNull { (command, why) -> fact(why)?.let { Case(it + separator + command, command, why) } }

    /** Asking about the very same command is fine; a fact that is itself a wish may be met too, before the command. */
    private fun assertFactBefore(language: VoiceLanguage) {
        val data = Data(language)
        val own = ownWishes(data)
        assertCases("fact, command", data, factCases(data, ", ")) { case, got, alone ->
            val wanted = RuleData.parts(alone)
            val parts = RuleData.parts(got)
            data.clearer[case.text]?.let { return@assertCases got is Understanding.Confirm && parts == listOf(it) }
            parts == wanted || parts == own(case.reason) + wanted ||
                case.reason in data.routes && (parts == own(case.reason) || got !is Understanding.Run && got != Understanding.None) ||
                case.reason in data.mayAsk && TestUnderstanding.doesNothing(got)
        }
    }

    @Test fun `a Polish fact before a command does not change it`() = assertFactBefore(PL)

    @Test fun `a Ukrainian fact before a command does not change it`() = assertFactBefore(UK)

    /** Without the comma nothing tells the fact from the command: silence, a question or "not yet" will do, another action will not. */
    private fun assertNothingElseRuns(language: VoiceLanguage) {
        val data = Data(language)
        val own = ownWishes(data)
        assertCases("fact command", data, factCases(data, " ")) { case, got, alone ->
            val allowed = RuleData.parts(alone) + own(case.reason) + LATER
            TestUnderstanding.doesNothing(got) || RuleData.parts(got).all { it in allowed }
        }
    }

    @Test fun `a Polish fact run into a command never makes it another one`() = assertNothingElseRuns(PL)

    @Test fun `a Ukrainian fact run into a command never makes it another one`() = assertNothingElseRuns(UK)

    // --- whole sentences with the result written down ---

    private fun written(u: Understanding): String = when (u) {
        is Understanding.Run -> "RUN " + RuGoldenCorpus.render(u.result)
        is Understanding.Confirm -> "ASK? " + RuGoldenCorpus.render(u.result)
        is Understanding.Which -> "WHICH " + u.options.joinToString(" | ") { it.commands.joinToString("+") }
        is Understanding.HowMuch -> "HOWMUCH ${u.slot}"
        Understanding.None -> "-"
    }

    private fun assertSaid(language: VoiceLanguage) {
        val rows = SAID.flatMap { RuleData.lines(it, language) }
        val wrong = rows.mapNotNull { row ->
            val (text, result) = row.split(" / ").also { require(it.size == 2) { "bad row: $row" } }
            val got = written(TestUnderstanding.of(text, language))
            "'$text' $got, expected $result".takeUnless { Regex(result).matches(got) }
        }
        RuleData.assertNone("said $language", rows.size, wrong)
    }

    @Test fun `Polish numbers, times, questions and second thoughts mean what they say`() = assertSaid(PL)

    @Test fun `Ukrainian numbers, times, questions and second thoughts mean what they say`() = assertSaid(UK)

    private companion object {
        val BECAUSE = listOf("bo ", "бо ")
        val SAID = listOf("said", "several")
        const val LATER = "UNSUPPORTED:later"

        /** Recognised speech has no commas, typed text has: the cases take them in turn. */
        val SEPARATORS = listOf(" ", ", ")
    }
}
