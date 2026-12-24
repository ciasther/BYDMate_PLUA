package com.bydmate.app.voice.free

import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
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

    private companion object {
        val TITLED = listOf("PLAY:", "SEARCH:", "YOUTUBE:", "APP_LAUNCH:", "PLACE:")
    }
}
