package com.drift.stream.presentation.home

import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.HomeRowLoader
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.CINEMETA_URL
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.LibraryItem
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.domain.model.WatchlistEntry
import com.drift.stream.domain.repository.ActiveProfileProvider
import com.drift.stream.domain.repository.AddonRepository
import com.drift.stream.domain.repository.AppStateRepository
import com.drift.stream.domain.repository.LibraryRepository
import com.drift.stream.domain.repository.ProgressRepository
import com.drift.stream.domain.usecase.EnsureDefaultAddons
import com.drift.stream.testutil.FakeContentPrefsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelSeedingTest {
    private val testDispatcher = StandardTestDispatcher()
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    private lateinit var addonRepository: FakeSeedingAddonRepository
    private lateinit var appStateRepository: FakeSeedingAppStateRepository
    private lateinit var activeProfileProvider: FakeSeedingProfileProvider
    private lateinit var libraryRepository: FakeSeedingLibraryRepository
    private lateinit var progressRepository: FakeSeedingProgressRepository
    private lateinit var contentPrefsRepository: FakeContentPrefsRepository
    private lateinit var homeRowLoader: HomeRowLoader

    private val dummyAddon =
        Addon(
            transportUrl = CINEMETA_URL,
            manifest =
                AddonManifest(
                    id = "com.linvo.cinemeta",
                    version = "3.0.14",
                    name = "Cinemeta",
                    description = "",
                    logo = null,
                    background = null,
                    types = listOf("movie"),
                    idPrefixes = null,
                    resources = emptyList(),
                    catalogs = emptyList(),
                    behaviorHints =
                        ManifestHints(
                            adult = false,
                            p2p = false,
                            configurable = false,
                            configurationRequired = false,
                        ),
                ),
            enabled = true,
            position = 0,
            source = AddonSource.LOCAL,
            installedAt = 0L,
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        addonRepository = FakeSeedingAddonRepository(dummyAddon)
        appStateRepository = FakeSeedingAppStateRepository()
        activeProfileProvider = FakeSeedingProfileProvider(1L)
        libraryRepository = FakeSeedingLibraryRepository()
        progressRepository = FakeSeedingProgressRepository()
        contentPrefsRepository = FakeContentPrefsRepository()
        val api =
            object : AddonApi {
                override suspend fun get(url: String): JsonElement = buildJsonObject { putJsonArray("metas") {} }
            }
        homeRowLoader =
            HomeRowLoader(
                remote = AddonRemoteDataSource(api = api, json = json, dispatcher = testDispatcher),
                clock = { 1_000_000L },
                semaphore = Semaphore(HomeRowLoader.CONCURRENCY_LIMIT),
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): HomeViewModel =
        HomeViewModel(
            repositories =
                HomeRepositories(
                    addonRepository = addonRepository,
                    libraryRepository = libraryRepository,
                    progressRepository = progressRepository,
                    contentPrefsRepository = contentPrefsRepository,
                    activeProfileProvider = activeProfileProvider,
                ),
            ensureDefaultAddons = EnsureDefaultAddons(addonRepository, appStateRepository, activeProfileProvider),
            homeRowLoader = homeRowLoader,
            dispatcher = testDispatcher,
        )

    @Test
    fun SD1_firstActiveProfile_seedsDefaultAddonsOnce() =
        runTest(testDispatcher) {
            createViewModel()
            advanceUntilIdle()

            assertEquals(1, addonRepository.installAttempts)
        }

    @Test
    fun SD2_activeProfileChange_seedsAgainForNewProfile() =
        runTest(testDispatcher) {
            val seededProfiles = mutableListOf<Long?>()
            addonRepository.onInstall = {
                seededProfiles.add(activeProfileProvider.activeProfileId.value)
                Outcome.Success(dummyAddon)
            }

            createViewModel()
            advanceUntilIdle()

            assertEquals(listOf<Long?>(1L), seededProfiles)

            activeProfileProvider.setActive(2L)
            advanceUntilIdle()

            assertEquals(listOf<Long?>(1L, 2L), seededProfiles)
            assertEquals(2, addonRepository.installAttempts)
        }

    @Test
    fun SD3_sameProfileEmittedAgain_doesNotSeedTwice() =
        runTest(testDispatcher) {
            createViewModel()
            advanceUntilIdle()

            assertEquals(1, addonRepository.installAttempts)

            activeProfileProvider.setActive(1L)
            advanceUntilIdle()

            assertEquals(1, addonRepository.installAttempts)
        }

    @Test
    fun SD4_seedFailure_isClearedWhenProfileChanges() =
        runTest(testDispatcher) {
            addonRepository.onInstall = { Outcome.Failure(AppError.Network) }

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.seedFailed)

            addonRepository.onInstall = { Outcome.Success(dummyAddon) }
            activeProfileProvider.setActive(2L)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.seedFailed)
        }

    @Test
    fun SD5_profileChangedDuringSeed_previousSeedIsCancelled() =
        runTest(testDispatcher) {
            addonRepository.onInstall = {
                if (activeProfileProvider.activeProfileId.value == 1L) {
                    delay(500)
                    Outcome.Failure(AppError.Network)
                } else {
                    Outcome.Success(dummyAddon)
                }
            }

            val viewModel = createViewModel()
            advanceTimeBy(100)

            activeProfileProvider.setActive(2L)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.seedFailed)
        }
}

private class FakeSeedingAddonRepository(
    dummyAddon: Addon,
) : AddonRepository {
    private val addons = MutableStateFlow<List<Addon>>(emptyList())
    var installAttempts: Int = 0
        private set
    var onInstall: suspend (String) -> Outcome<Addon> = { Outcome.Success(dummyAddon) }

    override fun observeAll(): Flow<List<Addon>> = addons.asStateFlow()

    override fun observeEnabled(): Flow<List<Addon>> = addons.asStateFlow()

    override fun observeActive(): Flow<List<Addon>> = addons.asStateFlow()

    override fun observeHiddenSharedCount(): Flow<Int> = MutableStateFlow(0).asStateFlow()

    override suspend fun get(transportUrl: String): Addon? = null

    override suspend fun fetchManifest(transportUrl: String): Outcome<AddonManifest> =
        Outcome.Failure(AppError.NotFound)

    override suspend fun install(transportUrl: String): Outcome<Addon> {
        installAttempts++
        return onInstall(transportUrl)
    }

    override suspend fun refresh(transportUrl: String): Outcome<Addon> = Outcome.Failure(AppError.NotFound)

    override suspend fun remove(transportUrl: String) = Unit

    override suspend fun setEnabled(
        transportUrl: String,
        enabled: Boolean,
    ) = Unit

    override suspend fun move(
        transportUrl: String,
        toPosition: Int,
    ) = Unit

    override suspend fun setShared(
        transportUrl: String,
        shared: Boolean,
    ): Outcome<Unit> = Outcome.Success(Unit)

    override suspend fun setSharedEnabled(
        ownerProfileId: Long,
        transportUrl: String,
        enabled: Boolean,
    ) = Unit
}

private class FakeSeedingAppStateRepository : AppStateRepository {
    private val seeded = MutableStateFlow<Set<Long>>(emptySet())
    override val defaultAddonsSeededProfiles: Flow<Set<Long>> = seeded.asStateFlow()

    override suspend fun markDefaultAddonsSeeded(profileId: Long) {
        seeded.value += profileId
    }
}

private class FakeSeedingProfileProvider(
    initial: Long?,
) : ActiveProfileProvider {
    private val mutable = MutableStateFlow(initial)
    override val activeProfileId: StateFlow<Long?> = mutable.asStateFlow()

    fun setActive(profileId: Long) {
        mutable.value = profileId
    }
}

private class FakeSeedingProgressRepository : ProgressRepository {
    override suspend fun get(key: String): WatchProgress? = null

    override suspend fun upsert(progress: WatchProgress) = Unit

    override fun observeContinueWatching(): Flow<List<ContinueWatchingItem>> = MutableStateFlow(emptyList())

    override suspend fun removeFromContinueWatching(metaId: String) = Unit

    override fun observeEpisodeProgress(metaId: String): Flow<Map<String, EpisodeProgress>> =
        MutableStateFlow(emptyMap())

    override suspend fun setWatched(
        meta: MetaPreview,
        episode: EpisodeRef,
        watched: Boolean,
    ) = Unit

    override suspend fun setWatchedMany(
        meta: MetaPreview,
        episodes: List<EpisodeRef>,
        watched: Boolean,
    ) = Unit

    override suspend fun clearInProgress(metaId: String) = Unit

    override fun observeWatchedMovieIds(): Flow<Set<String>> = MutableStateFlow(emptySet())
}

private class FakeSeedingLibraryRepository : LibraryRepository {
    override fun observeListStatuses(): Flow<Map<String, ListStatus>> = MutableStateFlow(emptyMap())

    override fun observeWatchlist(): Flow<List<WatchlistEntry>> = MutableStateFlow(emptyList())

    override suspend fun getItem(metaId: String): LibraryItem? = null

    override suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    ) = Unit

    override suspend fun ensureSnapshot(target: ProgressTarget) = Unit

    override suspend fun setStatusById(
        metaId: String,
        status: ListStatus?,
    ) = Unit
}
