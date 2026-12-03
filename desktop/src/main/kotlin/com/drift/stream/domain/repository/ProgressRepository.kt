package com.drift.stream.domain.repository

import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.WatchProgress
import kotlinx.coroutines.flow.Flow

interface ProgressRepository {
    suspend fun get(key: String): WatchProgress?

    suspend fun upsert(progress: WatchProgress)

    fun observeContinueWatching(): Flow<List<ContinueWatchingItem>>

    suspend fun removeFromContinueWatching(metaId: String)

    fun observeEpisodeProgress(metaId: String): Flow<Map<String, EpisodeProgress>>

    suspend fun setWatched(
        metaId: String,
        episode: EpisodeRef,
        watched: Boolean,
        nowMs: Long,
    )

    suspend fun setWatchedMany(
        metaId: String,
        episodes: List<EpisodeRef>,
        watched: Boolean,
        nowMs: Long,
    )

    suspend fun clearInProgress(metaId: String)

    fun observeWatchedMovieIds(): Flow<Set<String>>
}
