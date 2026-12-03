package com.drift.stream.data.repository

import com.drift.stream.data.local.db.dao.MetaCacheDao
import com.drift.stream.data.local.db.entity.MetaCacheEntity
import com.drift.stream.domain.model.MetaCacheEntry
import com.drift.stream.domain.repository.MetaCacheRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

class MetaCacheRepositoryImpl(
    private val dao: MetaCacheDao,
    private val ioDispatcher: CoroutineDispatcher,
) : MetaCacheRepository {
    override suspend fun get(metaId: String): MetaCacheEntry? =
        withContext(ioDispatcher) {
            dao.get(metaId)?.toDomain()
        }

    override suspend fun put(entry: MetaCacheEntry): Unit =
        withContext(ioDispatcher) {
            dao.upsert(entry.toEntity())
        }

    override suspend fun trimTo(max: Int): Unit =
        withContext(ioDispatcher) {
            dao.trimTo(max)
        }
}

private fun MetaCacheEntity.toDomain(): MetaCacheEntry =
    MetaCacheEntry(
        metaId = metaId,
        json = json,
        fetchedAt = fetchedAt,
    )

private fun MetaCacheEntry.toEntity(): MetaCacheEntity =
    MetaCacheEntity(
        metaId = metaId,
        json = json,
        fetchedAt = fetchedAt,
    )
