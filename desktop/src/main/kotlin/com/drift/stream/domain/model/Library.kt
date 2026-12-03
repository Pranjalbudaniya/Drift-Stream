package com.drift.stream.domain.model

data class LibraryMetaSnapshot(
    val id: String,
    val type: String,
    val name: String,
    val poster: String? = null,
    val background: String? = null,
)

data class LibraryItem(
    val metaId: String,
    val inWatchlist: Boolean,
    val status: ListStatus,
)

data class WatchlistEntry(
    val metaId: String,
    val type: String,
    val name: String,
    val poster: String?,
    val background: String?,
    val status: ListStatus,
    val addedAt: Long,
)

data class HistoryEntry(
    val metaId: String,
    val type: String,
    val name: String?,
    val poster: String?,
    val season: Int?,
    val episode: Int?,
    val videoId: String,
    val progress: Float?,
    val watched: Boolean,
    val updatedAt: Long,
)
