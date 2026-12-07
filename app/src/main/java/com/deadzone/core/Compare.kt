package com.deadzone.core

import kotlin.math.abs

data class Sample(val id: String, val mbps: Double)

data class Comparison(
    val median: Double,
    val fasterThan: Int,
    val total: Int,
    val unusualIds: Set<String>,
)

/**
 * Compares your speed with anonymous readings at the same spot on the same router.
 * Compare speeds, not signal bars: phones read signal differently.
 * Flagged readings are left out. A reading far below the rest is marked Unusual.
 */
object Compare {
    fun compare(mine: Double, others: List<Sample>, flagged: Set<String> = emptySet()): Comparison? {
        val valid = others.filter { it.id !in flagged }
        if (valid.isEmpty()) return null
        val med = median(valid.map { it.mbps })
        val mad = median(valid.map { abs(it.mbps - med) })
        val unusual = valid.filter { s ->
            val farBelow = if (mad > 0.0) s.mbps < med - 2 * mad else true
            s.mbps < med * 0.5 && farBelow
        }.map { it.id }.toSet()
        return Comparison(med, valid.count { it.mbps < mine }, valid.size, unusual)
    }
}
