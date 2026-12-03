package com.drift.stream.domain.repository

import com.drift.stream.domain.model.Profile
import kotlinx.coroutines.flow.Flow

sealed interface DeleteResult {
    data object Deleted : DeleteResult

    data object RefusedOwner : DeleteResult

    data object RefusedLast : DeleteResult

    data object RefusedActive : DeleteResult

    data object NotFound : DeleteResult
}

interface ProfileRepository {
    fun observeProfiles(): Flow<List<Profile>>

    suspend fun ensureOwnerProfile(): Profile

    suspend fun get(id: Long): Profile?

    suspend fun delete(id: Long): DeleteResult
}
