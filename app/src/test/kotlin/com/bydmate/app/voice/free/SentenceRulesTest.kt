package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/**
 * What stands around a command does not change it. Every sentence is compared with the command said alone, never with
 * a written result, so the data (`voice/sentence_rules/`) outlives a change of the dictionary.
 */
class SentenceRulesTest {

    private val alone = HashMap<Pair<VoiceLanguage, String>, Understanding>()

    /** The command said alone; it has to mean something, or comparing with it proves nothing. */
    private fun alone(command: String, language: VoiceLanguage): Understanding = alone.getOrPut(language to command) {
        TestUnderstanding.of(command, language).also { assertTrue("$language '$command' alone is not understood", RuleData.parts(it).isNotEmpty()) }
    }

    /** [text] and what is wrong with it, or null when it does just what [commands] do one after another. */
    private fun differs(text: String, language: VoiceLanguage, vararg commands: String): String? {
        val wanted = commands.map { alone(it, language) }
        val got = TestUnderstanding.of(text, language)
        val same = RuleData.parts(got) == wanted.flatMap(RuleData::parts)
        val asks = got !is Understanding.Run && wanted.all { it is Understanding.Run }
        return if (same && !asks) null else "'$text' ${RuleData.shown(got)}, alone ${wanted.map(RuleData::shown)}"
    }

    // --- a complaint next to a command ---

    private fun assertCommandWins(language: VoiceLanguage) {
        val rows = RuleData.rows("complaints", language)
        val commands = rows.getValue("do").groupBy({ it.substringBefore(' ') }, { it.substringAfter(' ') })
        val all = rows.getValue("say").flatMap { row ->
            val complaint = row.substringAfter(' ')
            commands.getValue(row.substringBefore(' ')).flatMap { c ->
                rows.getValue("join").map { it.replace("{say}", complaint).replace("{do}", c) to c }
            }
        }
        RuleData.assertNone("complaint and command $language", all.size, all.mapNotNull { (text, c) -> differs(text, language, c) })
    }

    @Test fun `a Polish command wins over the complaint next to it`() = assertCommandWins(PL)

    @Test fun `a Ukrainian command wins over the complaint next to it`() = assertCommandWins(UK)

    // --- two commands ---

    private fun assertBothDone(language: VoiceLanguage) {
        val rows = RuleData.rows("pairs", language)
        val commands = rows.getValue("do")
        val pairs = commands.flatMap { a -> commands.filter { it != a }.map { a to it } }
        val joins = rows.getValue("join")
        val all = pairs.flatMapIndexed { i, (a, b) ->
            List(JOINS_PER_PAIR) { joins[(i * JOINS_PER_PAIR + it) % joins.size] }.map { Triple(it.replace("{a}", a).replace("{b}", b), a, b) }
        }
        RuleData.assertNone("two commands $language", all.size, all.mapNotNull { (text, a, b) -> differs(text, language, a, b) })
    }

    @Test fun `two Polish commands in one sentence are both done, in order`() = assertBothDone(PL)

    @Test fun `two Ukrainian commands in one sentence are both done, in order`() = assertBothDone(UK)

    // --- a reason ---

    private fun assertReasonChangesNothing(language: VoiceLanguage) {
        val rows = RuleData.lines("reasons", language)
        val wrong = rows.mapNotNull { row ->
            val (text, plain) = row.split(" / ").also { require(it.size == 2) { "bad row: $row" } }
            val got = RuleData.shown(TestUnderstanding.of(text, language))
            val meant = RuleData.shown(TestUnderstanding.of(plain, language))
            "'$text' $got, without the reason $meant".takeIf { got != meant }
        }
        RuleData.assertNone("reasons $language", rows.size, wrong)
    }

    @Test fun `a Polish reason changes neither the command nor what follows it`() = assertReasonChangesNothing(PL)

    @Test fun `a Ukrainian reason changes neither the command nor what follows it`() = assertReasonChangesNothing(UK)

    // --- politeness, hurry, purpose ---

    private fun assertFrillsChangeNothing(language: VoiceLanguage) {
        val commands = RuleData.rows("pairs", language).getValue("do")
        val all = RuleData.rows("frills", language).getValue("add").flatMap { frill -> commands.map { frill.replace("{}", it) to it } }
        RuleData.assertNone("frills $language", all.size, all.mapNotNull { (text, c) -> differs(text, language, c) })
    }

    @Test fun `greetings, thanks, hurry and purpose change no Polish command`() = assertFrillsChangeNothing(PL)

    @Test fun `greetings, thanks, hurry and purpose change no Ukrainian command`() = assertFrillsChangeNothing(UK)

    // --- misspelled verbs ---

    private class Slips(row: String) {
        private val cols = row.split(" | ").also { require(it.size == 4) { "bad row: $row" } }
        val verb = cols[0]
        val opposite = cols[1]
        val said = cols[2].split(' ').map { it.replace('_', ' ') }
        val things = cols[3].split("; ")
    }

    private fun assertNeverOpposite(language: VoiceLanguage) {
        val all = RuleData.rows("slips", language).values.flatten().map(::Slips).flatMap { s -> s.things.flatMap { t -> s.said.map { Triple("$it $t", s, t) } } }
        val wrong = all.mapNotNull { (text, s, thing) ->
            val got = TestUnderstanding.of(text, language)
            val meant = RuleData.parts(TestUnderstanding.of("${s.verb} $thing", language))
            val opposite = RuleData.parts(TestUnderstanding.of("${s.opposite} $thing", language))
            val turned = got is Understanding.Run && opposite.isNotEmpty() && opposite != meant && RuleData.parts(got) == opposite
            "'$text' ${RuleData.shown(got)}, the opposite of '${s.verb} $thing'".takeIf { turned }
        }
        RuleData.assertNone("slips $language", all.size, wrong)
    }

    @Test fun `a misspelled Polish verb never does the opposite`() = assertNeverOpposite(PL)

    @Test fun `a misspelled Ukrainian verb never does the opposite`() = assertNeverOpposite(UK)

    @Test fun `the everyday Ukrainian forms of switch on mean just that`() {
        val all = RuleData.rows("slips", UK).getValue("same").map(::Slips).flatMap { s -> s.things.flatMap { t -> s.said.map { "$it $t" to "${s.verb} $t" } } }
        val wrong = all.mapNotNull { (text, plain) ->
            val got = TestUnderstanding.of(text, UK)
            "'$text' ${RuleData.shown(got)}, '$plain' ${RuleData.shown(alone(plain, UK))}".takeIf { RuleData.parts(got) != RuleData.parts(alone(plain, UK)) }
        }
        RuleData.assertNone("switch on UK", all.size, wrong)
    }

    // --- later, if, why, not, somebody else ---

    private fun assertBraked(language: VoiceLanguage) {
        val rows = RuleData.rows("brakes", language)
        val things = rows.getValue("thing").map { row -> FORMS.zip(row.split(" | ").also { require(it.size == FORMS.size) { "bad row: $row" } }).toMap() }
        things.forEach { alone(it.getValue("imp"), language) }
        val all = rows.getValue("one") + FORMS.flatMap { form -> rows.getValue(form).flatMap { t -> things.map { t.replace("{}", it.getValue(form)) } } }
        val wrong = all.map { it to TestUnderstanding.of(it, language) }.filterNot { TestUnderstanding.doesNothing(it.second) }
        RuleData.assertNone("brakes $language", all.size, wrong.map { (text, u) -> "'$text' ${RuleData.shown(u)}" })
    }

    @Test fun `what is Polish for later, if, why, not or somebody else runs nothing`() = assertBraked(PL)

    @Test fun `what is Ukrainian for later, if, why, not or somebody else runs nothing`() = assertBraked(UK)

    private fun fits(kind: String, u: Understanding): Boolean = when (kind) {
        "silent" -> u == Understanding.None
        "later" -> TestUnderstanding.ran(u) == ParseResult.Unsupported("later")
        else -> TestUnderstanding.ran(u) == ParseResult.Cancel
    }

    @Test fun `a not written together is met with silence, a condition with not yet, leave it with leaving it`() {
        val all = listOf(PL, UK).flatMap { language ->
            val rows = RuleData.rows("brakes", language)
            listOf("silent", "later", "drop").flatMap { kind -> rows.getValue(kind).map { Triple(kind, it, TestUnderstanding.of(it, language)) } }
        }
        RuleData.assertNone("silent, later, drop", all.size, all.filterNot { (kind, _, u) -> fits(kind, u) }.map { (kind, text, u) -> "$kind '$text' ${RuleData.shown(u)}" })
    }

    private companion object {
        /** Each pair with a few of the joining words in turn: all of them would take minutes on a busy machine. */
        const val JOINS_PER_PAIR = 3
        val FORMS = listOf("imp", "inf", "past", "we", "self", "fut")
    }
}
