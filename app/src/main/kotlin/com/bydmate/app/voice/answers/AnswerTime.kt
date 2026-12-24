package com.bydmate.app.voice.answers

import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Durations and clock times of the Polish and Ukrainian answers. */
internal object AnswerTime {

    /** "2 godziny 5 minut". */
    fun duration(minutes: Int, uk: Boolean): String = joinTime(minutes, if (uk) HOURS_UK else HOURS_PL, if (uk) MIN_UK else MIN_PL, uk)

    /** "około 2 godzin 5 minut": the Polish "około" takes the genitive, "приблизно" keeps the form. */
    fun about(minutes: Int, uk: Boolean): String =
        if (uk) "приблизно ${duration(minutes, true)}" else "około ${joinTime(minutes, HOURS_OF_PL, MIN_OF_PL, false)}"

    private fun joinTime(
        minutes: Int,
        hours: Triple<String, String, String>,
        mins: Triple<String, String, String>,
        uk: Boolean,
    ): String {
        val h = minutes / 60
        val m = minutes % 60
        return listOfNotNull(
            if (h > 0) AnswerWords.count(h, hours, uk) else null,
            if (m > 0 || h == 0) AnswerWords.count(m, mins, uk) else null,
        ).joinToString(" ")
    }

    fun clock(ms: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(ms).atZone(zone).let { String.format(Locale.ROOT, "%d:%02d", it.hour, it.minute) }

    private val HOURS_PL = Triple("godzina", "godziny", "godzin")
    private val HOURS_OF_PL = Triple("godziny", "godzin", "godzin")
    private val HOURS_UK = Triple("година", "години", "годин")
    private val MIN_PL = Triple("minuta", "minuty", "minut")
    private val MIN_OF_PL = Triple("minuty", "minut", "minut")
    private val MIN_UK = Triple("хвилина", "хвилини", "хвилин")
}
