package com.bydmate.app.data.automation

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VoiceLanguage
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the car reads right now; [data] and [rangeKm] are null when there is no fresh reading. */
internal data class SpeechReadings(val data: DiParsData?, val rangeKm: Double?, val time: String)

/** [text] is empty when nothing is left to say; [missing]: a sentence was dropped for lack of a reading. */
internal data class FilledSpeech(val text: String, val missing: Boolean)

/** The {markers} of a "speak" rule. Both the Polish and the Ukrainian name always work. */
internal enum class SpeechPlaceholder(val pl: String, val uk: String) {
    BATTERY("bateria", "батарея"),
    RANGE("zasięg", "запас"),
    OUTSIDE_TEMP("temperatura", "температура"),
    CABIN_TEMP("temperatura_w_aucie", "температура_в_авто"),
    SPEED("prędkość", "швидкість"),
    TIME("godzina", "година"),
    WINDOWS("okna", "вікна"),
}

internal object SpeechPlaceholders {
    private val marker = Regex("\\{([^{}]+)\\}")
    private val sentenceBreak = Regex("(?<=[.!?…])\\s+|\\n+")

    private class Value(val text: String?, val missing: Boolean = text == null)

    /** [text] without the markers: what tells the language of the rule. */
    fun plainText(text: String): String = text.replace(marker, " ")

    /** A sentence with a marker that has nothing to say (no reading, or no window open) is left out. */
    fun fill(text: String, readings: SpeechReadings, language: VoiceLanguage): FilledSpeech {
        var missing = false
        val sentences = text.split(sentenceBreak).mapNotNull { sentence ->
            var drop = false
            val filled = marker.replace(sentence) { match ->
                val placeholder = find(match.groupValues[1]) ?: return@replace match.value
                val value = value(placeholder, readings, language == VoiceLanguage.UK)
                if (value.missing) missing = true
                if (value.text == null) drop = true
                value.text.orEmpty()
            }
            filled.takeIf { !drop && it.isNotBlank() }
        }
        return FilledSpeech(sentences.joinToString(" "), missing)
    }

    private fun find(name: String): SpeechPlaceholder? = SpeechPlaceholder.entries.firstOrNull {
        it.pl.equals(name, ignoreCase = true) || it.uk.equals(name, ignoreCase = true)
    }

    private fun value(placeholder: SpeechPlaceholder, readings: SpeechReadings, uk: Boolean): Value {
        val data = readings.data
        return when (placeholder) {
            SpeechPlaceholder.BATTERY -> Value(data?.soc?.takeIf { it in 1..100 }?.let { percent(it, uk) })
            SpeechPlaceholder.RANGE -> Value(readings.rangeKm?.let { kilometres(it.roundToInt(), uk) })
            SpeechPlaceholder.OUTSIDE_TEMP -> Value(data?.exteriorTemp?.let { degrees(it, uk) })
            SpeechPlaceholder.CABIN_TEMP -> Value(data?.insideTemp?.let { degrees(it, uk) })
            SpeechPlaceholder.SPEED -> Value(data?.speed?.let { speed(it, uk) })
            SpeechPlaceholder.TIME -> Value(readings.time)
            SpeechPlaceholder.WINDOWS -> openWindows(data, uk)
        }
    }

    private fun percent(n: Int, uk: Boolean): String =
        if (uk) "$n ${VehicleQuestion.plural(n, "відсоток", "відсотки", "відсотків")}" else "$n procent"

    private fun kilometres(n: Int, uk: Boolean): String = "$n " +
        if (uk) VehicleQuestion.plural(n, "кілометр", "кілометри", "кілометрів")
        else polishPlural(n, "kilometr", "kilometry", "kilometrów")

    private fun speed(n: Int, uk: Boolean): String =
        kilometres(n, uk) + if (uk) " на годину" else " na godzinę"

    private fun degrees(t: Int, uk: Boolean): String {
        val n = abs(t)
        return if (uk) {
            (if (t < 0) "мінус " else "") + "$n ${VehicleQuestion.plural(n, "градус", "градуси", "градусів")}"
        } else {
            (if (t < 0) "minus " else "") + "$n ${polishPlural(n, "stopień", "stopnie", "stopni")}"
        }
    }

    private fun polishPlural(n: Int, one: String, few: String, many: String): String = when {
        n == 1 -> one
        n % 10 in 2..4 && n % 100 !in 12..14 -> few
        else -> many
    }

    private fun openWindows(data: DiParsData?, uk: Boolean): Value {
        val windows = listOf(data?.windowFL, data?.windowFR, data?.windowRL, data?.windowRR)
        val names = if (uk) {
            listOf("вікно водія", "вікно пасажира", "ліве заднє вікно", "праве заднє вікно", "люк")
        } else {
            listOf("okno kierowcy", "okno pasażera", "lewe tylne okno", "prawe tylne okno", "szyberdach")
        }
        val open = names.zip(windows + data?.sunroof).filter { (_, percent) -> (percent ?: 0) > 0 }.map { it.first }
        if (open.isNotEmpty()) return Value(open.joinToString(", "))
        // All closed is not a missing reading: there is simply nothing to report.
        return Value(null, missing = windows.any { it == null })
    }
}
