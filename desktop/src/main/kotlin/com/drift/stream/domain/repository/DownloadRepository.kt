package com.drift.stream.domain.repository

import com.drift.stream.domain.model.DownloadFailure
import com.drift.stream.domain.model.DownloadItem
import com.drift.stream.domain.model.DownloadState
import com.drift.stream.domain.model.PauseReason
import kotlinx.coroutines.flow.Flow

interface DownloadRepository {
    fun observeAll(): Flow<List<DownloadItem>>

    fun observeForMeta(metaId: String): Flow<List<DownloadItem>>

    fun observeEverything(): Flow<List<DownloadItem>>

    suspend fun get(id: String): DownloadItem?

    suspend fun getAll(): List<DownloadItem>

    suspend fun getAllForActiveProfile(): List<DownloadItem>

    suspend fun insert(item: DownloadItem)

    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        state: DownloadState,
        updatedAt: Long,
    )

    suspend fun updateState(
        id: String,
        state: DownloadState,
        updatedAt: Long,
        pauseReason: PauseReason? = null,
        failure: DownloadFailure? = null,
    )

    suspend fun delete(id: String)
}
