package com.deadzone.core

import java.time.Instant
import java.time.ZoneId

object Export {
    private fun esc(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** All readings as CSV text, so the user can open them in a spreadsheet. */
    fun csv(placeNames: Map<Long, String>, readings: List<Reading>, zone: ZoneId = ZoneId.systemDefault()): String {
        val sb = StringBuilder("place,square_col,square_row,time,down_mbps,up_mbps,delay_ms,jitter_ms,loss_pct,signal_dbm,signal_type\n")
        readings.sortedBy { it.timeMillis }.forEach { r ->
            fun d(v: Double?) = v?.let { "%.1f".format(java.util.Locale.US, it) } ?: ""
            sb.append(esc(placeNames[r.placeId] ?: "")).append(',')
                .append(r.cell.col + 1).append(',').append(r.cell.row + 1).append(',')
                .append(Instant.ofEpochMilli(r.timeMillis).atZone(zone).toLocalDateTime()).append(',')
                .append(d(r.downMbps)).append(',').append(d(r.upMbps)).append(',').append(d(r.delayMs)).append(',')
                .append(d(r.jitterMs)).append(',').append(d(r.lossPct)).append(',')
                .append(r.signalDbm ?: "").append(',').append(r.signalKind.name.lowercase()).append('\n')
        }
        return sb.toString()
    }
}

object Hourly {
    /** Typical (median) speed for each hour of the day that has any readings. */
    fun medianByHour(samples: List<HourSample>): Map<Int, Double> =
        samples.groupBy { it.hour }.mapValues { (_, l) -> median(l.map { it.mbps }) }.toSortedMap()
}
