package com.drift.stream.data.profile

import com.drift.stream.domain.repository.ActiveProfileProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileScopeTest {
    @Test
    fun PS1_scopedFlow_waitsForNonNullThenEmits() =
        runTest(UnconfinedTestDispatcher()) {
            val provider = TestActiveProfileProvider(initialId = null)
            val emissions = mutableListOf<String>()

            val job =
                launch {
                    provider.scopedFlow { id -> flowOf("profile-$id") }.toList(emissions)
                }

            assertEquals(emptyList(), emissions)

            provider.emit(1L)
            assertEquals(listOf("profile-1"), emissions)

            provider.emit(2L)
            assertEquals(listOf("profile-1", "profile-2"), emissions)

            job.cancel()
        }

    @Test
    fun PS2_requireId_throwsAfterTimeoutWhenNoActiveProfile() =
        runTest {
            val active = TestActiveProfileProvider(initialId = 7L)
            assertEquals(7L, active.requireId())

            val empty = TestActiveProfileProvider(initialId = null)
            val error =
                assertFailsWith<IllegalStateException> {
                    empty.requireId()
                }
            assertEquals("No active profile", error.message)
        }

    private class TestActiveProfileProvider(
        initialId: Long?,
    ) : ActiveProfileProvider {
        private val state = MutableStateFlow(initialId)
        override val activeProfileId: StateFlow<Long?> = state.asStateFlow()

        fun emit(id: Long?) {
            state.value = id
        }
    }
}
