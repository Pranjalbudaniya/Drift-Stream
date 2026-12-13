package com.drift.stream.data.repository

import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.dao.ProgressDao
import com.drift.stream.data.local.db.entity.WatchProgressEntity
import com.drift.stream.data.profile.requireId
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.usecase.ContinueWatchingRules
import com.drift.stream.domain.usecase.ProgressRules
import com.drift.stream.domain.usecase.progressVideoId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private const val SQLITE_VARIABLE_CHUNK = 500

class ProgressRepositoryImpl(
    private val dao: ProgressDao,
    private val transactionRunner: TransactionRunner,
    private val activeProfile: ActiveProfileProvider,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
) : ProgressRepository {
    private val continueWatchingRules: ContinueWatchingRules = ContinueWatchingRules()

    override suspend fun get(key: String): WatchProgress? =
        withContext(ioDispatcher) {
            dao.get(activeProfile.requireId(), key)?.toDomain()
        }

    override suspend fun upsert(progress: WatchProgress): Unit =
        withContext(ioDispatcher) {
            dao.upsert(progress.toEntity(activeProfile.requireId()))
        }

    override fun observeContinueWatching(): Flow<List<ContinueWatchingItem>> =
        activeProfile
            .scopedFlow { profileId ->
                dao.observeContinueRows(profileId).map { continueWatchingRules(it, clock()) }
            }.distinctUntilChanged()
            .flowOn(ioDispatcher)

    override suspend fun removeFromContinueWatching(metaId: String): Unit = clearInProgress(metaId)

    override fun observeEpisodeProgress(metaId: String): Flow<Map<String, EpisodeProgress>> =
        activeProfile
            .scopedFlow { profileId ->
                dao.observeByMeta(profileId, metaId).map { list ->
                    list.associate { it.videoId to it.toEpisodeProgress() }
                }
            }.flowOn(ioDispatcher)

    override suspend fun setWatched(
        metaId: String,
        episode: EpisodeRef,
        watched: Boolean,
        nowMs: Long,
    ): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            val resolvedVideoId = progressVideoId(episode.type, metaId, episode.videoId)
            val key = ProgressRules.progressKey(metaId, resolvedVideoId)
            transactionRunner.run {
                if (watched) {
                    val existing = dao.get(profileId, key)
                    val updated =
                        existing?.copy(watched = true, updatedAt = nowMs)
                            ?: newWatchedEntity(
                                metaId = metaId,
                                episode = episode,
                                nowMs = nowMs,
                                profileId = profileId,
                            )
                    dao.upsert(updated)
                } else {
                    dao.deleteByKey(profileId, key)
                }
            }
        }

    override suspend fun setWatchedMany(
        metaId: String,
        episodes: List<EpisodeRef>,
        watched: Boolean,
        nowMs: Long,
    ): Unit =
        withContext(ioDispatcher) {
            if (episodes.isEmpty()) return@withContext
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                if (watched) {
                    val entities =
                        episodes.map { episode ->
                            newWatchedEntity(
                                metaId = metaId,
                                episode = episode,
                                nowMs = nowMs,
                                profileId = profileId,
                            )
                        }
                    dao.upsertAll(entities)
                } else {
                    val videoIds = episodes.map { progressVideoId(it.type, metaId, it.videoId) }
                    for (chunk in videoIds.chunked(SQLITE_VARIABLE_CHUNK)) {
                        dao.clearWatched(profileId, metaId, chunk)
                    }
                }
            }
        }

    override suspend fun clearInProgress(metaId: String): Unit =
        withContext(ioDispatcher) {
            dao.clearInProgress(activeProfile.requireId(), metaId)
        }

    override fun observeWatchedMovieIds(): Flow<Set<String>> =
        activeProfile
            .scopedFlow { profileId ->
                dao.observeWatchedMovieIds(profileId).map { it.toSet() }
            }.flowOn(ioDispatcher)
}

private fun newWatchedEntity(
    metaId: String,
    episode: EpisodeRef,
    nowMs: Long,
    profileId: Long,
): WatchProgressEntity {
    val resolvedVideoId = progressVideoId(episode.type, metaId, episode.videoId)
    return WatchProgressEntity(
        key = ProgressRules.progressKey(metaId, resolvedVideoId),
        metaId = metaId,
        videoId = resolvedVideoId,
        type = episode.type,
        season = episode.season,
        episode = episode.episode,
        positionMs = 0L,
        durationMs = 0L,
        watched = true,
        updatedAt = nowMs,
        profileId = profileId,
    )
}

private fun WatchProgressEntity.toDomain(): WatchProgress =
    WatchProgress(
        key = key,
        metaId = metaId,
        videoId = videoId,
        type = type,
        season = season,
        episode = episode,
        positionMs = positionMs,
        durationMs = durationMs,
        watched = watched,
        updatedAt = updatedAt,
    )

private fun WatchProgress.toEntity(profileId: Long): WatchProgressEntity =
    WatchProgressEntity(
        key = key,
        metaId = metaId,
        videoId = videoId,
        type = type,
        season = season,
        episode = episode,
        positionMs = positionMs,
        durationMs = durationMs,
        watched = watched,
        updatedAt = updatedAt,
        profileId = profileId,
    )

private fun WatchProgressEntity.toEpisodeProgress(): EpisodeProgress =
    EpisodeProgress(
        videoId = videoId,
        positionMs = positionMs,
        durationMs = durationMs,
        watched = watched,
        updatedAt = updatedAt,
    )
