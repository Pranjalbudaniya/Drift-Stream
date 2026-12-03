package com.drift.stream.data.repository

import com.drift.stream.data.local.db.dao.ProgressDao
import com.drift.stream.data.profile.requireId
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.domain.model.HistoryEntry
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.HistoryRepository
import com.drift.stream.domain.usecase.toHistoryEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class HistoryRepositoryImpl(
    private val progressDao: ProgressDao,
    private val activeProfile: ActiveProfileProvider,
    private val ioDispatcher: CoroutineDispatcher,
) : HistoryRepository {
    override fun observeHistory(limit: Int): Flow<List<HistoryEntry>> =
        activeProfile
            .scopedFlow { profileId ->
                progressDao.observeHistoryRows(profileId, limit).map { rows ->
                    rows.map { it.toHistoryEntry() }
                }
            }.flowOn(ioDispatcher)

    override suspend fun remove(metaId: String): Unit =
        withContext(ioDispatcher) {
            progressDao.deleteByMeta(activeProfile.requireId(), metaId)
        }

    override suspend fun clear(): Unit =
        withContext(ioDispatcher) {
            progressDao.deleteAllForProfile(activeProfile.requireId())
        }
}
