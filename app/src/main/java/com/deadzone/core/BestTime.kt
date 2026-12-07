package com.deadzone.core

data class Plan(
    val startHour: Int,
    val durationMinutes: Int,
    val effectiveMbps: Double,
    val avoidHours: List<Int>,
)

/**
 * Best time to run a task (for example, upload 80 MB) from the user's own average speed per hour.
 * Hours are 0 to 23. The deadline is the hour the task must be finished by (after [fromHour],
 * wrapping past midnight when it is not larger).
 */
object BestTime {
    private const val MIN_MBPS = 0.05

    fun plan(hourly: Map<Int, Double>, sizeMb: Double, fromHour: Int, deadlineHour: Int): Plan? {
        if (hourly.isEmpty() || sizeMb <= 0.0) return null
        val end = if (deadlineHour > fromHour) deadlineHour else deadlineHour + 24
        val overall = hourly.values.average()
        fun speedAt(h: Int): Double = (hourly[h % 24] ?: overall).coerceAtLeast(MIN_MBPS)

        var best: Plan? = null
        for (start in fromHour until end) {
            var remaining = sizeMb * 8.0 // megabits
            var minutes = 0.0
            var h = start
            var finished = false
            while (h < end) {
                val speed = speedAt(h)
                val capacity = speed * 3600.0
                if (remaining <= capacity) {
                    minutes += remaining / speed / 60.0
                    finished = true
                    break
                }
                remaining -= capacity
                minutes += 60.0
                h++
            }
            if (!finished) continue
            val total = minutes.toInt().coerceAtLeast(1)
            if (best == null || total < best.durationMinutes) {
                best = Plan(start % 24, total, sizeMb * 8.0 / (minutes.coerceAtLeast(1.0) * 60.0), emptyList())
            }
        }
        val result = best ?: return null
        val avoid = (fromHour until end).map { it % 24 }.filter { speedAt(it) < Thresholds.FAIR_MBPS }
        return result.copy(avoidHours = avoid)
    }
}
