package com.drift.stream.presentation.search

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ExtraSpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonElement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private lateinit var harness: SearchViewModelHarness

    @Before
    fun setUp() {
        harness = SearchViewModelHarness()
        Dispatchers.setMain(harness.testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun SV1_initial_isIdle_noRequests() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            assertEquals(SearchPhase.Idle, vm.uiState.value.phase)
            assertTrue(harness.catalogApi.urls.isEmpty())
        }

    @Test
    fun SV2_oneChar_isTooShort_noRequests() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("a"))
            advanceTimeBy(1000)
            advanceUntilIdle()

            assertEquals(SearchPhase.TooShort, vm.uiState.value.phase)
            assertTrue(harness.catalogApi.urls.isEmpty())
        }

    @Test
    fun SV3_twoChars_searchesOnlyAfterTheDebounce() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("du"))
            advanceTimeBy(399)
            runCurrent()
            assertTrue(harness.catalogApi.urls.isEmpty())

            advanceTimeBy(1)
            advanceUntilIdle()
            assertEquals(1, harness.catalogApi.urls.size)
            assertTrue("search=du" in harness.catalogApi.urls.single())
        }

    @Test
    fun SV4_fastTyping_searchesOnlyTheLastQuery() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("du"))
            advanceTimeBy(100)
            vm.onEvent(SearchEvent.QueryChanged("dun"))
            advanceTimeBy(100)
            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()

            assertEquals(1, harness.catalogApi.urls.size)
            assertTrue("search=dune" in harness.catalogApi.urls.single())
        }

    @Test
    fun SV5_sameNormalizedQuery_doesNotSearchAgain() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()
            assertEquals(1, harness.catalogApi.urls.size)

            vm.onEvent(SearchEvent.QueryChanged("dune "))
            advanceTimeBy(500)
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(500)
            advanceUntilIdle()

            assertEquals(1, harness.catalogApi.urls.size)
        }

    @Test
    fun SV6_submit_searchesImmediately_andSavesHistory() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            vm.onEvent(SearchEvent.Submit)
            advanceUntilIdle()

            assertEquals(1, harness.catalogApi.urls.size)
            assertTrue("search=dune" in harness.catalogApi.urls.single())
            assertEquals(listOf("dune"), harness.searchHistoryRepository.savedQueries)
        }

    @Test
    fun SV7_queryChange_cancelsInFlight_staleRowsAreIgnored() =
        runTest(harness.testDispatcher) {
            val duneDeferred = CompletableDeferred<JsonElement>()
            val alienDeferred = CompletableDeferred<JsonElement>()

            harness.catalogApi.onGet = { url ->
                if ("search=dune" in url) duneDeferred.await() else alienDeferred.await()
            }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            runCurrent()

            vm.onEvent(SearchEvent.QueryChanged("alien"))
            advanceTimeBy(400)
            runCurrent()

            alienDeferred.complete(sampleSearchCatalogJson(listOf(sampleSearchMeta("alien_1"))))
            advanceTimeBy(100)
            runCurrent()

            duneDeferred.complete(sampleSearchCatalogJson(listOf(sampleSearchMeta("dune_1"))))
            advanceUntilIdle()

            val rows = vm.uiState.value.rows
            assertEquals(1, rows.size)
            assertEquals(
                "alien_1",
                rows
                    .first()
                    .items
                    .first()
                    .id,
            )
        }

    @Test
    fun SV8_rowsArriveProgressively_inCatalogOrder() =
        runTest(harness.testDispatcher) {
            val twoCatalogAddon =
                sampleSearchAddon(
                    transportUrl = "https://addon.com/manifest.json",
                    name = "Addon",
                    catalogs = listOf(harness.searchMovieCatalog, harness.searchSeriesCatalog),
                )
            harness.addonRepository.setAddons(listOf(twoCatalogAddon))

            val cat1Deferred = CompletableDeferred<JsonElement>()
            val cat2Deferred = CompletableDeferred<JsonElement>()
            harness.catalogApi.onGet = { url ->
                if ("/catalog/series/" in url) cat2Deferred.await() else cat1Deferred.await()
            }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            runCurrent()

            cat2Deferred.complete(sampleSearchCatalogJson(listOf(sampleSearchMeta("series_1"))))
            advanceTimeBy(10)
            runCurrent()

            val intermediateRows = vm.uiState.value.rows
            assertEquals(1, intermediateRows.size)
            assertEquals("series", intermediateRows[0].catalog.type)

            cat1Deferred.complete(sampleSearchCatalogJson(listOf(sampleSearchMeta("movie_1"))))
            advanceUntilIdle()

            val finalRows = vm.uiState.value.rows
            assertEquals(2, finalRows.size)
            assertEquals("movie", finalRows[0].catalog.type)
            assertEquals("series", finalRows[1].catalog.type)
        }

    @Test
    fun SV9_emptyRows_areHidden_noResultsWhenAllFinishEmpty() =
        runTest(harness.testDispatcher) {
            val deferred = CompletableDeferred<JsonElement>()
            harness.catalogApi.onGet = { deferred.await() }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            runCurrent()

            assertEquals(SearchPhase.Searching, vm.uiState.value.phase)
            assertTrue(
                vm.uiState.value.rows
                    .isEmpty(),
            )

            deferred.complete(sampleSearchCatalogJson(emptyList()))
            advanceUntilIdle()

            assertEquals(SearchPhase.NoResults, vm.uiState.value.phase)
            assertTrue(
                vm.uiState.value.rows
                    .isEmpty(),
            )
        }

    @Test
    fun SV10_someFailed_keepsRows_reportsFailedCount() =
        runTest(harness.testDispatcher) {
            val cat3 = CatalogSpec("other", "top", "Other", extras = listOf(ExtraSpec("search", false, emptyList())))
            val addon =
                sampleSearchAddon(
                    "https://a.com",
                    "A",
                    listOf(harness.searchMovieCatalog, harness.searchSeriesCatalog, cat3),
                )
            harness.addonRepository.setAddons(listOf(addon))

            harness.catalogApi.onGet = { url ->
                when {
                    "/catalog/movie/" in url -> sampleSearchCatalogJson(listOf(sampleSearchMeta("m1")))
                    "/catalog/series/" in url -> sampleSearchCatalogJson(listOf(sampleSearchMeta("s1")))
                    else -> throw IOException("network fail")
                }
            }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(SearchPhase.Results, state.phase)
            assertEquals(2, state.rows.size)
            assertEquals(1, state.failedCount)
        }

    @Test
    fun SV11_allFailed_showsError_retryRerunsOnlyFailedRows() =
        runTest(harness.testDispatcher) {
            val twoCatalogAddon =
                sampleSearchAddon(
                    transportUrl = "https://addon.com/manifest.json",
                    name = "Addon",
                    catalogs = listOf(harness.searchMovieCatalog, harness.searchSeriesCatalog),
                )
            harness.addonRepository.setAddons(listOf(twoCatalogAddon))
            harness.catalogApi.onGet = { throw IOException("down") }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()

            assertEquals(SearchPhase.Error(AppError.Network), vm.uiState.value.phase)

            harness.catalogApi.onGet = { url ->
                if ("/catalog/movie/" in url) {
                    sampleSearchCatalogJson(listOf(sampleSearchMeta("m1")))
                } else {
                    throw IOException("still down")
                }
            }
            vm.onEvent(SearchEvent.Retry)
            advanceUntilIdle()

            assertEquals(SearchPhase.Results, vm.uiState.value.phase)
            assertEquals(1, vm.uiState.value.rows.size)
            assertEquals(1, vm.uiState.value.failedCount)

            harness.catalogApi.urls.clear()
            harness.catalogApi.onGet = { sampleSearchCatalogJson(listOf(sampleSearchMeta("s1"))) }
            vm.onEvent(SearchEvent.Retry)
            advanceUntilIdle()

            assertEquals(1, harness.catalogApi.urls.size)
            assertTrue("/catalog/series/" in harness.catalogApi.urls.single())
            assertEquals(2, vm.uiState.value.rows.size)
            assertEquals(0, vm.uiState.value.failedCount)
        }

    @Test
    fun SV12_noSearchCatalogs_showsNoSearchAddons_noRequests() =
        runTest(harness.testDispatcher) {
            val noSearchCatalog = CatalogSpec("movie", "top", "Popular", extras = emptyList())
            val noSearchAddon = sampleSearchAddon("https://a.com", "A", listOf(noSearchCatalog))
            harness.addonRepository.setAddons(listOf(noSearchAddon))

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()

            assertEquals(SearchPhase.NoSearchAddons, vm.uiState.value.phase)
            assertTrue(harness.catalogApi.urls.isEmpty())
        }

    @Test
    fun SV13_parallelism_neverExceedsFour() =
        runTest(harness.testDispatcher) {
            val catalogs =
                (1..8).map { i ->
                    CatalogSpec(
                        type = "movie",
                        id = "id_$i",
                        name = "Catalog $i",
                        extras = listOf(ExtraSpec("search", false, emptyList())),
                    )
                }
            val addon = sampleSearchAddon("https://a.com", "A", catalogs)
            harness.addonRepository.setAddons(listOf(addon))

            val activeCalls = AtomicInteger(0)
            val maxConcurrent = AtomicInteger(0)

            harness.catalogApi.onGet = {
                val current = activeCalls.incrementAndGet()
                var max = maxConcurrent.get()
                while (current > max && !maxConcurrent.compareAndSet(max, current)) {
                    max = maxConcurrent.get()
                }
                delay(50)
                activeCalls.decrementAndGet()
                sampleSearchCatalogJson(listOf(sampleSearchMeta("1")))
            }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceTimeBy(500)
            advanceUntilIdle()

            assertTrue(maxConcurrent.get() in 1..4)
        }

    @Test
    fun SV14_rowIsCappedAtTheLimit() =
        runTest(harness.testDispatcher) {
            val items = (1..100).map { sampleSearchMeta("m_$it") }
            harness.catalogApi.onGet = { sampleSearchCatalogJson(items) }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()

            val rows = vm.uiState.value.rows
            assertEquals(1, rows.size)
            assertEquals(40, rows.first().items.size)
        }

    @Test
    fun SV15_familyMode_hidesAdultItems_withoutNetwork() =
        runTest(harness.testDispatcher) {
            val regular = sampleSearchMeta("reg", "Regular")
            val adult = sampleSearchMeta("adult", "Adult", genres = listOf("Adult"))
            harness.catalogApi.onGet = { sampleSearchCatalogJson(listOf(regular, adult)) }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()

            assertEquals(
                2,
                vm.uiState.value.rows
                    .first()
                    .items.size,
            )
            assertEquals(1, harness.catalogApi.urls.size)

            harness.contentPrefsRepository.familyModeFlow.value = true
            advanceUntilIdle()

            assertEquals(
                1,
                vm.uiState.value.rows
                    .first()
                    .items.size,
            )
            assertEquals(
                "reg",
                vm.uiState.value.rows
                    .first()
                    .items
                    .first()
                    .id,
            )
            assertEquals(1, harness.catalogApi.urls.size)

            harness.contentPrefsRepository.familyModeFlow.value = false
            advanceUntilIdle()

            assertEquals(
                2,
                vm.uiState.value.rows
                    .first()
                    .items.size,
            )
            assertEquals(1, harness.catalogApi.urls.size)
        }

    @Test
    fun SV16_clearQuery_returnsToIdle_andCancelsRequests() =
        runTest(harness.testDispatcher) {
            val deferred = CompletableDeferred<JsonElement>()
            harness.catalogApi.onGet = { deferred.await() }

            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            runCurrent()

            assertEquals(SearchPhase.Searching, vm.uiState.value.phase)

            vm.onEvent(SearchEvent.ClearQuery)
            advanceUntilIdle()

            assertEquals(SearchPhase.Idle, vm.uiState.value.phase)
            assertTrue(
                vm.uiState.value.rows
                    .isEmpty(),
            )
        }

    @Test
    fun SV17_resultOpened_savesTheQuery() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()

            vm.onEvent(SearchEvent.ResultOpened("movie", "1"))
            advanceUntilIdle()

            assertEquals(listOf("dune"), harness.searchHistoryRepository.savedQueries)
        }
}
