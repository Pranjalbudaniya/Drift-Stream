package com.drift.stream.presentation.discover

import com.drift.stream.data.remote.addon.AddonRemoteDataSource
import com.drift.stream.data.remote.addon.DiscoverPageLoader
import com.drift.stream.domain.model.CatalogSpec
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.toLibrarySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverViewModelWatchlistTest {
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

    private val standardAddon =
        sampleDiscoverAddon(
            transportUrl = "https://addon.com/manifest.json",
            name = "Addon",
            catalogs = listOf(CatalogSpec(type = "movie", id = "top", name = "Popular", extras = emptyList())),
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
    fun DW1_toggleWatchlist_addsPlanToWatch() =
        runTest(testDispatcher) {
            val item = sampleDiscoverMeta("m10", name = "Arrival")
            catalogApi.onGet = { sampleCatalogJson(listOf(item)) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(
                listOf(item.toLibrarySnapshot() to ListStatus.PLAN_TO_WATCH),
                libraryRepository.setStatusCalls,
            )
            assertTrue(item.id in vm.uiState.value.watchlistIds)
            assertEquals(ListStatus.PLAN_TO_WATCH, vm.uiState.value.listStatuses[item.id])
        }

    @Test
    fun DW2_toggleWatchlist_onWatchingTitle_asksConfirmAndCancelChangesNothing() =
        runTest(testDispatcher) {
            val item = sampleDiscoverMeta("m11", name = "Dark")
            catalogApi.onGet = { sampleCatalogJson(listOf(item)) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            libraryRepository.listStatusesFlow.value = mapOf(item.id to ListStatus.WATCHING)
            advanceUntilIdle()

            vm.onEvent(DiscoverEvent.ToggleWatchlist(item))
            advanceUntilIdle()

            assertEquals(item to ListStatus.WATCHING, vm.uiState.value.confirmRemoveItem)
            assertTrue(libraryRepository.setStatusCalls.isEmpty())

            vm.onEvent(DiscoverEvent.DismissRemoveDialog)
            advanceUntilIdle()

            assertNull(vm.uiState.value.confirmRemoveItem)
            assertTrue(libraryRepository.setStatusCalls.isEmpty())

            vm.onEvent(DiscoverEvent.ToggleWatchlist(item))
            advanceUntilIdle()
            vm.onEvent(DiscoverEvent.ConfirmRemoveWatchlist(item))
            advanceUntilIdle()

            assertNull(vm.uiState.value.confirmRemoveItem)
            assertEquals(listOf(item.toLibrarySnapshot() to null), libraryRepository.setStatusCalls)
        }

    @Test
    fun DW3_marks_reachDiscoverState() =
        runTest(testDispatcher) {
            val items =
                listOf(
                    sampleDiscoverMeta("c1"),
                    sampleDiscoverMeta("w1"),
                    sampleDiscoverMeta("mv1"),
                    sampleDiscoverMeta("p1"),
                )
            catalogApi.onGet = { sampleCatalogJson(items) }
            addonRepository.setAddons(listOf(standardAddon))

            val vm = createViewModel()
            advanceUntilIdle()

            libraryRepository.listStatusesFlow.value =
                mapOf(
                    "c1" to ListStatus.COMPLETED,
                    "w1" to ListStatus.WATCHING,
                    "p1" to ListStatus.PLAN_TO_WATCH,
                )
            progressRepository.watchedMovieIdsFlow.value = setOf("mv1", "w1")
            advanceUntilIdle()

            val marks = vm.uiState.value.posterMarks
            assertEquals(PosterMark.WATCHED, marks["c1"])
            assertEquals(PosterMark.WATCHED, marks["mv1"])
            assertEquals(PosterMark.WATCHED, marks["w1"])
            assertNull(marks["p1"])
        }
}
