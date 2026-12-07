package com.deadzone.core

import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow

data class PlacementResult(
    val suggested: Cell,
    val before: List<List<Double>>,
    val after: List<List<Double>>,
    val weakBefore: Int,
    val weakAfter: Int,
    val readingsUsed: Int,
)

/**
 * Router placement advice. The model is deliberately simple and explainable:
 * speed = peak x exp(-k x distance) x (wall factor ^ walls).
 * It is fitted to the user's own readings, then every allowed router position is tried.
 * The result is an estimate; the app asks the user to test again after moving the router.
 */
object RouterPlacement {
    const val WALL_FACTOR = 0.6
    const val MIN_READINGS = 3

    fun predict(grid: FloorGrid, router: Cell, peak: Double, k: Double): List<List<Double>> =
        (0 until grid.rows).map { r ->
            (0 until grid.cols).map { c ->
                val cell = Cell(c, r)
                peak * exp(-k * distance(cell, router)) * WALL_FACTOR.pow(wallsBetween(grid, cell, router))
            }
        }

    private fun weakCount(map: List<List<Double>>) = map.sumOf { row -> row.count { it < Thresholds.FAIR_MBPS } }
    private fun mean(map: List<List<Double>>) = map.sumOf { it.sum() } / map.sumOf { it.size }

    /** Fits peak and k to the readings by a small grid search. */
    internal fun fit(grid: FloorGrid, readings: Map<Cell, Double>, router: Cell): Pair<Double, Double> {
        val top = readings.values.max()
        var best = Pair(top, 0.3)
        var bestErr = Double.MAX_VALUE
        for (peakScale in listOf(1.0, 1.25, 1.5, 2.0)) {
            val peak = top * peakScale
            var k = 0.05
            while (k <= 1.0001) {
                var err = 0.0
                for ((cell, v) in readings) {
                    val p = peak * exp(-k * distance(cell, router)) * WALL_FACTOR.pow(wallsBetween(grid, cell, router))
                    err += (p - v) * (p - v)
                }
                if (err < bestErr) {
                    bestErr = err
                    best = Pair(peak, k)
                }
                k += 0.05
            }
        }
        return best
    }

    /**
     * Suggests the allowed position with the fewest predicted weak cells.
     * Ties go to the higher average speed, then to the position nearest the current router.
     * Returns null when there are too few readings to say anything honest.
     */
    fun suggest(
        grid: FloorGrid,
        readings: Map<Cell, Double>,
        currentRouter: Cell,
        allowed: Set<Cell>? = null,
    ): PlacementResult? {
        if (readings.size < MIN_READINGS) return null
        val (peak, k) = fit(grid, readings, currentRouter)
        val before = predict(grid, currentRouter, peak, k)
        val candidates = (allowed ?: grid.cells.toSet()).filter { grid.contains(it) }
        if (candidates.isEmpty()) return null
        var bestCell = currentRouter
        var bestPrediction = before
        var bestWeak = weakCount(before)
        var bestMean = mean(before)
        for (c in candidates) {
            val p = predict(grid, c, peak, k)
            val w = weakCount(p)
            val m = mean(p)
            val closer = distance(c, currentRouter) < distance(bestCell, currentRouter)
            val better = w < bestWeak ||
                (w == bestWeak && m > bestMean + 1e-9) ||
                (w == bestWeak && Math.abs(m - bestMean) <= 1e-9 && closer)
            if (better) {
                bestCell = c; bestPrediction = p; bestWeak = w; bestMean = m
            }
        }
        return PlacementResult(bestCell, before, bestPrediction, weakCount(before), bestWeak, readings.size)
    }
}
