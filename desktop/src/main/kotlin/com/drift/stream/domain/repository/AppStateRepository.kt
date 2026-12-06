package com.drift.stream.domain.repository

import kotlinx.coroutines.flow.Flow

interface AppStateRepository {
    val defaultAddonsSeededProfiles: Flow<Set<Long>>

    suspend fun markDefaultAddonsSeeded(profileId: Long)
}
