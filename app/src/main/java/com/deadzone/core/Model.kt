package com.deadzone.core

/** The three signal states used everywhere in the app. Always shown with a colour, a shape and a word. */
enum class Status(val word: String) {
    GOOD("Good"), FAIR("Fair"), WEAK("Weak");

    companion object {
        /** The worse of two states. */
        fun worst(a: Status, b: Status): Status = if (a.ordinal >= b.ordinal) a else b
    }
}

enum class SignalKind { WIFI, CELLULAR }

object Thresholds {
    const val GOOD_MBPS = 8.0
    const val FAIR_MBPS = 3.0
}

/** Speed rule: 8 Mbps or more is Good, 3 to under 8 is Fair, under 3 is Weak. */
fun statusForMbps(mbps: Double): Status = when {
    mbps >= Thresholds.GOOD_MBPS -> Status.GOOD
    mbps >= Thresholds.FAIR_MBPS -> Status.FAIR
    else -> Status.WEAK
}

/** Signal-only readings use signal strength (dBm). Closer to 0 is stronger. */
fun statusForDbm(dbm: Int, kind: SignalKind): Status = when (kind) {
    SignalKind.WIFI -> when {
        dbm >= -60 -> Status.GOOD
        dbm >= -72 -> Status.FAIR
        else -> Status.WEAK
    }
    SignalKind.CELLULAR -> when {
        dbm >= -90 -> Status.GOOD
        dbm >= -105 -> Status.FAIR
        else -> Status.WEAK
    }
}

data class Cell(val col: Int, val row: Int)

/** One reading at one spot. Speed fields are null in signal-only mode. */
data class Reading(
    val id: Long = 0,
    val placeId: Long,
    val floor: Int,
    val cell: Cell,
    val timeMillis: Long,
    val downMbps: Double? = null,
    val upMbps: Double? = null,
    val delayMs: Double? = null,
    val jitterMs: Double? = null,
    val lossPct: Double? = null,
    val signalDbm: Int? = null,
    val signalKind: SignalKind = SignalKind.WIFI,
    val signalOnly: Boolean = false,
)

/** Status of a reading: speed first, otherwise signal strength, otherwise unknown. */
fun Reading.status(): Status? = when {
    downMbps != null -> statusForMbps(downMbps)
    signalDbm != null -> statusForDbm(signalDbm, signalKind)
    else -> null
}

fun median(values: List<Double>): Double {
    require(values.isNotEmpty()) { "median of empty list" }
    val s = values.sorted()
    val m = s.size / 2
    return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2.0
}

fun fmtMbps(v: Double): String = if (v >= 10) "%.0f".format(v) else "%.1f".format(v)
