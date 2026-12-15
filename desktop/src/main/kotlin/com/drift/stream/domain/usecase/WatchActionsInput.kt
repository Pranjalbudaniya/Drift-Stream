package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.Video

data class WatchActionsInput(
    val type: String,
    val videos: List<Video>,
    val progress: Map<String, EpisodeProgress>,
    val metaId: String,
    val inWatchlist: Boolean,
    val selectedSeason: Int?,
    val now: Long,
)
