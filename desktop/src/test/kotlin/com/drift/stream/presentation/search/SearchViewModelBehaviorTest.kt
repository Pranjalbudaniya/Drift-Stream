package com.drift.stream.presentation.search

import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.PosterMark
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonElement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelBehaviorTest {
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
    fun SV18_history_isExposedNewestFirst() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            harness.searchHistoryRepository.historyFlow.value = listOf("c", "b", "a")
            advanceUntilIdle()

            assertEquals(listOf("c", "b", "a"), vm.uiState.value.history)
        }

    @Test
    fun SV19_removeAndClearHistory_callTheRepository() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.RemoveRecent("a"))
            advanceUntilIdle()
            assertEquals(listOf("a"), harness.searchHistoryRepository.removedQueries)

            vm.onEvent(SearchEvent.ClearHistory)
            advanceUntilIdle()
            assertEquals(1, harness.searchHistoryRepository.clearCount)
        }

    @Test
    fun SV20_useRecent_searchesImmediately_andMovesItToTop() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.UseRecent("dune"))
            advanceUntilIdle()

            assertEquals("dune", vm.uiState.value.rawQuery)
            assertEquals(1, harness.catalogApi.urls.size)
            assertTrue("search=dune" in harness.catalogApi.urls.single())
            assertEquals(listOf("dune"), harness.searchHistoryRepository.savedQueries)
        }

    @Test
    fun SV21_catalogSetChanges_rerunsTheCurrentSearch() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("dune"))
            advanceTimeBy(400)
            advanceUntilIdle()
            assertEquals(1, harness.catalogApi.urls.size)

            val secondAddon =
                sampleSearchAddon(
                    transportUrl = "https://addon2.com/manifest.json",
                    name = "Addon 2",
                    catalogs = listOf(harness.searchSeriesCatalog),
                )
            harness.addonRepository.setAddons(listOf(secondAddon))
            advanceUntilIdle()

            assertEquals(2, harness.catalogApi.urls.size)
            assertTrue(harness.catalogApi.urls.all { "search=dune" in it })
        }

    @Test
    fun SV22_requestsCarryOnlyTheNormalizedSearchExtra() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("  dune  part "))
            advanceTimeBy(400)
            advanceUntilIdle()

            assertEquals(1, harness.catalogApi.urls.size)
            assertEquals(
                "https://addon.com/catalog/movie/top/search=dune%20part.json",
                harness.catalogApi.urls.single(),
            )
        }

    @Test
    fun SV23_oneCjkCharacter_isSearched() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("鬼"))
            advanceTimeBy(400)
            advanceUntilIdle()

            assertEquals(1, harness.catalogApi.urls.size)
            assertTrue("search=" in harness.catalogApi.urls.single())
        }

    @Test
    fun SV24_isSearching_isTrueUntilEveryRowFinished_timeoutsIncluded() =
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

            assertTrue(vm.uiState.value.isSearching)

            cat1Deferred.complete(sampleSearchCatalogJson(listOf(sampleSearchMeta("1"))))
            advanceTimeBy(10)
            runCurrent()
            assertTrue(vm.uiState.value.isSearching)

            advanceTimeBy(8000)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isSearching)
            assertEquals(1, vm.uiState.value.failedCount)
        }

    @Test
    fun SV25_posterMarks_followLibraryAndWatchedMovies() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            harness.libraryRepository.listStatusesFlow.value = mapOf("a" to ListStatus.WATCHING)
            harness.progressRepository.watchedMovieIdsFlow.value = setOf("b")
            advanceUntilIdle()

            assertEquals(PosterMark.WATCHING, vm.uiState.value.posterMarks["a"])
            assertEquals(PosterMark.WATCHED, vm.uiState.value.posterMarks["b"])
        }

    @Test
    fun SV26_whitespaceOnlyQuery_isIdle() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("    "))
            advanceTimeBy(500)
            advanceUntilIdle()

            assertEquals(SearchPhase.Idle, vm.uiState.value.phase)
            assertTrue(harness.catalogApi.urls.isEmpty())
        }

    @Test
    fun SV27_unsearchableQuery_isNotSavedToHistory() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            vm.onEvent(SearchEvent.QueryChanged("a"))
            vm.onEvent(SearchEvent.Submit)
            advanceUntilIdle()

            assertEquals(SearchPhase.TooShort, vm.uiState.value.phase)
            assertTrue(harness.searchHistoryRepository.savedQueries.isEmpty())
        }

    @Test
    fun SW1_toggleWatchlist_addsPlanToWatch_andRemovesWhenPlanToWatch() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            val item = sampleSearchMeta("m1", "Dune")
            vm.onEvent(SearchEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(ListStatus.PLAN_TO_WATCH, harness.libraryRepository.listStatusesFlow.value["m1"])

            vm.onEvent(SearchEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertNull(harness.libraryRepository.listStatusesFlow.value["m1"])
        }

    @Test
    fun SW2_toggleWatchlistOnWatchingTitle_asksFirst_andCancelChangesNothing() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            val item = sampleSearchMeta("m1", "Dune")
            harness.libraryRepository.listStatusesFlow.value = mapOf("m1" to ListStatus.WATCHING)
            advanceUntilIdle()

            vm.onEvent(SearchEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(item to ListStatus.WATCHING, vm.uiState.value.confirmRemoveItem)
            assertEquals(ListStatus.WATCHING, harness.libraryRepository.listStatusesFlow.value["m1"])

            vm.onEvent(SearchEvent.DismissRemoveDialog)
            advanceUntilIdle()

            assertNull(vm.uiState.value.confirmRemoveItem)
            assertEquals(ListStatus.WATCHING, harness.libraryRepository.listStatusesFlow.value["m1"])

            vm.onEvent(SearchEvent.ToggleWatchlist(item))
            advanceUntilIdle()
            vm.onEvent(SearchEvent.ConfirmRemoveWatchlist(item))
            advanceUntilIdle()

            assertNull(vm.uiState.value.confirmRemoveItem)
            assertNull(harness.libraryRepository.listStatusesFlow.value["m1"])
        }

    @Test
    fun SW3_marksAndStatuses_reachSearchUiState() =
        runTest(harness.testDispatcher) {
            val vm = harness.createViewModel()
            advanceUntilIdle()

            harness.libraryRepository.listStatusesFlow.value =
                mapOf("m1" to ListStatus.PLAN_TO_WATCH, "m2" to ListStatus.COMPLETED)
            harness.progressRepository.watchedMovieIdsFlow.value = setOf("m3")
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(setOf("m1", "m2"), state.watchlistIds)
            assertEquals(ListStatus.COMPLETED, state.listStatuses["m2"])
            assertEquals(PosterMark.WATCHED, state.posterMarks["m3"])
        }
}
