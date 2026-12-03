package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.ContinueKind
import com.drift.stream.domain.model.ContinueRow
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.ListStatus

fun buildContinueWatching(rows: List<ContinueRow>): List<ContinueWatchingItem> =
    rows
        .asSequence()
        .filter(::isResumableRow)
        .map { row ->
            ContinueWatchingItem(
                metaId = row.metaId,
                type = row.type,
                name = row.name ?: row.metaId,
                poster = row.poster,
                videoId = row.videoId,
                season = row.season,
                episode = row.episode,
                positionMs = row.positionMs,
                durationMs = row.durationMs,
                updatedAt = row.updatedAt,
                kind = ContinueKind.RESUME,
            )
        }.toList()

private fun isResumableRow(row: ContinueRow): Boolean =
    !row.watched &&
        row.positionMs > 0L &&
        row.listStatus != ListStatus.DROPPED &&
        row.listStatus != ListStatus.ON_HOLD
