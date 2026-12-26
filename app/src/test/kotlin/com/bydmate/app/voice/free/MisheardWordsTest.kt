package com.bydmate.app.voice.free

import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A word heard wrong inside a command does not change the command (`voice/sentence_rules/heard_*.txt`): nothing is
 * left out, added or turned round, whether it is done at once or asked about.
 */
class MisheardWordsTest {

    private fun assertSameCommand(language: VoiceLanguage) {
        val rows = RuleData.lines("heard", language)
        val wrong = rows.mapNotNull { row ->
            val (heard, said) = row.split(" / ").also { require(it.size == 2) { "bad row: $row" } }
            val wanted = RuleData.parts(TestUnderstanding.of(said, language))
            assertTrue("$language '$said' said well is not understood", wanted.isNotEmpty())
            val got = TestUnderstanding.of(heard, language)
            val same = (got is Understanding.Run || got is Understanding.Confirm) && RuleData.parts(got) == wanted
            "'$heard' ${RuleData.shown(got)}, said well $wanted".takeUnless { same }
        }
        RuleData.assertNone("heard wrong $language", rows.size, wrong)
    }

    @Test fun `a Polish word heard wrong leaves the command as it was`() = assertSameCommand(VoiceLanguage.PL)

    @Test fun `a Ukrainian word heard wrong leaves the command as it was`() = assertSameCommand(VoiceLanguage.UK)
}
