package com.drift.stream.data.repository

import com.drift.stream.data.local.db.TransactionRunner
import com.drift.stream.data.local.db.dao.LibraryDao
import com.drift.stream.data.local.db.entity.LibraryItemEntity
import com.drift.stream.data.profile.requireId
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.domain.model.LibraryItem
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.model.WatchlistEntry
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.LibraryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class LibraryRepositoryImpl(
    private val dao: LibraryDao,
    private val transactionRunner: TransactionRunner,
    private val activeProfile: ActiveProfileProvider,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : LibraryRepository {
    override fun observeListStatuses(): Flow<Map<String, ListStatus>> =
        activeProfile
            .scopedFlow { profileId ->
                dao.observeListStatuses(profileId).map { tuples ->
                    tuples.associate { it.metaId to parseListStatus(it.listStatus) }
                }
            }.flowOn(ioDispatcher)

    override fun observeWatchlist(): Flow<List<WatchlistEntry>> =
        activeProfile
            .scopedFlow { profileId ->
                dao.observeWatchlist(profileId).map { entities ->
                    entities.map { it.toWatchlistEntry() }
                }
            }.flowOn(ioDispatcher)

    override suspend fun getItem(metaId: String): LibraryItem? =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            dao.get(profileId, metaId)?.let { entity ->
                LibraryItem(
                    metaId = entity.metaId,
                    inWatchlist = entity.inWatchlist,
                    status = parseListStatus(entity.listStatus),
                )
            }
        }

    override suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    ): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                val existing = dao.get(profileId, snapshot.id)
                if (status == null) {
                    if (existing != null) {
                        dao.upsert(existing.copy(inWatchlist = false))
                    }
                } else {
                    val entity =
                        LibraryItemEntity(
                            metaId = snapshot.id,
                            type = snapshot.type,
                            name = snapshot.name,
                            poster = snapshot.poster,
                            background = snapshot.background,
                            inWatchlist = true,
                            addedAt = existing?.addedAt ?: clock(),
                            listStatus = status.name,
                            profileId = profileId,
                        )
                    dao.upsert(entity)
                }
            }
        }

    override suspend fun ensureSnapshot(target: ProgressTarget): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                if (dao.get(profileId, target.metaId) == null) {
                    dao.upsert(
                        LibraryItemEntity(
                            metaId = target.metaId,
                            type = target.type,
                            name = target.name,
                            poster = target.poster,
                            background = target.background,
                            inWatchlist = false,
                            addedAt = clock(),
                            listStatus = ListStatus.PLAN_TO_WATCH.name,
                            profileId = profileId,
                        ),
                    )
                }
            }
        }

    override suspend fun setStatusById(
        metaId: String,
        status: ListStatus?,
    ): Unit =
        withContext(ioDispatcher) {
            val profileId = activeProfile.requireId()
            transactionRunner.run {
                val existing = dao.get(profileId, metaId)
                if (existing != null) {
                    val updated =
                        if (status == null) {
                            existing.copy(inWatchlist = false)
                        } else {
                            existing.copy(inWatchlist = true, listStatus = status.name)
                        }
                    dao.upsert(updated)
                }
            }
        }
}

internal fun LibraryItemEntity.toWatchlistEntry(): WatchlistEntry =
    WatchlistEntry(
        metaId = metaId,
        type = type,
        name = name,
        poster = poster,
        background = background,
        status = parseListStatus(listStatus),
        addedAt = addedAt,
    )

internal fun parseListStatus(raw: String): ListStatus =
    runCatching { ListStatus.valueOf(raw) }.getOrDefault(ListStatus.PLAN_TO_WATCH)
