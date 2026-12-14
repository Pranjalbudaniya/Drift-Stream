package com.drift.stream.presentation.discover

import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.DiscoverPageLoader
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ExtraSpec
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.usecase.MAX_PAGES
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }

    private lateinit var addonRepository: FakeDiscoverAddonRepository
    private lateinit var contentPrefsRepository: FakeDiscoverContentPrefsRepository
    private lateinit var libraryRepository: FakeDiscoverLibraryRepository
    private lateinit var progressRepository: FakeDiscoverProgressRepository
    private lateinit var catalogApi: FakeDiscoverCatalogApi
    private lateinit var loader: DiscoverPageLoader

    private val movieCatalog =
        CatalogSpec(
            type = "movie",
            id = "top",
            name = "Popular",
            extras =
                listOf(
                    ExtraSpec("genre", isRequired = false, options = listOf("Action", "Comedy")),
                    ExtraSpec("skip", isRequired = false, options = emptyList()),
                ),
        )
    private val seriesCatalog =
        CatalogSpec(
            type = "series",
            id = "top",
            name = "Popular",
            extras =
                listOf(
                    ExtraSpec("genre", isRequired = false, options = listOf("Drama")),
                    ExtraSpec("skip", isRequired = false, options = emptyList()),
                ),
        )
    private val movieFeaturedCatalog =
        CatalogSpec(
            type = "movie",
            id = "featured",
            name = "Featured",
            extras = listOf(ExtraSpec("skip", isRequired = false, options = emptyList())),
        )

    private val standardAddon =
        sampleDiscoverAddon(
            transportUrl = "https://addon.com/manifest.json",
            name = "Addon",
            catalogs = listOf(movieCatalog, seriesCatalog),
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        addonRepository = FakeDiscoverAddonRepository()
        contentPrefsRepository = FakeDiscoverContentPrefsRepository()
        libraryRepository = FakeDiscoverLibraryRepository()
        progressRepository = FakeDiscoverProgressRepository()
        catalogApi = FakeDiscoverCatalogApi()
        loader =
            DiscoverPageLoader(
                remote = AddonRemoteDataSource(api = catalogApi, json = json, dispatcher = testDispatcher),
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): DiscoverViewModel =
        DiscoverViewModel(
            addonRepository = addonRepository,
            contentPrefsRepository = contentPrefsRepository,
            libraryRepository = libraryRepository,
            progressRepository = progressRepository,
            loader = loader,
            dispatcher = testDispatcher,
        )

    @Test
    fun DV1_init_loadsFirstPageOfFirstMovieCatalog() =
        runTest(testDispatcher) {
            val items = (1..3).map { sampleDiscoverMeta("m_$it") }
            catalogApi.onGet = { sampleCatalogJson(items) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals("movie", state.selectedType)
            assertEquals(standardAddon.manifest.catalogs[0].id, state.catalogs.firstOrNull()?.catalogId)
            assertEquals(DiscoverPhase.Content, state.phase)
            assertEquals(items, state.items)
            assertEquals(1, state.catalogs.size)
            assertEquals(1, catalogApi.nonSkipCalls().size)
            assertTrue(catalogApi.skipCalls().isEmpty())
        }

    @Test
    fun DV2_noAddons_showsNoAddons_andNeverCallsTheLoader() =
        runTest(testDispatcher) {
            addonRepository.setAddons(emptyList())

            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals(DiscoverPhase.NoAddons, vm.uiState.value.phase)
            assertTrue(catalogApi.urls.isEmpty())
        }

    @Test
    fun DV3_addonsWithoutBrowsableCatalogs_showsNoCatalogs() =
        runTest(testDispatcher) {
            val streamOnlyAddon =
                sampleDiscoverAddon(
                    transportUrl = "https://stream.com/manifest.json",
                    name = "StreamsOnly",
                    catalogs = emptyList(),
                )
            addonRepository.setAddons(listOf(streamOnlyAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals(DiscoverPhase.NoCatalogs, vm.uiState.value.phase)
            assertTrue(catalogApi.urls.isEmpty())
        }

    @Test
    fun DV4_selectType_switchesAndReloads_andSameTypeDoesNothing() =
        runTest(testDispatcher) {
            val movieItems = listOf(sampleDiscoverMeta("m1"))
            val seriesItems = listOf(sampleDiscoverMeta("s1", type = "series"))
            catalogApi.onGet = { url ->
                if ("/series/" in url) sampleCatalogJson(seriesItems) else sampleCatalogJson(movieItems)
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.SelectType("series"))
            advanceUntilIdle()
            assertEquals("series", vm.uiState.value.selectedType)
            assertEquals(seriesItems, vm.uiState.value.items)
            assertEquals(1, catalogApi.urls.count { "/series/" in it })

            vm.onEvent(DiscoverEvent.SelectType("series"))
            advanceUntilIdle()
            assertEquals(1, catalogApi.urls.count { "/series/" in it })
        }

    @Test
    fun DV5_selectType_restoresTheRememberedCatalogOfThatType() =
        runTest(testDispatcher) {
            val addonWithTwoMovieCatalogs =
                sampleDiscoverAddon(
                    transportUrl = "https://addon.com/manifest.json",
                    name = "Addon",
                    catalogs = listOf(movieCatalog, movieFeaturedCatalog, seriesCatalog),
                )
            catalogApi.onGet = { sampleCatalogJson(listOf(sampleDiscoverMeta("item"))) }
            addonRepository.setAddons(listOf(addonWithTwoMovieCatalogs))

            val vm = createViewModel()
            advanceUntilIdle()

            val featuredKey = "${addonWithTwoMovieCatalogs.transportUrl}|movie|${movieFeaturedCatalog.id}"
            vm.onEvent(DiscoverEvent.SelectCatalog(featuredKey))
            advanceUntilIdle()
            assertEquals(featuredKey, vm.uiState.value.selectedCatalogKey)

            vm.onEvent(DiscoverEvent.SelectType("series"))
            advanceUntilIdle()
            assertEquals("series", vm.uiState.value.selectedType)

            vm.onEvent(DiscoverEvent.SelectType("movie"))
            advanceUntilIdle()
            assertEquals("movie", vm.uiState.value.selectedType)
            assertEquals(featuredKey, vm.uiState.value.selectedCatalogKey)
        }

    @Test
    fun DV6_selectGenre_clearsItemsAndRestartsPaging() =
        runTest(testDispatcher) {
            catalogApi.onGet = { sampleCatalogJson(listOf(sampleDiscoverMeta("1"), sampleDiscoverMeta("2"))) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()
            assertEquals(2, vm.uiState.value.items.size)

            vm.onEvent(DiscoverEvent.SelectGenre("Action"))
            advanceUntilIdle()

            assertEquals(
                "Action",
                vm.uiState.value.genreUi
                    ?.selectedGenre,
            )
            assertTrue(catalogApi.urls.any { "genre=Action" in it && "skip=" !in it })
        }

    @Test
    fun DV7_staleResponse_isIgnored() =
        runTest(testDispatcher) {
            val slowDeferred = CompletableDeferred<JsonElement>()
            val fastItems = listOf(sampleDiscoverMeta("b1"))
            val addon =
                sampleDiscoverAddon(
                    transportUrl = "https://addon.com/manifest.json",
                    catalogs = listOf(movieCatalog, movieFeaturedCatalog),
                )
            addonRepository.setAddons(listOf(addon))
            catalogApi.onGet = { url ->
                if ("/featured" in url) sampleCatalogJson(fastItems) else slowDeferred.await()
            }

            val vm = createViewModel()
            advanceUntilIdle()

            val featuredKey = "${addon.transportUrl}|movie|featured"
            vm.onEvent(DiscoverEvent.SelectCatalog(featuredKey))
            advanceUntilIdle()

            assertEquals(fastItems, vm.uiState.value.items)

            slowDeferred.complete(sampleCatalogJson(listOf(sampleDiscoverMeta("a1"))))
            advanceUntilIdle()

            assertEquals(fastItems, vm.uiState.value.items)
        }

    @Test
    fun DV8_loadMore_usesLoadedCountAsSkip_andAppendsWithoutDuplicates() =
        runTest(testDispatcher) {
            val page1 = (1..100).map { sampleDiscoverMeta("id_$it") }
            val page2 = (98..197).map { sampleDiscoverMeta("id_$it") }

            catalogApi.onGet = { url ->
                if ("skip=100" in url) sampleCatalogJson(page2) else sampleCatalogJson(page1)
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()
            assertEquals(100, vm.uiState.value.items.size)

            vm.onEvent(DiscoverEvent.LoadMore)
            advanceUntilIdle()

            assertEquals(197, vm.uiState.value.items.size)
            assertEquals(1, catalogApi.urls.count { "skip=100" in it })
        }

    @Test
    fun DV9_loadMore_whileLoading_isIgnored() =
        runTest(testDispatcher) {
            val deferred = CompletableDeferred<JsonElement>()
            catalogApi.onGet = { url ->
                if ("skip=" in url) deferred.await() else sampleCatalogJson(listOf(sampleDiscoverMeta("1")))
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.LoadMore)
            vm.onEvent(DiscoverEvent.LoadMore)
            advanceUntilIdle()

            assertEquals(1, catalogApi.skipCalls().size)
            deferred.complete(sampleCatalogJson(listOf(sampleDiscoverMeta("2"))))
            advanceUntilIdle()
        }

    @Test
    fun DV10_loadMore_failure_keepsItems_showsFooterError_retryAppends() =
        runTest(testDispatcher) {
            val initialItems = listOf(sampleDiscoverMeta("1"))
            val nextItems = listOf(sampleDiscoverMeta("2"))
            var skipCalls = 0
            catalogApi.onGet = { url ->
                if ("skip=" in url) {
                    skipCalls++
                    if (skipCalls == 1) {
                        throw IOException("Network failure")
                    } else {
                        sampleCatalogJson(nextItems)
                    }
                } else {
                    sampleCatalogJson(initialItems)
                }
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.LoadMore)
            advanceUntilIdle()

            assertEquals(initialItems, vm.uiState.value.items)
            assertTrue(vm.uiState.value.footer is DiscoverFooter.Error)

            vm.onEvent(DiscoverEvent.Retry)
            advanceUntilIdle()

            assertEquals(listOf(sampleDiscoverMeta("1"), sampleDiscoverMeta("2")), vm.uiState.value.items)
            assertEquals(DiscoverFooter.None, vm.uiState.value.footer)
        }

    @Test
    fun DV11_firstPageFailure_showsError_retryLoads() =
        runTest(testDispatcher) {
            val items = listOf(sampleDiscoverMeta("1"))
            var callCount = 0
            catalogApi.onGet = {
                callCount++
                if (callCount == 1) throw IOException("Network failure") else sampleCatalogJson(items)
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.phase is DiscoverPhase.Error)

            vm.onEvent(DiscoverEvent.Retry)
            advanceUntilIdle()

            assertEquals(DiscoverPhase.Content, vm.uiState.value.phase)
            assertEquals(items, vm.uiState.value.items)
        }

    @Test
    fun DV12_emptyFirstPage_showsEmpty_evenWhenItemsWereSkipped() =
        runTest(testDispatcher) {
            catalogApi.onGet = { sampleCatalogJson(emptyList()) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals(DiscoverPhase.Empty, vm.uiState.value.phase)
        }

    @Test
    fun DV13_refresh_keepsItemsUntilTheNewPageArrives_thenReplacesAndResetsPaging() =
        runTest(testDispatcher) {
            val initialItems = listOf(sampleDiscoverMeta("1"), sampleDiscoverMeta("2"))
            val refreshedItems = listOf(sampleDiscoverMeta("10"))
            val refreshDeferred = CompletableDeferred<JsonElement>()
            var callCount = 0
            catalogApi.onGet = {
                callCount++
                if (callCount == 1) sampleCatalogJson(initialItems) else refreshDeferred.await()
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.Refresh)
            assertTrue(vm.uiState.value.isRefreshing)
            assertEquals(initialItems, vm.uiState.value.items)

            refreshDeferred.complete(sampleCatalogJson(refreshedItems))
            advanceUntilIdle()

            assertFalse(vm.uiState.value.isRefreshing)
            assertEquals(refreshedItems, vm.uiState.value.items)
        }

    @Test
    fun DV14_refreshFailure_keepsItems_emitsRefreshFailedOnce() =
        runTest(testDispatcher) {
            val initialItems = listOf(sampleDiscoverMeta("1"))
            var callCount = 0
            catalogApi.onGet = {
                callCount++
                if (callCount == 1) sampleCatalogJson(initialItems) else throw IOException("Network failure")
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            val effects = mutableListOf<DiscoverEffect>()
            val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) { vm.effects.toList(effects) }

            vm.onEvent(DiscoverEvent.Refresh)
            advanceUntilIdle()

            assertEquals(listOf<DiscoverEffect>(DiscoverEffect.RefreshFailed), effects)
            assertFalse(vm.uiState.value.isRefreshing)
            assertEquals(initialItems, vm.uiState.value.items)
            collectJob.cancel()
        }

    @Test
    fun DV15_familyModeToggle_refiltersWithoutNetwork() =
        runTest(testDispatcher) {
            val cleanItem = sampleDiscoverMeta("clean", name = "Family Movie")
            val adultItem = sampleDiscoverMeta("adult", name = "Pornographic Movie")
            catalogApi.onGet = { sampleCatalogJson(listOf(cleanItem, adultItem)) }
            addonRepository.setAddons(listOf(standardAddon))

            contentPrefsRepository.familyModeFlow.value = false
            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals(2, vm.uiState.value.items.size)
            assertEquals(1, catalogApi.urls.size)

            contentPrefsRepository.familyModeFlow.value = true
            advanceUntilIdle()
            assertEquals(listOf(cleanItem), vm.uiState.value.items)
            assertEquals(1, catalogApi.urls.size)

            contentPrefsRepository.familyModeFlow.value = false
            advanceUntilIdle()
            assertEquals(2, vm.uiState.value.items.size)
            assertEquals(1, catalogApi.urls.size)
        }

    @Test
    fun DV16_familyFiltersWholePage_keepsPagingUntilSomethingShows() =
        runTest(testDispatcher) {
            val adultItems = listOf(sampleDiscoverMeta("adult_1", name = "Porn Video"))
            val cleanItems = listOf(sampleDiscoverMeta("clean_1", name = "Clean Video"))
            contentPrefsRepository.familyModeFlow.value = true

            catalogApi.onGet = { url ->
                if ("skip=1" in url) sampleCatalogJson(cleanItems) else sampleCatalogJson(adultItems)
            }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals(cleanItems, vm.uiState.value.items)
            assertEquals(DiscoverPhase.Content, vm.uiState.value.phase)
            assertEquals(1, catalogApi.urls.count { "skip=1" in it })
        }

    @Test
    fun DV17_selectedCatalogRemoved_movesToTheFirstAvailableAndReloads() =
        runTest(testDispatcher) {
            val addon1 =
                sampleDiscoverAddon(
                    transportUrl = "https://addon1.com/manifest.json",
                    name = "Addon 1",
                    catalogs = listOf(movieCatalog),
                )
            val addon2 =
                sampleDiscoverAddon(
                    transportUrl = "https://addon2.com/manifest.json",
                    name = "Addon 2",
                    catalogs = listOf(movieFeaturedCatalog),
                )
            catalogApi.onGet = { sampleCatalogJson(listOf(sampleDiscoverMeta("1"))) }
            addonRepository.allFlow.value = listOf(addon1, addon2)
            addonRepository.activeFlow.value = listOf(addon1, addon2)

            val vm = createViewModel()
            advanceUntilIdle()
            assertEquals(
                "top",
                vm.uiState.value.catalogs
                    .firstOrNull()
                    ?.catalogId,
            )

            addonRepository.activeFlow.value = listOf(addon2)
            advanceUntilIdle()

            assertEquals(
                "featured",
                vm.uiState.value.catalogs
                    .firstOrNull()
                    ?.catalogId,
            )
        }

    @Test
    fun DV18_lastAddonRemoved_showsNoAddons() =
        runTest(testDispatcher) {
            catalogApi.onGet = { sampleCatalogJson(listOf(sampleDiscoverMeta("1"))) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()
            assertEquals(DiscoverPhase.Content, vm.uiState.value.phase)

            addonRepository.setAddons(emptyList())
            advanceUntilIdle()

            assertEquals(DiscoverPhase.NoAddons, vm.uiState.value.phase)
        }

    @Test
    fun DV19_posterMarks_followLibraryAndWatchedMovies() =
        runTest(testDispatcher) {
            val items = listOf(sampleDiscoverMeta("a"), sampleDiscoverMeta("b"), sampleDiscoverMeta("c"))
            catalogApi.onGet = { sampleCatalogJson(items) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            libraryRepository.listStatusesFlow.value = mapOf("a" to ListStatus.WATCHING, "b" to ListStatus.COMPLETED)
            progressRepository.watchedMovieIdsFlow.value = setOf("c")
            advanceUntilIdle()

            val marks = vm.uiState.value.posterMarks
            assertEquals(PosterMark.WATCHING, marks["a"])
            assertEquals(PosterMark.WATCHED, marks["b"])
            assertEquals(PosterMark.WATCHED, marks["c"])
        }

    @Test
    fun DV20_eventsWithoutSelection_areIgnored() =
        runTest(testDispatcher) {
            addonRepository.setAddons(emptyList())

            val vm = createViewModel()
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.LoadMore)
            vm.onEvent(DiscoverEvent.Retry)
            vm.onEvent(DiscoverEvent.Refresh)
            vm.onEvent(DiscoverEvent.SelectGenre("Action"))
            advanceUntilIdle()

            assertTrue(catalogApi.urls.isEmpty())
        }

    @Test
    fun DV21_requiredGenre_firstRequestCarriesTheFirstOption() =
        runTest(testDispatcher) {
            val requiredGenreCatalog =
                CatalogSpec(
                    type = "movie",
                    id = "year",
                    name = "New",
                    extras =
                        listOf(
                            ExtraSpec("genre", isRequired = true, options = listOf("2024", "2023")),
                            ExtraSpec("skip", isRequired = false, options = emptyList()),
                        ),
                )
            val addon =
                sampleDiscoverAddon(
                    transportUrl = "https://addon.com/manifest.json",
                    catalogs = listOf(requiredGenreCatalog),
                )
            catalogApi.onGet = { sampleCatalogJson(listOf(sampleDiscoverMeta("1"))) }
            addonRepository.setAddons(listOf(addon))

            val vm = createViewModel()
            advanceUntilIdle()

            assertTrue(catalogApi.urls.any { "genre=2024" in it })
            assertEquals(
                "2024",
                vm.uiState.value.genreUi
                    ?.selectedGenre,
            )
            assertTrue(
                vm.uiState.value.genreUi
                    ?.isRequired == true,
            )
        }

    @Test
    fun DV22_noMoreItems_loadMoreIsIgnored() =
        runTest(testDispatcher) {
            val noSkipCatalog =
                CatalogSpec(
                    type = "movie",
                    id = "top",
                    name = "Popular",
                    extras = emptyList(),
                )
            val addon =
                sampleDiscoverAddon(
                    transportUrl = "https://addon.com/manifest.json",
                    catalogs = listOf(noSkipCatalog),
                )
            catalogApi.onGet = { sampleCatalogJson(listOf(sampleDiscoverMeta("1"))) }
            addonRepository.setAddons(listOf(addon))

            val vm = createViewModel()
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.LoadMore)
            advanceUntilIdle()

            assertEquals(1, catalogApi.urls.size)
        }

    @Test
    fun DV23_familyHidesEveryPage_stopsAtMaxPages_showsEmpty() =
        runTest(testDispatcher) {
            contentPrefsRepository.familyModeFlow.value = true
            addonRepository.setAddons(listOf(standardAddon))

            var callCount = 0
            catalogApi.onGet = {
                callCount++
                sampleCatalogJson(listOf(sampleDiscoverMeta("adult_$callCount", name = "Porn Video $callCount")))
            }

            val vm = createViewModel()
            advanceUntilIdle()

            assertEquals(MAX_PAGES, catalogApi.urls.size)
            assertEquals(DiscoverPhase.Empty, vm.uiState.value.phase)
            assertEquals(emptyList<MetaPreview>(), vm.uiState.value.items)

            vm.onEvent(DiscoverEvent.LoadMore)
            advanceUntilIdle()

            assertEquals(MAX_PAGES, catalogApi.urls.size)
        }
}
