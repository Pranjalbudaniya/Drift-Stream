package com.drift.stream.domain.repository

import com.drift.stream.domain.model.MetaCacheEntry

interface MetaCacheRepository {
    suspend fun get(metaId: String): MetaCacheEntry?

    suspend fun put(entry: MetaCacheEntry)

    suspend fun trimTo(max: Int)
}
