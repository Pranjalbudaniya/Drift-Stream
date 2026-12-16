package com.drift.stream.presentation.streams

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.PlaybackCapabilities
import com.drift.stream.domain.model.StreamKind
import com.drift.stream.domain.model.StreamMatch
import com.drift.stream.domain.model.StreamSource
import com.drift.stream.domain.repository.AddonFailure
import com.drift.stream.domain.repository.StreamsState
import com.drift.stream.resources.Res
import com.drift.stream.resources.streams_filename_copied
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StreamsViewModelTest {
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
    fun loadingState_updatesProgressively() =
        runTest {
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isLoading)
            assertEquals(defaultTestRequest, viewModel.uiState.value.request)

            val s1 = createTestParsedStream("s1", resolution = 1080)
            streamFlow.emit(
                StreamsState(items = listOf(s1), answered = 1, total = 2, failures = emptyList(), done = false),
            )
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.answered)
            assertEquals(2, viewModel.uiState.value.total)
            assertEquals(1, viewModel.uiState.value.allStreams.size)
            assertFalse(viewModel.uiState.value.isDone)

            streamFlow.emit(
                StreamsState(items = listOf(s1), answered = 2, total = 2, failures = emptyList(), done = true),
            )
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isDone)
            assertFalse(viewModel.uiState.value.isLoading)
        }

    @Test
    fun filterSelection_andResetOnNewRequest() =
        runTest {
            val s1 = createTestParsedStream("s1", resolution = 2160)
            val s2 = createTestParsedStream("s2", resolution = 1080)
            val streamFlow = MutableStateFlow(StreamsState(listOf(s1, s2), 1, 1, emptyList(), true))
            harness.streamRepository.handler = { streamFlow }

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertEquals(listOf(2160, 1080), viewModel.uiState.value.availableResolutions)
            assertEquals(2, viewModel.uiState.value.filteredStreams.size)

            viewModel.onEvent(StreamsEvent.SelectResolution(2160))
            advanceUntilIdle()

            assertEquals(2160, viewModel.uiState.value.selectedResolution)
            assertEquals(1, viewModel.uiState.value.filteredStreams.size)
            assertEquals(
                "s1",
                viewModel.uiState.value.filteredStreams
                    .first()
                    .key,
            )

            val newRequest = defaultTestRequest.copy(videoId = "tt999999")
            viewModel.onEvent(StreamsEvent.SetRequest(newRequest))
            advanceUntilIdle()

            assertEquals(2160, viewModel.uiState.value.selectedResolution)
        }

    @Test
    fun addonFilter_hiddenWithOneAddon_shownWithTwoAddons() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value = listOf(createTestStreamAddon("a1", "Torrentio"))
            harness.stubSingleEmission(StreamsState(emptyList(), 1, 1, emptyList(), true))

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.showAddonFilter)

            harness.addonRepository.activeAddonsFlow.value =
                listOf(
                    createTestStreamAddon("a1", "Torrentio"),
                    createTestStreamAddon("a2", "MediaFusion"),
                )
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.showAddonFilter)
            assertEquals(2, viewModel.uiState.value.availableAddons.size)
        }

    @Test
    fun duplicateAddonNames_receiveSuffixes() =
        runTest {
            harness.addonRepository.activeAddonsFlow.value =
                listOf(
                    createTestStreamAddon("a1", "Torrentio", "https://a1.com/manifest.json"),
                    createTestStreamAddon("a2", "Torrentio", "https://a2.com/manifest.json"),
                    createTestStreamAddon("a3", "Torrentio", "https://a3.com/manifest.json"),
                )
            harness.stubSingleEmission(StreamsState(emptyList(), 3, 3, emptyList(), true))

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            val names =
                viewModel.uiState.value.availableAddons
                    .map { it.displayName }
            assertEquals(listOf("Torrentio", "Torrentio (2)", "Torrentio (3)"), names)
        }

    @Test
    fun addonFilter_resetsWhenAddonDisappears() =
        runTest {
            val a1 = createTestStreamAddon("a1", "Torrentio", "https://a1.com/manifest.json")
            val a2 = createTestStreamAddon("a2", "MediaFusion", "https://a2.com/manifest.json")
            harness.addonRepository.activeAddonsFlow.value = listOf(a1, a2)

            val s1 = createTestParsedStream("s1", addonKeys = listOf(a1.transportUrl))
            val s2 = createTestParsedStream("s2", addonKeys = listOf(a2.transportUrl))
            harness.stubSingleEmission(StreamsState(listOf(s1, s2), 2, 2, emptyList(), true))

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            viewModel.onEvent(StreamsEvent.SelectAddon(a2.transportUrl))
            advanceUntilIdle()
            assertEquals(a2.transportUrl, viewModel.uiState.value.selectedAddon)
            assertEquals(1, viewModel.uiState.value.filteredStreams.size)

            harness.addonRepository.activeAddonsFlow.value = listOf(a1)
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.selectedAddon)
            assertFalse(viewModel.uiState.value.showAddonFilter)
        }

    @Test
    fun clearFilters_resetsBothResolutionAndAddonFilters() =
        runTest {
            val a1 = createTestStreamAddon("a1", "Torrentio", "https://a1.com/manifest.json")
            val a2 = createTestStreamAddon("a2", "MediaFusion", "https://a2.com/manifest.json")
            harness.addonRepository.activeAddonsFlow.value = listOf(a1, a2)

            val s1 = createTestParsedStream("s1", resolution = 1080, addonKeys = listOf(a1.transportUrl))
            val s2 = createTestParsedStream("s2", resolution = 2160, addonKeys = listOf(a2.transportUrl))
            harness.stubSingleEmission(StreamsState(listOf(s1, s2), 2, 2, emptyList(), true))

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            viewModel.onEvent(StreamsEvent.SelectResolution(1080))
            viewModel.onEvent(StreamsEvent.SelectAddon(a1.transportUrl))
            advanceUntilIdle()

            assertEquals(1080, viewModel.uiState.value.selectedResolution)
            assertEquals(a1.transportUrl, viewModel.uiState.value.selectedAddon)

            viewModel.onEvent(StreamsEvent.ClearFilters)
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.selectedResolution)
            assertNull(viewModel.uiState.value.selectedAddon)
            assertEquals(2, viewModel.uiState.value.filteredStreams.size)
        }

    @Test
    fun showDetails_populatesDetailsStream_andDismissClearsIt() =
        runTest {
            val stream = createTestParsedStream("s1", fileName = "test.mkv")
            val viewModel = harness.createViewModel()

            viewModel.onEvent(StreamsEvent.ShowDetails(stream))
            advanceUntilIdle()
            assertEquals(stream, viewModel.uiState.value.detailsStream)

            viewModel.onEvent(StreamsEvent.DismissDetails)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.detailsStream)
        }

    @Test
    fun copyFileName_emitsCopyEffectAndSnackbar() =
        runTest {
            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.CopyFileName("Movie.2024.1080p.mkv"))
            advanceUntilIdle()

            assertEquals(2, effects.size)
            assertEquals(StreamsEffect.CopyText("Movie.2024.1080p.mkv"), effects[0])
            assertEquals(StreamsEffect.ShowMessage(Res.string.streams_filename_copied), effects[1])

            job.cancel()
        }

    @Test
    fun playbackRequest_paramsReachMatcher_andPenalizesMismatch() =
        runTest {
            val seriesRequest =
                StreamsRequest(
                    type = "series",
                    metaId = "ttSeries",
                    videoId = "ttSeries:1:1",
                    title = "Test Series",
                    season = 1,
                    episode = 1,
                )
            val s1 = createTestParsedStream(key = "s1", resolution = 1080, fileName = "Test.Series.S01E01.1080p.mkv")
            val s2 = createTestParsedStream(key = "s2", resolution = 2160, fileName = "Test.Series.S01E02.2160p.mkv")
            harness.stubSingleEmission(StreamsState(listOf(s1, s2), 1, 1, emptyList(), true))

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(seriesRequest))
            advanceUntilIdle()

            val streams = viewModel.uiState.value.allStreams
            assertEquals(2, streams.size)
            assertEquals("s1", streams[0].key)
            assertEquals(StreamMatch.OK, streams[0].match)
            assertEquals("s2", streams[1].key)
            assertEquals(StreamMatch.WRONG_EPISODE, streams[1].match)
        }

    @Test
    fun quickPlay_playsOnceWhenDone_andNeverEarlyOrTwice() =
        runTest {
            harness.playerPrefsRepository.quickPlayFlow.value = true
            val s1 = createTestParsedStream("s1", kind = StreamKind.Direct, resolution = 1080)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            streamFlow.emit(StreamsState(listOf(s1), 1, 2, emptyList(), done = false))
            advanceUntilIdle()
            assertTrue(effects.isEmpty())

            streamFlow.emit(StreamsState(listOf(s1), 2, 2, emptyList(), done = true))
            advanceUntilIdle()
            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(defaultTestRequest, s1)), effects)

            streamFlow.emit(StreamsState(listOf(s1), 2, 2, emptyList(), done = true))
            advanceUntilIdle()
            assertEquals(1, effects.size)

            job.cancel()
        }

    @Test
    fun quickPlay_fallsBackToListWhenNothingPlayable() =
        runTest {
            harness.playerPrefsRepository.quickPlayFlow.value = true
            val torrentStream = createTestParsedStream("s1", kind = StreamKind.Torrent)
            harness.stubSingleEmission(StreamsState(listOf(torrentStream), 1, 1, emptyList(), done = true))

            val viewModel = harness.createViewModel(PlaybackCapabilities(supportsTorrent = false))
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertTrue(effects.isEmpty())
            assertTrue(viewModel.uiState.value.quickPlayHandled)
            assertEquals(1, viewModel.uiState.value.filteredStreams.size)

            job.cancel()
        }

    @Test
    fun SV_P1_directStreamWithoutHeaders_emitsPlayStreamEffect() =
        runTest {
            val directStream = createTestParsedStream("s1", kind = StreamKind.Direct)
            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            viewModel.onEvent(StreamsEvent.PlayStream(directStream))
            advanceUntilIdle()

            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(defaultTestRequest, directStream)), effects)
            job.cancel()
        }

    @Test
    fun SV_P2_directStreamWithHeaders_carriesHeadersInPlayStreamEffect() =
        runTest {
            val directWithHeadersStream =
                createTestParsedStream("s2", kind = StreamKind.Direct).let {
                    it.copy(
                        stream =
                            it.stream.copy(
                                source =
                                    StreamSource.Url(
                                        "https://example.com/video.mp4",
                                        mapOf("Referer" to "https://example.org"),
                                    ),
                            ),
                    )
                }
            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            viewModel.onEvent(StreamsEvent.PlayStream(directWithHeadersStream))
            advanceUntilIdle()

            val effect = effects.single() as StreamsEffect.PlayStream
            val source = effect.stream.stream.source as StreamSource.Url
            assertEquals(mapOf("Referer" to "https://example.org"), source.requestHeaders)
            job.cancel()
        }

    @Test
    fun SV_P3_torrentStreamWithSupportsTorrent_carriesSeasonAndEpisode() =
        runTest {
            val seriesRequest =
                StreamsRequest(
                    type = "series",
                    metaId = "tt999",
                    videoId = "tt999:2:5",
                    title = "Test Series",
                    season = 2,
                    episode = 5,
                )
            val torrentStream = createTestParsedStream("s3", kind = StreamKind.Torrent)
            val viewModel = harness.createViewModel(PlaybackCapabilities(supportsTorrent = true))
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(seriesRequest))
            viewModel.onEvent(StreamsEvent.PlayStream(torrentStream))
            advanceUntilIdle()

            val effect = effects.single() as StreamsEffect.PlayStream
            assertEquals(2, effect.request.season)
            assertEquals(5, effect.request.episode)
            assertEquals(StreamKind.Torrent, effect.stream.kind)
            job.cancel()
        }

    @Test
    fun SV_P6_quickPlay_picksStream_andEmitsSamePlayStreamEffect() =
        runTest {
            harness.playerPrefsRepository.quickPlayFlow.value = true
            val s1 = createTestParsedStream("s1", kind = StreamKind.Direct, resolution = 1080)
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            streamFlow.emit(StreamsState(listOf(s1), 2, 2, emptyList(), done = true))
            advanceUntilIdle()

            assertEquals(listOf<StreamsEffect>(StreamsEffect.PlayStream(defaultTestRequest, s1)), effects)
            job.cancel()
        }

    @Test
    fun menuActions_emitExpectedEffects() =
        runTest {
            val directStream =
                createTestParsedStream("s1", kind = StreamKind.Direct).let {
                    it.copy(stream = it.stream.copy(source = StreamSource.Url("https://direct.url/v.mp4", emptyMap())))
                }
            val externalStream =
                createTestParsedStream("s2", kind = StreamKind.ExternalLink).let {
                    it.copy(stream = it.stream.copy(source = StreamSource.External("https://ext.url/watch")))
                }
            val blankExternal =
                createTestParsedStream("s3", kind = StreamKind.ExternalLink).let {
                    it.copy(stream = it.stream.copy(source = StreamSource.External("   ")))
                }

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.CopyLink(directStream))
            advanceUntilIdle()
            assertEquals(listOf<StreamsEffect>(StreamsEffect.CopyText("https://direct.url/v.mp4")), effects)

            viewModel.onEvent(StreamsEvent.OpenLinkExternal(externalStream))
            advanceUntilIdle()
            assertEquals(2, effects.size)
            assertEquals(StreamsEffect.OpenExternalUrl("https://ext.url/watch"), effects.last())

            viewModel.onEvent(StreamsEvent.OpenLinkExternal(blankExternal))
            advanceUntilIdle()
            assertEquals(2, effects.size)

            job.cancel()
        }

    @Test
    fun retryFailed_mergesResultsWithExisting() =
        runTest {
            val s1 = createTestParsedStream("s1", resolution = 1080)
            val s2 = createTestParsedStream("s2", resolution = 2160)
            val initialFlow =
                MutableStateFlow(
                    StreamsState(
                        items = listOf(s1),
                        answered = 1,
                        total = 2,
                        failures = listOf(AddonFailure("Addon 2", AppError.Timeout, "https://addon2.stream/")),
                        done = true,
                    ),
                )
            val retryFlow =
                MutableStateFlow(
                    StreamsState(items = listOf(s2), answered = 1, total = 1, failures = emptyList(), done = true),
                )
            harness.streamRepository.stubFlows(initialFlow, retryFlow)

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.allStreams.size)
            assertEquals(1, viewModel.uiState.value.failures.size)

            viewModel.onEvent(StreamsEvent.RetryFailed)
            advanceUntilIdle()

            assertEquals(2, viewModel.uiState.value.allStreams.size)
            assertEquals(
                2160,
                viewModel.uiState.value.allStreams
                    .first()
                    .resolution,
            )
            assertTrue(
                viewModel.uiState.value.failures
                    .isEmpty(),
            )
            assertEquals(
                setOf("https://addon2.stream/"),
                harness.streamRepository.calls
                    .last()
                    .onlyAddons,
            )
            assertTrue(
                harness.streamRepository.calls
                    .last()
                    .forceRefresh,
            )
        }

    @Test
    fun dismiss_cancelsLoadingAndClearsState() =
        runTest {
            val streamFlow = MutableSharedFlow<StreamsState>()
            harness.streamRepository.stubFlows(streamFlow)

            val viewModel = harness.createViewModel()
            val effects = mutableListOf<StreamsEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()
            assertNotNull(viewModel.uiState.value.request)

            viewModel.onEvent(StreamsEvent.Dismiss)
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.request)
            assertFalse(viewModel.uiState.value.isLoading)
            assertTrue(effects.contains(StreamsEffect.DismissSheet))

            job.cancel()
        }

    @Test
    fun setRequest_reopeningSameRequest_discardsPreviousStateAndStartsFreshFlow() =
        runTest {
            val s1 = createTestParsedStream("s1", resolution = 1080)
            val streamFlow1 = MutableStateFlow(StreamsState(listOf(s1), 1, 1, emptyList(), true))
            val streamFlow2 = MutableStateFlow(StreamsState(emptyList(), 0, 1, emptyList(), false))
            harness.streamRepository.stubFlows(streamFlow1, streamFlow2)

            val viewModel = harness.createViewModel()
            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.allStreams.size)
            assertTrue(viewModel.uiState.value.isDone)

            viewModel.onEvent(StreamsEvent.SetRequest(defaultTestRequest))
            advanceUntilIdle()

            assertEquals(0, viewModel.uiState.value.allStreams.size)
            assertFalse(viewModel.uiState.value.isDone)
            assertTrue(viewModel.uiState.value.isLoading)
        }
}
