package com.deadzone.core

import kotlin.math.hypot
import kotlin.math.pow

/** A wall drawn on the floor layout, in cell-centre coordinates (cell (c, r) has its centre at (c, r)). */
data class Wall(val x1: Double, val y1: Double, val x2: Double, val y2: Double)

data class FloorGrid(val cols: Int, val rows: Int, val walls: List<Wall> = emptyList()) {
    val cells: List<Cell> get() = (0 until rows).flatMap { r -> (0 until cols).map { c -> Cell(c, r) } }
    fun contains(c: Cell) = c.col in 0 until cols && c.row in 0 until rows
}

/** Value of one map cell. [measured] is false for cells filled by estimation. */
data class HeatCell(val value: Double, val measured: Boolean) {
    val status: Status get() = statusForMbps(value)
}

fun distance(a: Cell, b: Cell): Double = hypot((a.col - b.col).toDouble(), (a.row - b.row).toDouble())

private fun orient(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double): Double =
    (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)

/** True when segment p1-p2 properly crosses segment q1-q2. */
internal fun segmentsCross(
    p1x: Double, p1y: Double, p2x: Double, p2y: Double,
    q1x: Double, q1y: Double, q2x: Double, q2y: Double,
): Boolean {
    val d1 = orient(q1x, q1y, q2x, q2y, p1x, p1y)
    val d2 = orient(q1x, q1y, q2x, q2y, p2x, p2y)
    val d3 = orient(p1x, p1y, p2x, p2y, q1x, q1y)
    val d4 = orient(p1x, p1y, p2x, p2y, q2x, q2y)
    return d1 * d2 < 0 && d3 * d4 < 0
}

/** Number of marked walls between two cells. */
fun wallsBetween(grid: FloorGrid, a: Cell, b: Cell): Int = grid.walls.count { w ->
    segmentsCross(a.col.toDouble(), a.row.toDouble(), b.col.toDouble(), b.row.toDouble(), w.x1, w.y1, w.x2, w.y2)
}

object HeatMap {
    const val WALL_FACTOR = 0.5

    /**
     * Fills the map. Measured cells keep their value. Other cells are estimated by inverse-distance
     * weighting: nearer readings count more, and a reading behind a marked wall counts less.
     * Returns rows of cells; a cell is null while there is nothing to estimate from.
     */
    fun fill(grid: FloorGrid, measured: Map<Cell, Double>, power: Double = 2.0): List<List<HeatCell?>> =
        (0 until grid.rows).map { r ->
            (0 until grid.cols).map { c ->
                val cell = Cell(c, r)
                val own = measured[cell]
                when {
                    own != null -> HeatCell(own, true)
                    measured.isEmpty() -> null
                    else -> {
                        var num = 0.0
                        var den = 0.0
                        for ((m, v) in measured) {
                            val d = distance(cell, m)
                            val w = WALL_FACTOR.pow(wallsBetween(grid, cell, m)) / d.pow(power)
                            num += w * v
                            den += w
                        }
                        HeatCell(num / den, false)
                    }
                }
            }
        }

    /** The measured or estimated cell with the highest value, or null for an empty map. */
    fun best(map: List<List<HeatCell?>>): Cell? {
        var bestCell: Cell? = null
        var bestValue = Double.NEGATIVE_INFINITY
        map.forEachIndexed { r, row ->
            row.forEachIndexed { c, h ->
                if (h != null && h.value > bestValue) {
                    bestValue = h.value
                    bestCell = Cell(c, r)
                }
            }
        }
        return bestCell
    }
}
