package com.deadzone.core

enum class Activity(val label: String) {
    VOICE_CALL("Voice call"),
    VIDEO_CLASS("Video class"),
    LARGE_DOWNLOAD("Large download"),
    GAMING("Gaming"),
}

data class Verdict(val activity: Activity, val status: Status)

private fun higherIsBetter(v: Double?, good: Double, fair: Double): Status? = when {
    v == null -> null
    v >= good -> Status.GOOD
    v >= fair -> Status.FAIR
    else -> Status.WEAK
}

private fun lowerIsBetter(v: Double?, good: Double, fair: Double): Status? = when {
    v == null -> null
    v <= good -> Status.GOOD
    v <= fair -> Status.FAIR
    else -> Status.WEAK
}

private fun worstOf(vararg s: Status?): Status? = s.filterNotNull().reduceOrNull(Status::worst)

/**
 * Plain-word verdicts for real tasks. Each task depends on the numbers that matter for it,
 * and the verdict is the worst of those numbers. Returns null for signal-only readings.
 */
fun verdictsFor(r: Reading): List<Verdict>? {
    if (r.signalOnly || r.downMbps == null) return null
    val voice = worstOf(
        lowerIsBetter(r.delayMs, 100.0, 200.0),
        lowerIsBetter(r.jitterMs, 30.0, 60.0),
        lowerIsBetter(r.lossPct, 1.0, 3.0),
    )
    val video = worstOf(
        higherIsBetter(r.downMbps, 5.0, 2.0),
        lowerIsBetter(r.jitterMs, 40.0, 80.0),
        lowerIsBetter(r.lossPct, 2.0, 5.0),
    )
    val download = higherIsBetter(r.downMbps, 20.0, 8.0)
    val gaming = worstOf(
        lowerIsBetter(r.delayMs, 40.0, 80.0),
        lowerIsBetter(r.jitterMs, 15.0, 30.0),
        lowerIsBetter(r.lossPct, 1.0, 2.0),
    )
    return listOfNotNull(
        voice?.let { Verdict(Activity.VOICE_CALL, it) },
        video?.let { Verdict(Activity.VIDEO_CLASS, it) },
        download?.let { Verdict(Activity.LARGE_DOWNLOAD, it) },
        gaming?.let { Verdict(Activity.GAMING, it) },
    )
}

/** One-line headline for the spot, for example "Good for video class". */
fun headline(verdicts: List<Verdict>): String {
    val good = verdicts.filter { it.status == Status.GOOD }.map { it.activity }
    return when {
        Activity.VIDEO_CLASS in good -> "Good for video class"
        Activity.VOICE_CALL in good -> "Good for voice calls"
        verdicts.any { it.status == Status.FAIR } -> "Fair for light use"
        else -> "Weak for most tasks"
    }
}
