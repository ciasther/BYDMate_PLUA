package com.bydmate.app.voice.free

import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val PL = VoiceLanguage.PL
private val UK = VoiceLanguage.UK

/**
 * An everyday word next to a command (`voice/sentence_rules/words_*.txt`), whether it belongs there or was only heard
 * so, neither turns the command round nor adds another one: not even as a question.
 */
class NeighbourWordsTest {

    private class Command(val text: String, val done: List<String>, val opposite: List<String>, val forPerson: List<String>)

    private class Data(val language: VoiceLanguage) {
        private val rows = RuleData.rows("words", language)
        val commands: List<Command> = rows.getValue("do").map { row ->
            val cols = row.split(" | ").also { require(it.size in 2..3) { "bad row: $row" } }
            Command(cols[0], parts(cols[0]), parts(cols[1]), cols.getOrNull(2)?.let(::parts).orEmpty())
        }

        private fun parts(text: String): List<String> = RuleData.parts(TestUnderstanding.of(text, language)).also {
            assertTrue("$language '$text' alone is not understood", it.isNotEmpty())
        }

        fun words(kind: String): List<String> = rows.getValue(kind).flatMap { split(it) }.distinct()

        private fun split(row: String): List<String> = row.split(' ').map { it.replace('_', ' ') }
    }

    private fun assertWords(name: String, data: Data, cases: List<Pair<String, Command>>, good: (Command, Understanding) -> Boolean) {
        val read = cases.map { (text, command) -> Triple(text, command, TestUnderstanding.of(text, data.language)) }
        println("NEIGHBOUR_WORDS $name ${data.language} nothing understood ${read.count { it.third == Understanding.None }}/${read.size}")
        val wrong = read.filterNot { (_, command, got) -> good(command, got) }
        RuleData.assertNone("$name ${data.language}", read.size, wrong.map { (text, command, got) -> "'$text' ${RuleData.shown(got)}, alone ${command.done}" })
    }

    /** A refusal, an answer or a cancel moves nothing in the car, so it is not another action. */
    private fun onlySaid(part: String): Boolean = SAID.any(part::startsWith)

    private fun nothingElse(command: Command, got: Understanding): Boolean = RuleData.parts(got).all { it in command.done || onlySaid(it) }

    /** Every word in every place; two commands in turn with each, so that a word meets all of them. */
    private fun inTurn(data: Data, kind: String): List<Pair<String, Command>> =
        inTurn(data, data.words(kind))

    private fun inTurn(data: Data, words: List<String>): List<Pair<String, Command>> =
        words.flatMapIndexed { w, word ->
            LAYOUTS.flatMapIndexed { l, layout ->
                List(PER_LAYOUT) { data.commands[(w + l * PER_LAYOUT + it) % data.commands.size] }.map { layout(word, it.text) to it }
            }
        }

    private fun assertNothingElse(language: VoiceLanguage) {
        val data = Data(language)
        assertWords("everyday word", data, inTurn(data, "word"), ::nothingElse)
    }

    @Test fun `an everyday Polish word next to a command adds and turns nothing`() = assertNothingElse(PL)

    @Test fun `an everyday Ukrainian word next to a command adds and turns nothing`() = assertNothingElse(UK)

    @Test fun `somebody spoken to does not narrow the windows, only a seat may be theirs`() {
        for (data in listOf(Data(PL), Data(UK))) {
            assertWords("person", data, inTurn(data, "person")) { command, got -> nothingElse(command, got) || RuleData.parts(got) == command.forPerson }
        }
    }

    @Test fun `snow or going home may be asked about, never done at once`() {
        for (data in listOf(Data(PL), Data(UK))) {
            for (word in data.words("meant")) {
                assertWords("'$word'", data, inTurn(data, listOf(word))) { command, got ->
                    nothingElse(command, got) || got !is Understanding.Run
                }
            }
        }
    }

    @Test fun `each language has about 250 everyday words, none of them on two lists`() {
        for (data in listOf(Data(PL), Data(UK))) {
            val lists = listOf("word", "person", "end", "changes", "meant").map(data::words)
            val everyday = lists[0].size + lists[1].size + lists.last().size
            assertTrue("${data.language} $everyday", everyday >= 250)
            assertEquals("${data.language}", emptyList<String>(), lists.flatten().groupBy { it }.filterValues { it.size > 1 }.keys.toList())
        }
    }

    private fun all(data: Data, kind: String, layouts: List<(String, String) -> String>): List<Pair<String, Command>> =
        data.words(kind).flatMap { word -> layouts.flatMap { layout -> data.commands.map { layout(word, it.text) to it } } }

    @Test fun `enough or stop before a command leaves just the command`() {
        for (data in listOf(Data(PL), Data(UK))) {
            assertWords("end word first", data, all(data, "end", LAYOUTS.take(2))) { command, got -> RuleData.parts(got) == command.done }
        }
    }

    @Test fun `enough or stop after a command takes it back or changes nothing, and never does the opposite`() {
        for (data in listOf(Data(PL), Data(UK))) {
            assertWords("end word last", data, all(data, "end", LAYOUTS.drop(2))) { command, got -> RuleData.parts(got).let { it == command.done || it == CANCEL } }
        }
    }

    @Test fun `even a word that changes a command does not make it the opposite`() {
        for (data in listOf(Data(PL), Data(UK))) {
            assertWords("changing word", data, all(data, "changes", LAYOUTS)) { command, got ->
                TestUnderstanding.doesNothing(got) || RuleData.parts(got).none { it in command.opposite }
            }
        }
    }

    private companion object {
        val LAYOUTS = listOf<(String, String) -> String>({ word, c -> "$word $c" }, { word, c -> "$word, $c" }, { word, c -> "$c, $word" })
        const val PER_LAYOUT = 2
        val CANCEL = listOf("CANCEL")
        val SAID = listOf("UNSUPPORTED:", "ASK:", "CANCEL")
    }
}
