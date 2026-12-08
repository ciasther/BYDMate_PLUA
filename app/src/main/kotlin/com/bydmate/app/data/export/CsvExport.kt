package com.bydmate.app.data.export

import com.bydmate.app.data.local.entity.ChargeEntity
import com.bydmate.app.data.local.entity.TripEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Outcome of a CSV save: [fileName] is the saved file, null when the write failed. */
data class CsvExportMessage(val fileName: String?)

object CsvExport {
    private const val SEPARATOR = ";"
    private const val NEWLINE = "\r\n"
    private const val QUOTED_CHARS = ";\"\n\r"
    private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    fun build(headers: List<String>, rows: List<List<String>>): String =
        (listOf(headers) + rows).joinToString(separator = NEWLINE, postfix = NEWLINE) { row ->
            row.joinToString(SEPARATOR) { escape(it) }
        }

    fun toBytes(csv: String): ByteArray = BOM + csv.toByteArray(Charsets.UTF_8)

    internal fun escape(field: String): String =
        if (field.any { it in QUOTED_CHARS }) {
            "\"" + field.replace("\"", "\"\"") + "\""
        } else {
            field
        }
}

object HistoryCsv {
    private val TRIP_HEADERS = listOf(
        "start", "end", "distance_km", "kwh", "kwh_per_100km", "cost",
        "fuel_liters", "fuel_cost", "soc_start", "soc_end",
    )
    private val CHARGE_HEADERS = listOf(
        "start", "end", "type", "kwh", "cost", "soc_start", "soc_end", "max_power_kw", "lat", "lon",
    )

    fun trips(trips: List<TripEntity>, zone: ZoneId = ZoneId.systemDefault()): String =
        CsvExport.build(
            TRIP_HEADERS,
            trips.map {
                listOf(
                    iso(it.startTs, zone), iso(it.endTs, zone), num(it.distanceKm, 2), num(it.kwhConsumed, 2),
                    num(it.kwhPer100km, 2), num(it.cost, 2), num(it.fuelLiters, 2), num(it.fuelCost, 2),
                    it.socStart?.toString().orEmpty(), it.socEnd?.toString().orEmpty(),
                )
            },
        )

    fun charges(charges: List<ChargeEntity>, zone: ZoneId = ZoneId.systemDefault()): String =
        CsvExport.build(
            CHARGE_HEADERS,
            charges.map {
                listOf(
                    iso(it.startTs, zone), iso(it.endTs, zone), it.type.orEmpty(), num(it.kwhCharged, 2),
                    num(it.cost, 2), it.socStart?.toString().orEmpty(), it.socEnd?.toString().orEmpty(),
                    num(it.maxPowerKw, 1), num(it.lat, 6), num(it.lon, 6),
                )
            },
        )

    private fun iso(ts: Long?, zone: ZoneId): String =
        ts?.let { DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.ofEpochMilli(it).atZone(zone)) }.orEmpty()

    private fun num(v: Double?, decimals: Int): String =
        v?.let { String.format(Locale.US, "%.${decimals}f", it) }.orEmpty()
}
