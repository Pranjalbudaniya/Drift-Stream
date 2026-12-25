package com.drift.stream.presentation.streams

import com.drift.stream.domain.model.DebridMark
import com.drift.stream.domain.model.StreamKind
import com.drift.stream.domain.model.StreamLanguages
import com.drift.stream.domain.model.StreamSort
import com.drift.stream.domain.model.StreamSource
import com.drift.stream.domain.model.TypeFilter
import com.drift.stream.domain.repository.StreamsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StreamsFilterViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var harness: StreamsViewModelTestHarness

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        harness = StreamsViewModelTestHarness(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        StreamFilterMemory.reset()
    }

    @Test
    fun filterChipsVisibility_dependsOnOptionCounts() =
        runTest {
            val a1 = createTestStreamAddon("a1", "Addon 1")
            val a2 = createTestStreamAddon("a2", "Addon 2")
            harness.addonRepository.activeAddonsFlow.value = listOf(a1, a2)

            val s1 =
                createTestParsedStream("s1", kind = StreamKind.Direct, resolution = 1080).copy(
                    languages = StreamLanguages(names = listOf("English")),
                    debrid = DebridMark("RD", cached = true),
                )
            val s2 =
                createTestParsedStream("s2", kind = StreamKind.Torrent, resolution = 720).copy(
                    languages = StreamLanguages(names = listOf("French")),
                )

            val streamFlow = MutableStateFlow(StreamsState(listOf(s1, s2), 1, 1, emptyList(), true))
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.showResolutionFilter)
            assertTrue(state.showAddonFilter)
            assertTrue(state.showLanguageFilter)
            assertTrue(state.showTypeFilter)
            assertTrue(state.showCachedFilter)
        }

    @Test
    fun inSessionFilters_surviveNewRequest_whileAddonFilterResets() =
        runTest {
            val s1 =
                createTestParsedStream("s1", kind = StreamKind.Direct, resolution = 1080).copy(
                    languages = StreamLanguages(names = listOf("French")),
                )
            val streamFlow1 = MutableStateFlow(StreamsState(listOf(s1), 1, 1, emptyList(), true))
            val streamFlow2 = MutableStateFlow(StreamsState(emptyList(), 0, 1, emptyList(), false))
            harness.streamRepository.stubFlows(streamFlow1, streamFlow2)

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            viewModel.onEvent(StreamsEvent.SelectResolution(1080))
            viewModel.onEvent(StreamsEvent.SelectLanguage("fr"))
            viewModel.onEvent(StreamsEvent.SelectType(TypeFilter.DIRECT))
            viewModel.onEvent(StreamsEvent.ToggleCached)
            viewModel.onEvent(StreamsEvent.SelectAddon("https://addon1.com/manifest.json"))
            advanceUntilIdle()

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest.copy(videoId = "tt999999")))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1080, state.selectedResolution)
            assertEquals("fr", state.selectedLanguage)
            assertEquals(TypeFilter.DIRECT, state.selectedType)
            assertTrue(state.cachedOnly)
            assertNull(state.selectedAddon)
        }

    @Test
    fun sort_writesToPrefs() =
        runTest {
            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SelectSort(StreamSort.QUALITY))
            advanceUntilIdle()

            assertEquals(listOf(StreamSort.QUALITY), harness.playerPrefsRepository.recordedSorts)
            assertEquals(StreamSort.QUALITY, viewModel.uiState.value.sort)
        }

    @Test
    fun clearFilters_resetsFiltersButKeepsSort() =
        runTest {
            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SelectSort(StreamSort.SEEDERS))
            viewModel.onEvent(StreamsEvent.SelectResolution(1080))
            viewModel.onEvent(StreamsEvent.SelectType(TypeFilter.TORRENT))
            viewModel.onEvent(StreamsEvent.ToggleCached)
            advanceUntilIdle()

            viewModel.onEvent(StreamsEvent.ClearFilters)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertNull(state.selectedResolution)
            assertNull(state.selectedLanguage)
            assertEquals(TypeFilter.ALL, state.selectedType)
            assertFalse(state.cachedOnly)
            assertNull(state.selectedAddon)
            assertEquals(StreamSort.SEEDERS, state.sort)

            assertNull(StreamFilterMemory.resolution)
            assertNull(StreamFilterMemory.language)
            assertEquals(TypeFilter.ALL, StreamFilterMemory.type)
            assertFalse(StreamFilterMemory.cachedOnly)
        }

    @Test
    fun quickPlay_ignoresOnScreenFiltersAndSort() =
        runTest {
            harness.playerPrefsRepository.quickPlayFlow.value = true
            val s1 =
                createTestParsedStream("s1", kind = StreamKind.Direct, resolution = 720).let {
                    it.copy(
                        stream = it.stream.copy(source = StreamSource.Url("https://example.com/s1.mp4", emptyMap())),
                    )
                }
            val s2 =
                createTestParsedStream("s2", kind = StreamKind.Direct, resolution = 1080).let {
                    it.copy(
                        stream = it.stream.copy(source = StreamSource.Url("https://example.com/s2.mp4", emptyMap())),
                    )
                }

            val streamFlow = MutableStateFlow(StreamsState(listOf(s1, s2), 1, 1, emptyList(), true))
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SelectResolution(720))
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            val play = effects.filterIsInstance<StreamsEffect.PlayStream>().firstOrNull()
            assertEquals(StreamsEffect.PlayStream(defaultTestRequest, s2), play)

            job.cancel()
        }

    @Test
    fun statusLineNumbers_reflectFilteredAndTotalCounts() =
        runTest {
            val s1 = createTestParsedStream("s1", kind = StreamKind.Direct, resolution = 1080)
            val s2 = createTestParsedStream("s2", kind = StreamKind.Direct, resolution = 1080)
            val s3 = createTestParsedStream("s3", kind = StreamKind.Direct, resolution = 720)

            val streamFlow = MutableStateFlow(StreamsState(listOf(s1, s2, s3), 1, 1, emptyList(), true))
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertEquals(3, viewModel.uiState.value.allStreams.size)
            assertEquals(3, viewModel.uiState.value.filteredStreams.size)

            viewModel.onEvent(StreamsEvent.SelectResolution(720))
            advanceUntilIdle()

            assertEquals(3, viewModel.uiState.value.allStreams.size)
            assertEquals(1, viewModel.uiState.value.filteredStreams.size)

            viewModel.onEvent(StreamsEvent.ClearFilters)
            advanceUntilIdle()

            assertEquals(3, viewModel.uiState.value.allStreams.size)
            assertEquals(3, viewModel.uiState.value.filteredStreams.size)
        }
}
