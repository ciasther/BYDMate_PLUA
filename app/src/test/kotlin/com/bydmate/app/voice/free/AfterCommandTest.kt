package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.RuGoldenCorpus
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Test

/** A word or two right after a command and about it (`voice/sentence_rules/talk_*.txt`): "stop", "a bit more", "too hot". */
class AfterCommandTest {

    private fun openings(r: ParseResult): Map<String, Int> = RuGoldenCorpus.apertures(TestUnderstanding.commands(r).joinToString("+"))

    /** Every opening [first] moved is moved on by [then], [way] is 1 for wider and -1 for narrower. */
    private fun movedOn(first: ParseResult, then: ParseResult, way: Int): Boolean {
        val before = openings(first)
        val after = openings(then)
        return before.isNotEmpty() && before.keys == after.keys && before.all { (door, share) -> (after.getValue(door) - share) * way > 0 }
    }

    private fun isMeant(meant: String, first: ParseResult, got: Understanding, sameWords: (String) -> Understanding): Boolean = when {
        meant == "-" -> TestUnderstanding.doesNothing(got)
        meant == "WIDER" -> movedOn(first, TestUnderstanding.ran(got), 1)
        meant == "NARROWER" -> movedOn(first, TestUnderstanding.ran(got), -1)
        meant.startsWith("RUN ") -> got is Understanding.Run && RuGoldenCorpus.render(got.result) == meant.removePrefix("RUN ")
        else -> sameWords(meant).let { it != Understanding.None && RuleData.shown(it) == RuleData.shown(got) }
    }

    /** What the turn leaves in memory; null when it means nothing, which fails the row. */
    private fun remembered(said: String, language: VoiceLanguage, before: TurnMemory?): TurnMemory? {
        val u = TestUnderstanding.of(said, language, before)
        return (TestUnderstanding.asked(u) ?: TestUnderstanding.ran(u)).takeIf { it != ParseResult.Unrecognized }?.let { TurnMemory(it, said) }
    }

    private fun assertTalk(language: VoiceLanguage) {
        val rows = RuleData.lines("talk", language)
        val wrong = rows.mapNotNull { row ->
            val turns = row.split(" / ").also { require(it.size >= 3) { "bad row: $row" } }
            val memory = turns.dropLast(2).fold(null) { before: TurnMemory?, said -> remembered(said, language, before) }
            val got = TestUnderstanding.of(turns[turns.size - 2], language, memory)
            val good = memory != null && isMeant(turns.last(), memory.result, got) { TestUnderstanding.of(it, language, memory) }
            "'$row' ${RuleData.shown(got)} after ${memory?.result?.let(RuGoldenCorpus::render)}".takeUnless { good }
        }
        RuleData.assertNone("after a command $language", rows.size, wrong)
    }

    @Test fun `a Polish word after the command is about that command`() = assertTalk(VoiceLanguage.PL)

    @Test fun `a Ukrainian word after the command is about that command`() = assertTalk(VoiceLanguage.UK)
}
