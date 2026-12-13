package com.drift.stream.presentation.home

import com.drift.stream.data.remote.addon.AddonApi
import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.HomeRowLoader
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonOwner
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.LibraryItem
import com.drift.stream.domain.model.LibraryMetaSnapshot
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.ProgressTarget
import com.drift.stream.domain.model.WatchProgress
import com.drift.stream.domain.model.WatchlistEntry
import com.drift.stream.domain.model.toLibrarySnapshot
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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }

    private lateinit var addonRepository: FakeHomeAddonRepository
    private lateinit var appStateRepository: FakeHomeAppStateRepository
    private lateinit var activeProfileProvider: FakeHomeActiveProfileProvider
    private lateinit var libraryRepository: FakeHomeLibraryRepository
    private lateinit var progressRepository: FakeHomeProgressRepository
    private lateinit var contentPrefsRepository: FakeContentPrefsRepository
    private lateinit var catalogApi: FakeHomeCatalogApi
    private lateinit var homeRowLoader: HomeRowLoader

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        addonRepository = FakeHomeAddonRepository()
        appStateRepository = FakeHomeAppStateRepository()
        activeProfileProvider = FakeHomeActiveProfileProvider(1L)
        libraryRepository = FakeHomeLibraryRepository()
        progressRepository = FakeHomeProgressRepository()
        contentPrefsRepository = FakeContentPrefsRepository(initialFamilyMode = true)
        catalogApi = FakeHomeCatalogApi()
        homeRowLoader =
            HomeRowLoader(
                remote = AddonRemoteDataSource(api = catalogApi, json = json, dispatcher = testDispatcher),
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
    fun init_callsSeed() =
        runTest(testDispatcher) {
            createViewModel()
            advanceUntilIdle()

            assertEquals(1, addonRepository.installCalls.size)
        }

    @Test
    fun seedFailure_setsSeedFailedTrue() =
        runTest(testDispatcher) {
            addonRepository.onInstall = { Outcome.Failure(AppError.Network) }

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.seedFailed)
        }

    @Test
    fun rows_appearLoadingThenLoaded() =
        runTest(testDispatcher) {
            val addon = createAddon(name = "Addon1", type = "movie", catalogId = "cat1")
            addonRepository.setAddons(listOf(addon))

            val items = listOf(createMetaPreview("id1", "Title 1"))
            catalogApi.onGet = {
                delay(200)
                catalogJson(items)
            }

            val viewModel = createViewModel()
            advanceTimeBy(50)
            runCurrent()

            val loadingRows = viewModel.uiState.value.rows
            assertEquals(1, loadingRows.size)
            assertTrue(loadingRows[0].status is RowStatus.Loading)

            advanceUntilIdle()

            val loadedRows = viewModel.uiState.value.rows
            assertEquals(1, loadedRows.size)
            assertTrue(loadedRows[0].status is RowStatus.Loaded)
            assertEquals(items, (loadedRows[0].status as RowStatus.Loaded).items)
        }

    @Test
    fun togglingUnrelatedAddon_doesNotReloadUnchangedRows() =
        runTest(testDispatcher) {
            val addon1 = createAddon(name = "Addon1", type = "movie", catalogId = "cat1")
            val addonStream =
                createAddon(name = "StreamAddon", type = "movie", catalogId = "cat2", hasCatalogs = false)
            addonRepository.setAddons(listOf(addon1, addonStream))

            val items = listOf(createMetaPreview("id1", "Title 1"))
            catalogApi.onGet = { catalogJson(items) }

            createViewModel()
            advanceUntilIdle()

            val specUrl = "https://addon1.com/catalog/movie/cat1.json"
            assertEquals(1, catalogApi.callCount(specUrl))

            addonRepository.allAddonsFlow.value = listOf(addon1, addonStream.copy(enabled = false))
            addonRepository.activeAddonsFlow.value = listOf(addon1)
            advanceUntilIdle()

            assertEquals(1, catalogApi.callCount(specUrl))
        }

    @Test
    fun retryKey_reloadsOnlyThatRowWithForceTrue() =
        runTest(testDispatcher) {
            val addon1 = createAddon(name = "Addon1", type = "movie", catalogId = "cat1")
            val addon2 = createAddon(name = "Addon2", type = "series", catalogId = "cat2")
            addonRepository.setAddons(listOf(addon1, addon2))

            var reloadResponse = emptyList<MetaPreview>()
            catalogApi.onGet = { catalogJson(reloadResponse) }

            val viewModel = createViewModel()
            advanceUntilIdle()

            val key1 =
                viewModel.uiState.value.rows[0]
                    .spec.key
            val url1 = "https://addon1.com/catalog/movie/cat1.json"
            val url2 = "https://addon2.com/catalog/series/cat2.json"
            assertEquals(1, catalogApi.callCount(url1))
            assertEquals(1, catalogApi.callCount(url2))

            reloadResponse = listOf(createMetaPreview("id_new", "Reloaded"))
            viewModel.onEvent(HomeEvent.Retry(key1))
            advanceUntilIdle()

            assertEquals(2, catalogApi.callCount(url1))
            assertEquals(1, catalogApi.callCount(url2))
            val loaded =
                viewModel.uiState.value.rows[0]
                    .status as RowStatus.Loaded
            assertEquals("id_new", loaded.items.single().id)
        }

    @Test
    fun refresh_reloadsAllWithForceTrue() =
        runTest(testDispatcher) {
            val addon1 = createAddon(name = "Addon1", type = "movie", catalogId = "cat1")
            val addon2 = createAddon(name = "Addon2", type = "series", catalogId = "cat2")
            addonRepository.setAddons(listOf(addon1, addon2))

            catalogApi.onGet = { catalogJson(emptyList()) }

            val viewModel = createViewModel()
            advanceUntilIdle()

            val url1 = "https://addon1.com/catalog/movie/cat1.json"
            val url2 = "https://addon2.com/catalog/series/cat2.json"

            viewModel.onEvent(HomeEvent.Refresh)
            advanceUntilIdle()

            assertEquals(2, catalogApi.callCount(url1))
            assertEquals(2, catalogApi.callCount(url2))
            assertFalse(viewModel.uiState.value.isRefreshing)
        }

    @Test
    fun twoNetworkFailures_setsOffline() =
        runTest(testDispatcher) {
            val addon1 = createAddon(name = "Addon1", type = "movie", catalogId = "cat1")
            val addon2 = createAddon(name = "Addon2", type = "series", catalogId = "cat2")
            addonRepository.setAddons(listOf(addon1, addon2))

            catalogApi.onGet = { throw IOException("Offline") }

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.offline)
        }

    @Test
    fun failedRow_doesNotAffectOthers() =
        runTest(testDispatcher) {
            val addon1 = createAddon(name = "Addon1", type = "movie", catalogId = "cat1")
            val addon2 = createAddon(name = "Addon2", type = "series", catalogId = "cat2")
            addonRepository.setAddons(listOf(addon1, addon2))

            val successItems = listOf(createMetaPreview("s1", "Success Item"))
            catalogApi.onGet = { url ->
                require("/movie/" !in url) { "Bad payload" }
                catalogJson(successItems)
            }

            val viewModel = createViewModel()
            advanceUntilIdle()

            val rows = viewModel.uiState.value.rows
            assertEquals(2, rows.size)
            assertTrue(rows[0].status is RowStatus.Failed)
            assertEquals(AppError.Parse, (rows[0].status as RowStatus.Failed).error)

            assertTrue(rows[1].status is RowStatus.Loaded)
            assertEquals(successItems, (rows[1].status as RowStatus.Loaded).items)
        }

    @Test
    fun adultItems_areDroppedAndEmptiedRowHidden_whenFamilyModeIsOn() =
        runTest(testDispatcher) {
            val addon = createAddon("u1", type = "movie", catalogId = "top")
            val adultItem = createMetaPreview("a1", "Porn Film")
            val safeItem = createMetaPreview("s1", "Safe Movie")
            catalogApi.onGet = { catalogJson(listOf(adultItem, safeItem)) }

            val viewModel = createViewModel()
            addonRepository.setAddons(listOf(addon))
            advanceUntilIdle()

            val loadedRows = viewModel.uiState.value.rows
            assertEquals(1, loadedRows.size)
            val items = (loadedRows[0].status as RowStatus.Loaded).items
            assertEquals(listOf(safeItem), items)
        }

    @Test
    fun turningFamilyModeOff_restoresAdultItemsWithoutRefetch() =
        runTest(testDispatcher) {
            val addon = createAddon("u1", type = "movie", catalogId = "top")
            val adultItem = createMetaPreview("a1", "Adult Movie", genres = listOf("Erotica"))
            val safeItem = createMetaPreview("s1", "Safe Movie")
            catalogApi.onGet = { catalogJson(listOf(adultItem, safeItem)) }

            val viewModel = createViewModel()
            addonRepository.setAddons(listOf(addon))
            advanceUntilIdle()

            assertEquals(
                1,
                (
                    viewModel.uiState.value.rows[0]
                        .status as RowStatus.Loaded
                ).items.size,
            )

            contentPrefsRepository.familyModeFlow.value = false
            advanceUntilIdle()

            val items =
                (
                    viewModel.uiState.value.rows[0]
                        .status as RowStatus.Loaded
                ).items
            assertEquals(2, items.size)
            assertEquals(1, catalogApi.urls.size)
        }

    @Test
    fun removeContinue_callsRepositoryOnce() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()

            viewModel.onEvent(HomeEvent.RemoveContinue("m1"))
            advanceUntilIdle()

            assertEquals(listOf("m1"), progressRepository.removedMetaIds)
        }

    @Test
    fun continueWatching_followsRepositoryFlow() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val items =
                listOf(
                    ContinueWatchingItem(
                        metaId = "m1",
                        type = "movie",
                        name = "Movie 1",
                        poster = null,
                        videoId = "m1",
                        season = null,
                        episode = null,
                        positionMs = 100L,
                        durationMs = 200L,
                        updatedAt = 1000L,
                    ),
                )

            progressRepository.continueWatchingFlow.value = items
            advanceUntilIdle()

            assertEquals(items, viewModel.uiState.value.continueWatching)
            assertEquals(items, viewModel.continueWatching)
        }

    @Test
    fun HM2_reorder_changesRowOrderWithoutReloading() =
        runTest(testDispatcher) {
            val addon1 = createAddon(name = "Addon1", type = "movie", catalogId = "cat1", position = 0)
            val addon2 = createAddon(name = "Addon2", type = "series", catalogId = "cat2", position = 1)
            addonRepository.setAddons(listOf(addon1, addon2))

            val keyA = "https://Addon1.com/manifest.json|movie|cat1"
            val keyB = "https://Addon2.com/manifest.json|series|cat2"
            catalogApi.onGet = { catalogJson(emptyList()) }

            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(
                listOf(keyA, keyB),
                viewModel.uiState.value.rows
                    .map { it.spec.key },
            )
            val callsBeforeReorder = catalogApi.urls.size
            assertEquals(2, callsBeforeReorder)

            addonRepository.setAddons(listOf(addon1.copy(position = 1), addon2.copy(position = 0)))
            advanceUntilIdle()

            assertEquals(
                listOf(keyB, keyA),
                viewModel.uiState.value.rows
                    .map { it.spec.key },
            )
            assertEquals(callsBeforeReorder, catalogApi.urls.size)
        }

    @Test
    fun HM6_continueWatching_followsRepositoryOrderAndUpdates() =
        runTest(testDispatcher) {
            val itemA =
                ContinueWatchingItem(
                    metaId = "a",
                    type = "movie",
                    name = "Movie A",
                    poster = null,
                    videoId = "a",
                    season = null,
                    episode = null,
                    positionMs = 100L,
                    durationMs = 200L,
                    updatedAt = 1000L,
                )
            val itemB =
                ContinueWatchingItem(
                    metaId = "b",
                    type = "movie",
                    name = "Movie B",
                    poster = null,
                    videoId = "b",
                    season = null,
                    episode = null,
                    positionMs = 150L,
                    durationMs = 200L,
                    updatedAt = 2000L,
                )

            val viewModel = createViewModel()
            progressRepository.continueWatchingFlow.value = listOf(itemA, itemB)
            advanceUntilIdle()

            assertEquals(listOf(itemA, itemB), viewModel.uiState.value.continueWatching)

            progressRepository.continueWatchingFlow.value = listOf(itemB, itemA)
            advanceUntilIdle()

            assertEquals(listOf(itemB, itemA), viewModel.uiState.value.continueWatching)
        }

    @Test
    fun hero_tick_addsAsPlanToWatch() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val item = createMetaPreview("tt1", "Test")

            viewModel.onEvent(HomeEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(
                listOf(item.toLibrarySnapshot() to ListStatus.PLAN_TO_WATCH),
                libraryRepository.setStatusCalls,
            )
        }

    @Test
    fun tick_onWatchingTitle_asksForConfirmationAndCancelChangesNothing() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val item = createMetaPreview("tt1", "Test")

            libraryRepository.listStatusesFlow.value = mapOf("tt1" to ListStatus.WATCHING)
            advanceUntilIdle()

            viewModel.onEvent(HomeEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(item to ListStatus.WATCHING, viewModel.uiState.value.confirmRemoveItem)
            assertTrue(libraryRepository.setStatusCalls.isEmpty())

            viewModel.onEvent(HomeEvent.DismissRemoveDialog)
            advanceUntilIdle()

            assertEquals(null, viewModel.uiState.value.confirmRemoveItem)
            assertTrue(libraryRepository.setStatusCalls.isEmpty())
        }

    @Test
    fun posterMarks_followsFlows() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            libraryRepository.listStatusesFlow.value =
                mapOf("s1" to ListStatus.COMPLETED, "s2" to ListStatus.WATCHING)
            progressRepository.watchedMovieIdsFlow.value = setOf("m1")
            advanceUntilIdle()

            val marks = viewModel.uiState.value.posterMarks
            assertEquals(PosterMark.WATCHED, marks["s1"])
            assertEquals(PosterMark.WATCHING, marks["s2"])
            assertEquals(PosterMark.WATCHED, marks["m1"])
        }

    @Test
    fun WL1_toggleWatchlist_whenAbsent_setsPlanToWatchAndUpdatesState() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val item = createMetaPreview("m10", "Arrival")
            advanceUntilIdle()

            viewModel.onEvent(HomeEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(
                listOf(item.toLibrarySnapshot() to ListStatus.PLAN_TO_WATCH),
                libraryRepository.setStatusCalls,
            )
            assertEquals(setOf("m10"), viewModel.uiState.value.watchlistIds)
            assertEquals(setOf("m10"), viewModel.watchlistIds)
            assertEquals(mapOf("m10" to ListStatus.PLAN_TO_WATCH), viewModel.uiState.value.listStatuses)
        }

    @Test
    fun WL2_toggleWatchlist_whenPlanToWatch_removesWithoutQuestion() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val item = createMetaPreview("m11", "Inception")
            libraryRepository.listStatusesFlow.value = mapOf("m11" to ListStatus.PLAN_TO_WATCH)
            advanceUntilIdle()

            viewModel.onEvent(HomeEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(null, viewModel.uiState.value.confirmRemoveItem)
            assertEquals(listOf(item.toLibrarySnapshot() to null), libraryRepository.setStatusCalls)
            assertTrue(
                viewModel.uiState.value.watchlistIds
                    .isEmpty(),
            )
        }

    @Test
    fun WL3_posterMarks_combineStatusesAndWatchedMovies_completedAndWatchedGiveWatched() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            libraryRepository.listStatusesFlow.value =
                mapOf(
                    "c1" to ListStatus.COMPLETED,
                    "w1" to ListStatus.WATCHING,
                    "p1" to ListStatus.PLAN_TO_WATCH,
                )
            progressRepository.watchedMovieIdsFlow.value = setOf("mv1", "w1")
            advanceUntilIdle()

            val marks = viewModel.uiState.value.posterMarks
            assertEquals(PosterMark.WATCHED, marks["c1"])
            assertEquals(PosterMark.WATCHED, marks["mv1"])
            assertEquals(PosterMark.WATCHED, marks["w1"])
            assertEquals(null, marks["p1"])
        }

    private fun createAddon(
        name: String,
        type: String,
        catalogId: String,
        hasCatalogs: Boolean = true,
        position: Int = 0,
    ): Addon =
        Addon(
            transportUrl = "https://$name.com/manifest.json",
            manifest =
                AddonManifest(
                    id = "id.$name",
                    version = "1.0.0",
                    name = name,
                    description = "",
                    logo = null,
                    background = null,
                    types = listOf(type),
                    idPrefixes = null,
                    resources = emptyList(),
                    catalogs =
                        if (hasCatalogs) {
                            listOf(
                                CatalogSpec(
                                    type = type,
                                    id = catalogId,
                                    name = "Catalog $name",
                                    extras = emptyList(),
                                ),
                            )
                        } else {
                            emptyList()
                        },
                    behaviorHints =
                        ManifestHints(
                            adult = false,
                            p2p = false,
                            configurable = false,
                            configurationRequired = false,
                        ),
                ),
            enabled = true,
            position = position,
            source = AddonSource.LOCAL,
            installedAt = 0L,
        )

    private fun createMetaPreview(
        id: String,
        name: String,
        genres: List<String> = emptyList(),
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = "movie",
            name = name,
            poster = null,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = null,
            imdbRating = null,
            genres = genres,
        )

    private fun catalogJson(items: List<MetaPreview>): JsonElement =
        buildJsonObject {
            putJsonArray("metas") {
                for (item in items) {
                    add(
                        buildJsonObject {
                            put("id", item.id)
                            put("type", item.type)
                            put("name", item.name)
                            if (item.genres.isNotEmpty()) {
                                putJsonArray("genres") {
                                    item.genres.forEach { genre ->
                                        add(kotlinx.serialization.json.JsonPrimitive(genre))
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
}

private class FakeHomeAddonRepository : AddonRepository {
    val allAddonsFlow = MutableStateFlow<List<Addon>>(emptyList())
    val activeAddonsFlow = MutableStateFlow<List<Addon>>(emptyList())
    val installCalls = mutableListOf<String>()
    var onInstall: suspend (String) -> Outcome<Addon> = { Outcome.Failure(AppError.NotFound) }

    fun setAddons(addons: List<Addon>) {
        allAddonsFlow.value = addons
        activeAddonsFlow.value = addons.filter { it.enabled }
    }

    override fun observeAll(): Flow<List<Addon>> = allAddonsFlow.asStateFlow()

    override fun observeEnabled(): Flow<List<Addon>> = activeAddonsFlow.asStateFlow()

    override fun observeActive(): Flow<List<Addon>> = activeAddonsFlow.asStateFlow()

    override fun observeHiddenSharedCount(): Flow<Int> = MutableStateFlow(0).asStateFlow()

    override suspend fun get(transportUrl: String): Addon? =
        allAddonsFlow.value.firstOrNull { it.transportUrl == transportUrl }

    override suspend fun fetchManifest(transportUrl: String): Outcome<AddonManifest> =
        Outcome.Failure(AppError.NotFound)

    override suspend fun install(transportUrl: String): Outcome<Addon> {
        installCalls.add(transportUrl)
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

private class FakeHomeAppStateRepository : AppStateRepository {
    private val seeded = MutableStateFlow<Set<Long>>(emptySet())
    override val defaultAddonsSeededProfiles: Flow<Set<Long>> = seeded.asStateFlow()

    override suspend fun markDefaultAddonsSeeded(profileId: Long) {
        seeded.value += profileId
    }
}

private class FakeHomeActiveProfileProvider(
    initialId: Long?,
) : ActiveProfileProvider {
    private val mutable = MutableStateFlow(initialId)
    override val activeProfileId: StateFlow<Long?> = mutable.asStateFlow()

    fun setActive(profileId: Long) {
        mutable.value = profileId
    }
}

private class FakeHomeLibraryRepository : LibraryRepository {
    val listStatusesFlow = MutableStateFlow<Map<String, ListStatus>>(emptyMap())
    val setStatusCalls = mutableListOf<Pair<LibraryMetaSnapshot, ListStatus?>>()

    override fun observeListStatuses(): Flow<Map<String, ListStatus>> = listStatusesFlow.asStateFlow()

    override fun observeWatchlist(): Flow<List<WatchlistEntry>> = MutableStateFlow(emptyList())

    override suspend fun getItem(metaId: String): LibraryItem? = null

    override suspend fun setStatus(
        snapshot: LibraryMetaSnapshot,
        status: ListStatus?,
    ) {
        setStatusCalls.add(snapshot to status)
        val updated = listStatusesFlow.value.toMutableMap()
        if (status == null) {
            updated.remove(snapshot.id)
        } else {
            updated[snapshot.id] = status
        }
        listStatusesFlow.value = updated
    }

    override suspend fun ensureSnapshot(target: ProgressTarget) = Unit

    override suspend fun setStatusById(
        metaId: String,
        status: ListStatus?,
    ) = Unit
}

private class FakeHomeProgressRepository : ProgressRepository {
    val continueWatchingFlow = MutableStateFlow<List<ContinueWatchingItem>>(emptyList())
    val watchedMovieIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    val removedMetaIds = mutableListOf<String>()

    override suspend fun get(key: String): WatchProgress? = null

    override suspend fun upsert(progress: WatchProgress) = Unit

    override fun observeContinueWatching(): Flow<List<ContinueWatchingItem>> = continueWatchingFlow.asStateFlow()

    override suspend fun removeFromContinueWatching(metaId: String) {
        removedMetaIds.add(metaId)
    }

    override fun observeEpisodeProgress(metaId: String): Flow<Map<String, EpisodeProgress>> =
        MutableStateFlow(emptyMap())

    override suspend fun setWatched(
        metaId: String,
        episode: EpisodeRef,
        watched: Boolean,
        nowMs: Long,
    ) = Unit

    override suspend fun setWatchedMany(
        metaId: String,
        episodes: List<EpisodeRef>,
        watched: Boolean,
        nowMs: Long,
    ) = Unit

    override suspend fun clearInProgress(metaId: String) = Unit

    override fun observeWatchedMovieIds(): Flow<Set<String>> = watchedMovieIdsFlow.asStateFlow()
}

private class FakeHomeCatalogApi : AddonApi {
    val urls = mutableListOf<String>()
    var onGet: suspend (String) -> JsonElement = {
        buildJsonObject { putJsonArray("metas") {} }
    }

    fun callCount(url: String): Int = urls.count { it == url }

    override suspend fun get(url: String): JsonElement {
        urls.add(url)
        return onGet(url)
    }
}
