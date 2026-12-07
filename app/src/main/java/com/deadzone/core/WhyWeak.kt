package com.deadzone.core

import kotlin.math.hypot

enum class CauseType { FAR_FROM_ROUTER, WALLS, CROWDED_CHANNEL, EVENING_SLOWDOWN }
enum class Confidence { LIKELY, POSSIBLE }
data class Cause(val type: CauseType, val confidence: Confidence)

data class HourSample(val hour: Int, val mbps: Double)

data class WhyInput(
    val grid: FloorGrid,
    val spot: Cell,
    val router: Cell?,
    val spotDbm: Int?,
    val bestDbmOnFloor: Int?,
    /** Other networks seen on the same Wi-Fi channel in the scan. */
    val nearbyOnSameChannel: Int?,
    /** Speeds at this spot with the hour of day they were measured. */
    val hourly: List<HourSample>,
)

/**
 * Ranks causes by what the user's own data supports. A cause that has no evidence is not listed.
 * Likely means the data clearly supports it; Possible means it only partly does.
 */
object WhyWeak {
    fun explain(i: WhyInput): List<Cause> {
        val out = mutableListOf<Cause>()

        // 1. Far from the router: signal much lower than the best spot, or a long way across the floor.
        val dbmGap = if (i.spotDbm != null && i.bestDbmOnFloor != null) i.bestDbmOnFloor - i.spotDbm else null
        val diag = hypot((i.grid.cols - 1).toDouble(), (i.grid.rows - 1).toDouble()).coerceAtLeast(1.0)
        val ratio = i.router?.let { distance(i.spot, it) / diag }
        when {
            (dbmGap != null && dbmGap >= 20) || (ratio != null && ratio >= 0.6) ->
                out += Cause(CauseType.FAR_FROM_ROUTER, Confidence.LIKELY)
            (dbmGap != null && dbmGap >= 10) || (ratio != null && ratio >= 0.4) ->
                out += Cause(CauseType.FAR_FROM_ROUTER, Confidence.POSSIBLE)
        }

        // 2. Walls the user marked between the spot and the router.
        val walls = i.router?.let { wallsBetween(i.grid, i.spot, it) } ?: 0
        when {
            walls >= 2 -> out += Cause(CauseType.WALLS, Confidence.LIKELY)
            walls == 1 -> out += Cause(CauseType.WALLS, Confidence.POSSIBLE)
        }

        // 3. Crowded channel: many other networks on the same channel.
        val n = i.nearbyOnSameChannel ?: 0
        when {
            n >= 8 -> out += Cause(CauseType.CROWDED_CHANNEL, Confidence.LIKELY)
            n >= 4 -> out += Cause(CauseType.CROWDED_CHANNEL, Confidence.POSSIBLE)
        }

        // 4. Evening slowdown: slow readings bunch into a few hours while other hours are fine.
        val slow = i.hourly.filter { it.mbps < Thresholds.FAIR_MBPS }
        val fine = i.hourly.filter { it.mbps >= Thresholds.FAIR_MBPS }
        if (slow.size >= 2 && fine.size >= 2) {
            val window = (0..23).maxOf { start ->
                slow.count { ((it.hour - start + 24) % 24) <= 2 }
            }
            val bunched = window >= 2 && window >= slow.size - 1
            if (bunched) {
                out += Cause(
                    CauseType.EVENING_SLOWDOWN,
                    if (slow.size >= 4) Confidence.LIKELY else Confidence.POSSIBLE,
                )
            }
        }

        // Likely first, then the order above.
        return out.sortedBy { it.confidence.ordinal }
    }
}
