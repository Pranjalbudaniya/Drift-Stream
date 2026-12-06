package com.drift.stream.testutil

import com.drift.stream.domain.repository.ContentPrefsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakeContentPrefsRepository(
    initialFamilyMode: Boolean = true,
) : ContentPrefsRepository {
    val familyModeFlow = MutableStateFlow(initialFamilyMode)
    override val familyMode: Flow<Boolean> = familyModeFlow.asStateFlow()

    override suspend fun setFamilyMode(enabled: Boolean) {
        familyModeFlow.value = enabled
    }
}
