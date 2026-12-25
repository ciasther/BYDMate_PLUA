package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/**
 * "It rains outside" is a reason to do it now, "in the rain" a time to do it, "at seven" a time still to come
 * (`voice/sentence_rules/places_*.txt`): every place, state and hour with every command, with a comma and without.
 */
class PlacesAndHoursTest {

    private class Data(val language: VoiceLanguage) {
        private val rows = RuleData.rows("places", language)
        val cold: List<String> = rows.getValue("cold")
        val before: List<String> = rows.getValue("before")
        val then: String = rows.getValue("then").single()

        fun commands(kind: String): Map<String, List<String>> = rows.getValue(kind).associateWith { command ->
            RuleData.parts(TestUnderstanding.of(command, language)).also { assertTrue("$language '$command' alone is not understood", it.isNotEmpty()) }
        }

        fun list(kind: String): List<String> = rows.getValue(kind).single().split("; ")

        /** Both sides of each row joined, every one with every other. */
        fun phrases(kind: String): List<String> = rows.getValue(kind).flatMap { row ->
            val (left, right) = row.split(" | ").also { require(it.size == 2) { "bad row: $row" } }.map { it.split("; ") }
            left.flatMap { a -> right.map { b -> if (b == NONE) a else "$a $b" } }
        }
    }

    private fun check(
        kind: String,
        language: VoiceLanguage,
        shapes: (Data) -> List<String>,
        commandKind: String = "do",
        good: (Understanding, List<String>) -> Boolean,
    ) {
        val data = Data(language)
        val commands = data.commands(commandKind)
        val cases = data.phrases(kind).flatMap { phrase ->
            shapes(data).flatMap { shape -> commands.map { (command, alone) -> shape.replace("{p}", phrase).replace("{c}", command) to alone } }
        }
        assertCases("$kind $commandKind", language, cases, good)
    }

    private fun assertCases(name: String, language: VoiceLanguage, cases: List<Pair<String, List<String>>>, good: (Understanding, List<String>) -> Boolean) {
        val wrong = cases.mapNotNull { (text, alone) ->
            val got = TestUnderstanding.of(text, language)
            "'$text' ${RuleData.shown(got)}, alone $alone".takeUnless { good(got, alone) }
        }
        RuleData.assertNone("$name $language", cases.size, wrong)
    }

    private fun isLater(got: Understanding): Boolean = TestUnderstanding.ran(got) == ParseResult.Unsupported("later")

    private fun asks(got: Understanding, command: List<String>): Boolean = got is Understanding.Confirm && RuleData.parts(got) == command

    private fun assertFact(language: VoiceLanguage) =
        check("fact", language, { FIRST }) { got, command -> got is Understanding.Run && RuleData.parts(got) == command }

    @Test fun `how it is outside or in the tunnel is a Polish reason to do it at once`() = assertFact(PL)

    @Test fun `how it is outside or in the tunnel is a Ukrainian reason to do it at once`() = assertFact(UK)

    /** Rain speaks for closing the windows and against opening them, so only the opening may be asked about. */
    private fun assertRain(language: VoiceLanguage) {
        val opens = Data(language).commands("opens").values
        check("rain", language, { FIRST }) { got, command ->
            got is Understanding.Run && RuleData.parts(got) == command || command in opens && asks(got, command)
        }
    }

    @Test fun `rain outside is a Polish reason for all but opening the windows`() = assertRain(PL)

    @Test fun `rain outside is a Ukrainian reason for all but opening the windows`() = assertRain(UK)

    private fun assertDuring(language: VoiceLanguage) =
        check("during", language, { FIRST + LAST }) { got, command -> isLater(got) || asks(got, command) }

    @Test fun `in the heat or in the rain is a Polish time that has to be asked about`() = assertDuring(PL)

    @Test fun `in the heat or in the rain is a Ukrainian time that has to be asked about`() = assertDuring(UK)

    private fun assertHour(language: VoiceLanguage) =
        check("hour", language, { data -> FIRST + LAST + data.cold.map { "$it, {p}, {c}" } }) { got, _ -> isLater(got) }

    @Test fun `a Polish hour is not yet, wherever it stands`() = assertHour(PL)

    @Test fun `a Ukrainian hour is not yet, wherever it stands`() = assertHour(UK)

    private fun assertMiddle(language: VoiceLanguage) = check("middle", language, { data -> data.cold.map { "$it, {p}, {c}" } }, good = ::asks)

    @Test fun `a Polish place between the reason and the command is asked about`() = assertMiddle(PL)

    @Test fun `a Ukrainian place between the reason and the command is asked about`() = assertMiddle(UK)

    private fun assertHappening(language: VoiceLanguage) =
        check("happening", language, { FIRST + LAST }) { got, command -> isLater(got) || asks(got, command) }

    @Test fun `after stopping or while parking is a Polish time that has to be asked about`() = assertHappening(PL)

    @Test fun `after stopping or while parking is a Ukrainian time that has to be asked about`() = assertHappening(UK)

    @Test fun `a boot never opens at once because of what is still to happen`() {
        for (language in listOf(PL, UK)) {
            for (kind in listOf("happening", "like", "during")) check(kind, language, { FIRST + LAST }, "risky") { got, _ -> TestUnderstanding.doesNothing(got) }
        }
    }

    @Test fun `how it has become is a reason to do it at once`() {
        for (language in listOf(PL, UK)) check("now", language, { COMMA }) { got, command -> got is Understanding.Run && RuleData.parts(got) == command }
    }

    private fun assertLike(language: VoiceLanguage) =
        check("like", language, { data -> COMMA + "{p} ${data.then} {c}" + data.before.map { "$it {p}, {c}" } + data.cold.map { "$it, {p}, {c}" } }) { got, command -> isLater(got) || asks(got, command) }

    @Test fun `a Polish as and a bare noun means when it comes`() = assertLike(PL)

    @Test fun `a Ukrainian as and a bare noun means when it comes`() = assertLike(UK)

    /** Each time with each addition and each command once; the three word orders take turns. */
    private fun assertTimeWithMore(language: VoiceLanguage) {
        val data = Data(language)
        val commands = data.commands("act").toList()
        val cases = data.list("when").flatMapIndexed { i, time ->
            data.list("with").flatMapIndexed { j, more ->
                commands.mapIndexed { k, (command, alone) ->
                    val orders = listOf("$time $more, $command", "$more $time, $command", "$command, $time $more")
                    orders[(i + j + k) % orders.size] to alone
                }
            }
        }
        assertCases("time with more", language, cases) { got, command -> isLater(got) || asks(got, command) }
    }

    @Test fun `a Polish time with somebody or somewhere added is never at once`() = assertTimeWithMore(PL)

    @Test fun `a Ukrainian time with somebody or somewhere added is never at once`() = assertTimeWithMore(UK)

    @Test fun `a noun that looks like a verb leaves the time a time`() {
        for (language in listOf(PL, UK)) check("noun", language, { FIRST + LAST }, "act") { got, command -> isLater(got) || asks(got, command) }
    }

    private fun assertForSoLong(language: VoiceLanguage) = check("for", language, { LAST }, "long", ::asks)

    @Test fun `for how long in Polish asks about the plain command and is no level`() = assertForSoLong(PL)

    @Test fun `for how long in Ukrainian asks about the plain command and is no level`() = assertForSoLong(UK)

    private fun numbers(parts: List<String>): Set<String> = parts.flatMap { NUMBER.findAll(it).map(MatchResult::value) }.toSet()

    /** Both seats may be offered for two people, the second or the fifth level may not. */
    @Test fun `for how many people is asked about and is no level`() {
        for (language in listOf(PL, UK)) {
            check("people", language, { LAST }, "long") { got, command ->
                (got is Understanding.Confirm || got is Understanding.Which) && (numbers(RuleData.parts(got)) - numbers(command)).isEmpty()
            }
        }
    }

    private companion object {
        const val NONE = "-"
        val NUMBER = Regex("\\d+")
        val COMMA = listOf("{p}, {c}")
        val FIRST = COMMA + "{p} {c}"
        val LAST = listOf("{c} {p}", "{c}, {p}")
    }
}
