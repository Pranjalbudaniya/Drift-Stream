package com.drift.stream.domain.repository

import com.drift.stream.domain.model.Addon
import kotlinx.coroutines.flow.Flow

interface AddonRepository {
    fun observeAll(): Flow<List<Addon>>

    fun observeEnabled(): Flow<List<Addon>>

    fun observeHiddenSharedCount(): Flow<Int>

    suspend fun get(transportUrl: String): Addon?

    suspend fun upsert(addon: Addon)

    suspend fun remove(transportUrl: String)

    suspend fun setEnabled(
        transportUrl: String,
        enabled: Boolean,
    )

    suspend fun move(
        transportUrl: String,
        toPosition: Int,
    )

    suspend fun setShared(
        transportUrl: String,
        shared: Boolean,
    ): Boolean

    suspend fun setSharedEnabled(
        ownerProfileId: Long,
        transportUrl: String,
        enabled: Boolean,
    )
}
