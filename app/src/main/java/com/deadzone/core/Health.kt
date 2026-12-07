package com.deadzone.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

enum class CongestionLevel(val word: String) { LOW("Low"), MEDIUM("Medium"), HIGH("High") }

data class RepeatedOutage(val day: DayOfWeek, val hour: Int, val count: Int)

/** Indicative estimates only. They are never presented as confirmed causes. */
object Health {
    private fun clamp01(x: Double) = x.coerceIn(0.0, 1.0)

    /**
     * Congestion estimate from delay jumps, lost data and jitter.
     * [delaySpikeRatio] is the slow-end delay divided by the typical delay.
     */
    fun congestion(avgJitterMs: Double, avgLossPct: Double, delaySpikeRatio: Double): CongestionLevel {
        val score = 0.35 * clamp01(avgJitterMs / 50.0) +
            0.35 * clamp01(avgLossPct / 5.0) +
            0.30 * clamp01((delaySpikeRatio - 1.0) / 4.0)
        return when {
            score < 0.25 -> CongestionLevel.LOW
            score < 0.55 -> CongestionLevel.MEDIUM
            else -> CongestionLevel.HIGH
        }
    }

    /** Outages that repeat on the same weekday and hour, at least twice. */
    fun repeatedOutages(times: List<Long>, zone: ZoneId): List<RepeatedOutage> =
        times.map { Instant.ofEpochMilli(it).atZone(zone) }
            .groupBy { Pair(it.dayOfWeek, it.hour) }
            .filter { it.value.size >= 2 }
            .map { RepeatedOutage(it.key.first, it.key.second, it.value.size) }
            .sortedWith(compareBy({ it.day }, { it.hour }))
}
