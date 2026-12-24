package com.bydmate.app.voice.speech

import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTableTest {

    private fun table(vararg lines: String, language: VoiceLanguage = VoiceLanguage.PL) =
        SpeechTable.parse(lines.joinToString("\n"), language)

    private fun assertBadLine(line: Int, reason: String, vararg lines: String) {
        val e = assertThrows(IllegalArgumentException::class.java) { table(*lines) }
        assertTrue(e.message, e.message.orEmpty().startsWith("line $line: "))
        assertTrue(e.message, reason in e.message.orEmpty())
    }

    @Test fun `both shipped tables load`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) assertNotNull(SpeechTable.load(language).row("车窗关闭"))
    }

    @Test fun `a language without a table is an error, not an empty table`() {
        val e = assertThrows(IllegalArgumentException::class.java) { SpeechTable.load(VoiceLanguage.EN) }
        assertTrue(e.message, "speech_en.tsv" in e.message.orEmpty())
    }

    @Test fun `comments and blank lines are skipped but counted`() {
        val t = table("# head", "", "A\tPytać\tRobię\tguzik")
        assertEquals("Robię", t.row("A")?.doing?.head)
        assertBadLine(4, "columns", "# head", "", "A\tPytać\tRobię\tguzik", "B\tPytać\tRobię")
    }

    @Test fun `a row with a missing, empty or extra column names its line`() {
        assertBadLine(1, "columns", "A\tPytać\tRobię")
        assertBadLine(1, "columns", "A\t\tRobię\tguzik")
        assertBadLine(1, "columns", "A\tPytać\tRobię\tguzik\tjeszcze")
    }

    @Test fun `duplicates, other slots, two ranges and broken bars name their line`() {
        assertBadLine(2, "duplicate", "A\tPytać\tRobię\tguzik", "A\tInaczej\tInaczej\tguzik")
        assertBadLine(2, "duplicate", "X{1..3}\tP\tR\tg", "X2\tP\tR\tg")
        assertBadLine(1, "unknown slot", "A\tPytać {co}\tRobię\tguzik")
        assertBadLine(1, "unknown slot", "A\tPytać {n}\tRobię\tguzik")
        assertBadLine(1, "one range", "X{1..2} + Y{1..3}\tP\tR\tg")
        assertBadLine(1, "one range", "X{3..1}\tP\tR\tg")
        assertBadLine(1, "object bars", "A\tZamknąć |okno\tRobię\tguzik")
        assertBadLine(1, "object bars", "A\t|okno| zamknąć\tRobię\tguzik")
    }

    @Test fun `a range is a row for each number, borders included`() {
        val t = table("X{16..18}\tUstawić {deg}\tUstawiam {n}\t{lvl}")
        assertEquals("Ustawić 16 stopni", t.row("X16")?.question?.head)
        assertEquals("18 poziomów", t.row("X18")?.option)
        assertNull(t.row("X15"))
        assertNull(t.row("X19"))
    }

    @Test fun `numbers take the form of their language`() {
        val row = "X{1..25}\t{deg}\t{pct}\t{lvl}"
        val pl = table(row)
        val uk = table(row, language = VoiceLanguage.UK)
        fun said(t: SpeechTable, n: Int) = t.row("X$n")!!.let { listOf(it.question.head, it.doing.head, it.option) }
        assertEquals(listOf("1 stopień", "1 procent", "1 poziom"), said(pl, 1))
        assertEquals(listOf("2 stopnie", "2 procent", "2 poziomy"), said(pl, 2))
        assertEquals(listOf("5 stopni", "5 procent", "5 poziomów"), said(pl, 5))
        assertEquals(listOf("12 stopni", "12 procent", "12 poziomów"), said(pl, 12))
        assertEquals(listOf("21 stopni", "21 procent", "21 poziomów"), said(pl, 21))
        assertEquals(listOf("1 градус", "1 відсоток", "1 рівень"), said(uk, 1))
        assertEquals(listOf("3 градуси", "3 відсотки", "3 рівні"), said(uk, 3))
        assertEquals(listOf("11 градусів", "11 відсотків", "11 рівнів"), said(uk, 11))
        assertEquals(listOf("21 градус", "21 відсоток", "21 рівень"), said(uk, 21))
    }

    @Test fun `the largest known set wins, the rest keeps its order`() {
        val t = table("A\ta\ta\ta", "B\tb\tb\tb", "C\tc\tc\tc", "A + B\tab\tab\tab", "A + B + C\tabc\tabc\tabc")
        fun heads(vararg c: String) = t.rows(c.toList())?.map { it.option }
        assertEquals(listOf("abc"), heads("C", "A", "B"))
        assertEquals(listOf("ab"), heads("B", "A"))
        assertEquals(listOf("c", "a"), heads("C", "A"))
        assertEquals(listOf("a"), heads("A", "A"))
        assertEquals(emptyList<String>(), heads())
        assertNull(heads("A", "Z"))
    }

    // --- joining ---

    private val joiner = SpeechJoiner(and = "i", then = "oraz", more = "jeszcze")

    private fun join(vararg parts: String) = joiner.join(parts.map(SpeechPart::parse))

    @Test fun `one, two and three things`() {
        assertEquals("Zamykam dach", join("Zamykam |dach|"))
        assertEquals("Zamykam dach i okna", join("Zamykam |dach|", "Zamykam |okna|"))
        assertEquals("Zamykam dach i włączam klimę", join("Zamykam |dach|", "Włączam |klimę|"))
        assertEquals("Zamykam dach, włączam klimę i blokuję drzwi", join("Zamykam |dach|", "Włączam |klimę|", "Blokuję |drzwi|"))
    }

    @Test fun `sentences that hold an and are joined by oraz`() {
        assertEquals("Zamykam dach i okna oraz włączam klimę", join("Zamykam |dach|", "Zamykam |okna|", "Włączam |klimę|"))
    }

    @Test fun `past three the rest is a number`() {
        assertEquals(
            "Zamykam dach, włączam klimę, blokuję drzwi i jeszcze 1",
            join("Zamykam |dach|", "Włączam |klimę|", "Blokuję |drzwi|", "Grzeję |fotel|"),
        )
    }

    @Test fun `the same thing twice is said once, another tail is another sentence`() {
        assertEquals("Zamykam dach", join("Zamykam |dach|", "Zamykam |dach|"))
        assertEquals("Grzeję fotel, poziom 1, i grzeję kierownicę, poziom 2", join("Grzeję |fotel|, poziom 1", "Grzeję |kierownicę|, poziom 2"))
    }

    @Test fun `a name fills its slot in every piece`() {
        assertEquals(SpeechPart("Gram Abba", null, ""), SpeechPart.parse("Gram {name}").named("Abba"))
        assertEquals(SpeechPart("Gram ", "Abba", "!"), SpeechPart.parse("Gram |{name}|!").named("Abba"))
    }
}
