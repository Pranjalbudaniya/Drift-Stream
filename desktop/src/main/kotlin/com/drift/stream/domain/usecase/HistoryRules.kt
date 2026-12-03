package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.ContinueRow
import com.drift.stream.domain.model.HistoryEntry

fun ContinueRow.toHistoryEntry(): HistoryEntry {
    val fraction =
        if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
    return HistoryEntry(
        metaId = metaId,
        type = type,
        name = name,
        poster = poster,
        season = season,
        episode = episode,
        videoId = videoId,
        progress = fraction,
        watched = watched,
        updatedAt = updatedAt,
    )
}
