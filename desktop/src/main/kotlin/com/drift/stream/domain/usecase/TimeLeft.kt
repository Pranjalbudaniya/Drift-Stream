package com.drift.stream.domain.usecase

import kotlin.math.ceil
import kotlin.math.max

private const val MILLIS_PER_MINUTE = 60_000.0
private const val MINUTES_PER_HOUR = 60

data class TimeLeft(
    val hours: Int,
    val minutes: Int,
)

fun timeLeftParts(
    positionMs: Long,
    durationMs: Long,
): TimeLeft {
    if (durationMs <= 0L) return TimeLeft(0, 0)
    val remaining = max(0L, durationMs - positionMs)
    val minutes = max(1L, ceil(remaining.toDouble() / MILLIS_PER_MINUTE).toLong())
    return TimeLeft(
        hours = (minutes / MINUTES_PER_HOUR).toInt(),
        minutes = (minutes % MINUTES_PER_HOUR).toInt(),
    )
}
