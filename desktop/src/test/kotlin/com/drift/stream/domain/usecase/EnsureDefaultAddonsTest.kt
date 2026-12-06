package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.AddonOwner
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.CINEMETA_URL
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.AppStateRepository
import com.drift.stream.testutil.FakeUseCaseAddonRepository
import com.drift.stream.testutil.sampleTestAddon
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnsureDefaultAddonsTest {
    private class FakeAppStateRepository(
        initialSeededProfiles: Set<Long> = emptySet(),
    ) : AppStateRepository {
        private val seededProfilesState = MutableStateFlow(initialSeededProfiles)
        override val defaultAddonsSeededProfiles: Flow<Set<Long>> = seededProfilesState.asStateFlow()

        override suspend fun markDefaultAddonsSeeded(profileId: Long) {
            seededProfilesState.value += profileId
        }
    }

    private class FakeActiveProfileProvider(
        initialProfileId: Long? = 1L,
    ) : ActiveProfileProvider {
        private val state = MutableStateFlow(initialProfileId)
        override val activeProfileId: StateFlow<Long?> = state.asStateFlow()

        fun setActive(profileId: Long) {
            state.value = profileId
        }
    }

    private val sampleAddon = sampleTestAddon()

    private fun createUseCase(
        addonRepo: AddonRepository,
        appStateRepo: AppStateRepository,
        activeProfileProvider: ActiveProfileProvider = FakeActiveProfileProvider(1L),
    ): EnsureDefaultAddons =
        EnsureDefaultAddons(
            addonRepository = addonRepo,
            appStateRepository = appStateRepo,
            activeProfileProvider = activeProfileProvider,
        )

    @Test
    fun seedsWhenEmptyAndNotFlagged_marksFlagAndReturnsSuccess() =
        runTest {
            val addonRepo = FakeUseCaseAddonRepository()
            addonRepo.onInstall = { Outcome.Success(sampleAddon) }
            val appStateRepo = FakeAppStateRepository()

            val result = createUseCase(addonRepo, appStateRepo)()

            assertTrue(result is Outcome.Success)
            assertTrue(1L in appStateRepo.defaultAddonsSeededProfiles.first())
            assertEquals(listOf(CINEMETA_URL), addonRepo.installedUrls)
        }

    @Test
    fun whenAlreadyFlagged_noSeedAndNoInstall() =
        runTest {
            val addonRepo = FakeUseCaseAddonRepository()
            val appStateRepo = FakeAppStateRepository(initialSeededProfiles = setOf(1L))

            val result = createUseCase(addonRepo, appStateRepo)()

            assertTrue(result is Outcome.Success)
            assertTrue(addonRepo.installedUrls.isEmpty())
        }

    @Test
    fun whenAddonsAlreadyExist_setsFlagAndDoesNotInstall() =
        runTest {
            val addonRepo = FakeUseCaseAddonRepository(listOf(sampleAddon))
            val appStateRepo = FakeAppStateRepository()

            val result = createUseCase(addonRepo, appStateRepo)()

            assertTrue(result is Outcome.Success)
            assertTrue(1L in appStateRepo.defaultAddonsSeededProfiles.first())
            assertTrue(addonRepo.installedUrls.isEmpty())
        }

    @Test
    fun whenInstallFails_leavesFlagFalseAndReturnsFailure() =
        runTest {
            val addonRepo = FakeUseCaseAddonRepository()
            addonRepo.onInstall = { Outcome.Failure(AppError.Network) }
            val appStateRepo = FakeAppStateRepository()

            val result = createUseCase(addonRepo, appStateRepo)()

            assertEquals(Outcome.Failure(AppError.Network), result)
            assertFalse(1L in appStateRepo.defaultAddonsSeededProfiles.first())
        }

    @Test
    fun concurrentCalls_installOnlyOnce() =
        runTest {
            val addonRepo = FakeUseCaseAddonRepository()
            addonRepo.onInstall = {
                delay(50)
                Outcome.Success(sampleAddon)
            }
            val appStateRepo = FakeAppStateRepository()

            val useCase = createUseCase(addonRepo, appStateRepo)
            val call1 = async { useCase() }
            val call2 = async { useCase() }

            assertTrue(call1.await() is Outcome.Success)
            assertTrue(call2.await() is Outcome.Success)
            assertTrue(1L in appStateRepo.defaultAddonsSeededProfiles.first())
            assertEquals(listOf(CINEMETA_URL), addonRepo.installedUrls)
        }

    @Test
    fun EN1_ensureDefaultAddons_isPerProfile() =
        runTest {
            val addonRepo = FakeUseCaseAddonRepository()
            addonRepo.onInstall = { Outcome.Success(sampleAddon) }
            val appStateRepo = FakeAppStateRepository(initialSeededProfiles = setOf(1L))
            val activeProfile = FakeActiveProfileProvider(1L)

            val useCase = createUseCase(addonRepo, appStateRepo, activeProfile)

            assertTrue(useCase() is Outcome.Success)
            assertTrue(addonRepo.installedUrls.isEmpty())

            activeProfile.setActive(2L)
            addonRepo.addonsFlow.value = listOf(sampleTestAddon(owner = AddonOwner.Other(1L, "Me")))
            assertTrue(useCase() is Outcome.Success)
            assertEquals(listOf(CINEMETA_URL), addonRepo.installedUrls)
            assertTrue(2L in appStateRepo.defaultAddonsSeededProfiles.first())
        }

    @Test
    fun EN2_ensureDefaultAddons_doesNotSeedTwiceForTheSameProfile() =
        runTest {
            val addonRepo = FakeUseCaseAddonRepository()
            addonRepo.onInstall = { Outcome.Success(sampleAddon) }
            val appStateRepo = FakeAppStateRepository()
            val activeProfile = FakeActiveProfileProvider(2L)

            val useCase = createUseCase(addonRepo, appStateRepo, activeProfile)

            assertTrue(useCase() is Outcome.Success)
            assertEquals(1, addonRepo.installedUrls.size)

            assertTrue(useCase() is Outcome.Success)
            assertEquals(1, addonRepo.installedUrls.size)
        }
}
