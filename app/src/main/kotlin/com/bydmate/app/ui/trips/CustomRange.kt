package com.bydmate.app.ui.trips

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Picker dates (UTC midnight millis) to device-zone bounds covering the whole end day.
 * Reversed dates are swapped.
 */
fun customRangeMillis(
    startUtcMs: Long,
    endUtcMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Pair<Long, Long> {
    val a = utcDay(startUtcMs)
    val b = utcDay(endUtcMs)
    val first = minOf(a, b)
    val last = maxOf(a, b)
    val from = first.atStartOfDay(zone).toInstant().toEpochMilli()
    val to = last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
    return from to to
}

private fun utcDay(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

fun customRangeLabel(from: Long?, to: Long?): String? {
    if (from == null || to == null) return null
    val fmt = java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT)
    return "${fmt.format(java.util.Date(from))} – ${fmt.format(java.util.Date(to))}"
}
