package com.drift.stream.data.repository

import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.dao.LibraryDao
import com.drift.stream.data.local.db.dao.ProgressDao
import com.drift.stream.data.local.db.entity.LibraryItemEntity
import com.drift.stream.data.local.db.entity.WatchProgressEntity
import com.drift.stream.data.profile.requireId
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.domain.model.toLibrarySnapshot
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
    private val libraryDao: LibraryDao,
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
        meta: MetaPreview,
        episode: EpisodeRef,
        watched: Boolean,
    ): Unit = setWatchedMany(meta, listOf(episode), watched)

    override suspend fun setWatchedMany(
        meta: MetaPreview,
        episodes: List<EpisodeRef>,
        watched: Boolean,
    ): Unit =
        withContext(ioDispatcher) {
            if (episodes.isEmpty()) return@withContext
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                if (watched) {
                    ensureLibrarySnapshot(profileId = profileId, meta = meta)
                    val now = clock()
                    val entities =
                        episodes.map { episode ->
                            newWatchedEntity(
                                metaId = meta.id,
                                episode = episode,
                                nowMs = now,
                                profileId = profileId,
                            )
                        }
                    dao.upsertAll(entities)
                } else {
                    val videoIds = episodes.map { progressVideoId(it.type, meta.id, it.videoId) }
                    for (chunk in videoIds.chunked(SQLITE_VARIABLE_CHUNK)) {
                        dao.clearWatched(profileId, meta.id, chunk)
                    }
                }
            }
        }

    private suspend fun ensureLibrarySnapshot(
        profileId: Long,
        meta: MetaPreview,
    ) {
        if (libraryDao.get(profileId, meta.id) != null) return
        val snapshot = meta.toLibrarySnapshot()
        libraryDao.upsert(
            LibraryItemEntity(
                metaId = snapshot.id,
                type = snapshot.type,
                name = snapshot.name,
                poster = snapshot.poster,
                background = snapshot.background,
                inWatchlist = false,
                addedAt = clock(),
                listStatus = ListStatus.PLAN_TO_WATCH.name,
                profileId = profileId,
            ),
        )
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
