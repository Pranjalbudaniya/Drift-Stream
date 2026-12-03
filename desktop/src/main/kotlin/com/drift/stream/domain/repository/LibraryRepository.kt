package com.drift.stream.domain.repository

import com.drift.stream.domain.model.LibraryItem
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.model.WatchlistEntry
import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun observeListStatuses(): Flow<Map<String, ListStatus>>

    fun observeWatchlist(): Flow<List<WatchlistEntry>>

    suspend fun getItem(metaId: String): LibraryItem?

    suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    )

    suspend fun ensureSnapshot(target: ProgressTarget)

    suspend fun setStatusById(
        metaId: String,
        status: ListStatus?,
    )
}
