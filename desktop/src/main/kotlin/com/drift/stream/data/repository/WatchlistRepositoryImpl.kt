package com.drift.stream.data.repository

import com.drift.stream.data.local.db.dao.LibraryDao
import com.drift.stream.data.profile.scopedFlow
import com.drift.stream.domain.model.WatchlistEntry
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.WatchlistRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class WatchlistRepositoryImpl(
    private val libraryDao: LibraryDao,
    private val activeProfile: ActiveProfileProvider,
    private val ioDispatcher: CoroutineDispatcher,
) : WatchlistRepository {
    override fun observeWatchlist(): Flow<List<WatchlistEntry>> =
        activeProfile
            .scopedFlow { profileId ->
                libraryDao.observeWatchlist(profileId).map { entities ->
                    entities.map { it.toWatchlistEntry() }
                }
            }.flowOn(ioDispatcher)
}
