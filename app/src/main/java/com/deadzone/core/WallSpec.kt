package com.deadzone.core

/**
 * Walls are stored as a short text like "V2,H4": V2 is a wall between column 2 and column 3
 * (counting from 1), H4 a wall between row 4 and row 5. Each runs across the whole floor.
 */
object WallSpec {
    fun parse(spec: String, cols: Int, rows: Int): List<Wall> = tokens(spec).mapNotNull { t ->
        val n = t.drop(1).toIntOrNull() ?: return@mapNotNull null
        when {
            t.startsWith("V") && n in 1 until cols -> Wall(n - 0.5, -0.5, n - 0.5, rows - 0.5)
            t.startsWith("H") && n in 1 until rows -> Wall(-0.5, n - 0.5, cols - 0.5, n - 0.5)
            else -> null
        }
    }

    fun toggle(spec: String, token: String): String {
        val t = tokens(spec).toMutableList()
        if (!t.remove(token)) t += token
        return t.joinToString(",")
    }

    fun has(spec: String, token: String) = token in tokens(spec)

    private fun tokens(spec: String) = spec.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}
