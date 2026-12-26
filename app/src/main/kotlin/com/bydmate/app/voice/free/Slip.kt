package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** A driver who puts a wish right in the same breath: "zamknij okna, znaczy otwórz", "nie, otwórz". Pure. */
internal class Slip(private val memory: TurnMemory?, private val read: (String, TurnMemory?) -> Understanding) {

    /** What stands behind the mark is the next turn; it counts alone when it is about what stands ahead. */
    fun of(text: String): Understanding {
        val whole = read(text, memory)
        val wish = NO.matchEntire(text)?.let { read(it.groupValues[1], memory) }?.takeIf { it.acts() }?.let(Caution::mended)
        // "włącz klimę, to znaczy po dwudziestej" is for later.
        return wish ?: (if (Exit.result(whole) is ParseResult.Unsupported) null else amended(text))?.takeIf { Exit.result(it) != Exit.result(whole) } ?: whole
    }

    private fun amended(text: String): Understanding? {
        val (ahead, behind) = AMENDS.matchEntire(text)?.destructured ?: return null
        val first = (read(ahead, memory) as? Understanding.Run)?.takeIf { it.acts() }?.result?.takeUnless(::several) ?: return null
        val said = read(behind, TurnMemory(first, ahead)).takeIf { it.acts() || Exit.result(it) in OFF } ?: return null
        if (!said.acts()) return Understanding.Run(ParseResult.Cancel, Via.FREE)
        val leans = ((said as? Understanding.Run)?.via ?: (said as? Understanding.Confirm)?.via) == Via.CONTEXT
        // "przepraszam, dziecko płacze z tyłu": a guess at a place among unknown words puts nothing right.
        val guessed = leans && said is Understanding.Confirm && !Caution.risky(said.result) && read(behind, null) == Understanding.None
        return said.takeIf { !guessed && (leans || alike(first, Exit.result(it))) }?.let(Caution::mended)
    }

    /** "zamknij okna, włącz klimę, znaczy wyłącz": nobody can tell how much is taken back. */
    private fun several(r: ParseResult): Boolean =
        r is ParseResult.Sequence || Results.commands(r).mapTo(HashSet()) { CommandShape.frame(it)?.objects }.size > 1

    private fun alike(a: ParseResult, b: ParseResult?): Boolean =
        b != null && (b == Opposite.of(a) || things(a).let { if (it.isEmpty()) a::class == b::class else it.any(things(b)::contains) })

    private fun things(r: ParseResult): Set<String> =
        Results.commands(r).flatMap { CommandShape.frame(it)?.objects.orEmpty() }.mapTo(HashSet()) { it.removeSuffix("s") }

    private companion object {
        val OFF = setOf(ParseResult.Cancel, ParseResult.Undo)

        /** "nie, otwieraj okien" is "nie otwieraj" with a comma too many: only a verb of one act is told. */
        const val ONCE = "(?:zamknij|otwórz|włącz|wyłącz|ustaw|uchyl|przymknij|domknij|podgrzej|nagrzej|ogrzej|schłodź|schłódź|ochłodź|zrób|daj|puść|ścisz|wycisz|" +
            "pogłośnij|podgłośnij|zgaś|zapal|zwiększ|zmniejsz|podkręć|opuść|podnieś|odsłoń|zasłoń|zasuń|rozsuń|przełącz|uruchom|odpal|" +
            "znajdź|pokaż|zagraj|odblokuj|zablokuj|zmień|złóż|rozłóż|wyświetl|zatrzymaj|wznów|cofnij|nastaw|zadzwoń|wyznacz|poprowadź)(?:cie)?(?=[ ,.!?]|$)"
        const val FORBIDS = "(?!(?:.* )?(?!(?:daj|dodaj|zagraj|zatrzymaj|odblokuj|zablokuj)[ ,.!?])(?:\\S+[au]j|grzej|chłodź|gaś|rób)(?:cie)?(?:[ ,.!?]|$))"
        const val NEVER = "(?!(?:на|до|в|у|додому|не|дякую|спасибі|зачекай|почекай|чекай|стривай|стій|стоп|досить|все|усе|добре)[ ,.!?])"
        const val KINDLY = "(?: (?:cię|was|bardzo|najmocniej|мені|мене|будь ласка|дуже))"
        const val SORRY = "(?:to znaczy|znaczy|w sensie|przepraszam|wybacz|sorry|sory|tfu|тобто|в сенсі|у сенсі|точніше|вибачте|вибач|перепрошую|сорі|тьху)$KINDLY*(?=[ ,.!?])[ ,.!?]*"

        /** "przepraszam, że krzyczę" only explains, "przepraszam, i dach" adds, "przepraszam cię" is kind. */
        const val TOLD = "(?!(?:że|za|bo|ale|що|за|бо|але|i|oraz|a także|jeszcze|і|й|та|ще|а також|cię|was|bardzo|najmocniej|мені|мене|будь ласка|дуже)(?:[ ,.!?]|$))" +
            "(?!(?:.* )?(?:też|także|również|теж|також)(?:[ ,.!?]|$))"
        val NO = Regex("\\s*(?:(?:nie(?: no)?[,.!] *)+(?=(?:(?:to|lepiej|może|po prostu) )*$ONCE)|(?:(?:та |ну )?ні[,.!] *)+$NEVER)(\\S.*)", RegexOption.IGNORE_CASE)
        val AMENDS = Regex("(.*?\\S)[,.;!?] *(?:$SORRY|nie[,.!] *$FORBIDS|ні[,.!] *)+$TOLD([^ ,.!?].*)", RegexOption.IGNORE_CASE)
    }
}
