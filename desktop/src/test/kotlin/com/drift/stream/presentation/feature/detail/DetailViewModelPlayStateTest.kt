package com.drift.stream.presentation.feature.detail

import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.repository.MetaResult
import com.drift.stream.domain.repository.MetaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelPlayStateTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var harness: DetailTestHarness

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        harness = DetailTestHarness()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun DX1_progressFlowEmitsNewRowWhileAlive_primaryPlayUpdatesWithoutRecreating() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("movie1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val progressFlow = MutableSharedFlow<Map<String, EpisodeProgress>>(replay = 1)
            harness.progressRepository.progressFlowProvider = { progressFlow }

            progressFlow.emit(emptyMap())
            val viewModel = harness.createViewModel("movie", "movie1")
            val initialContent = viewModel.uiState.value as DetailUiState.Content
            val initialReady = initialContent.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, initialReady.intent)

            progressFlow.emit(
                mapOf(
                    "movie1" to
                        EpisodeProgress(
                            "movie1",
                            positionMs = 20_000L,
                            durationMs = 60_000L,
                            watched = false,
                            updatedAt = 1000L,
                        ),
                ),
            )

            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            val updatedReady = updatedContent.primaryPlay as PrimaryPlayState.Ready
            assertEquals(
                PlayIntent.Resume("movie1", null, null, 20_000L, 60_000L),
                updatedReady.intent,
            )
        }

    @Test
    fun DX2_fakeClockBeforeAndAfterReleaseDate() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("e4", "Ep 4", "2020-01-01", 1, 4, null, null),
                    Video("e5", "Ep 5", "2025-06-01", 1, 5, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "e4" to
                            EpisodeProgress(
                                "e4",
                                positionMs = 50_000L,
                                durationMs = 50_000L,
                                watched = true,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val vmBefore = harness.createViewModel("series", "series1", clock = { 1_704_067_200_000L })
            val contentBefore = vmBefore.uiState.value as DetailUiState.Content
            val readyBefore = contentBefore.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, readyBefore.intent)

            val vmAfter = harness.createViewModel("series", "series1", clock = { 1_767_225_600_000L })
            val contentAfter = vmAfter.uiState.value as DetailUiState.Content
            val readyAfter = contentAfter.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Next("e5", 1, 5), readyAfter.intent)
        }

    @Test
    fun DX3_tapOnNextAndResumeMovieAndResumeEpisode_opensStreamsSheet() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("e1", "Ep 1", "2020-01-01", 1, 1, null, null),
                    Video("e2", "Ep 2", "2020-01-01", 1, 2, null, null),
                )
            verifySeriesNextOpensSheet(videos)
            verifyMovieResumeOpensSheet()
            verifyEpisodeResumeOpensSheet(videos)
        }

    private fun verifySeriesNextOpensSheet(videos: List<Video>) {
        val seriesMeta = testDetailMeta("series1", type = "series", videos = videos)
        harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(seriesMeta, MetaSource.FRESH)) }
        harness.progressRepository.progressFlowProvider = {
            flowOf(mapOf("e1" to EpisodeProgress("e1", 50_000L, 50_000L, watched = true, updatedAt = 1000L)))
        }
        val seriesVm = harness.createViewModel("series", "series1", clock = { 1_700_000_000_000L })
        seriesVm.onEvent(DetailEvent.PlayMain)
        val seriesContent = seriesVm.uiState.value as DetailUiState.Content
        assertTrue(seriesContent.showStreamsSheet)
        assertEquals("e2", seriesContent.streamsSheetVideoId)
    }

    private fun verifyMovieResumeOpensSheet() {
        val movieMeta = testDetailMeta("movie1", type = "movie")
        harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(movieMeta, MetaSource.FRESH)) }
        harness.progressRepository.progressFlowProvider = {
            flowOf(mapOf("movie1" to EpisodeProgress("movie1", 20_000L, 60_000L, watched = false, updatedAt = 1000L)))
        }
        val movieVm = harness.createViewModel("movie", "movie1", clock = { 1_700_000_000_000L })
        movieVm.onEvent(DetailEvent.PlayMain)
        val movieContent = movieVm.uiState.value as DetailUiState.Content
        assertTrue(movieContent.showStreamsSheet)
        assertEquals("movie1", movieContent.streamsSheetVideoId)
    }

    private fun verifyEpisodeResumeOpensSheet(videos: List<Video>) {
        val epMeta = testDetailMeta("series2", type = "series", videos = videos)
        harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(epMeta, MetaSource.FRESH)) }
        harness.progressRepository.progressFlowProvider = {
            flowOf(mapOf("e1" to EpisodeProgress("e1", 20_000L, 60_000L, watched = false, updatedAt = 1000L)))
        }
        val epVm = harness.createViewModel("series", "series2", clock = { 1_700_000_000_000L })
        epVm.onEvent(DetailEvent.PlayMain)
        val epContent = epVm.uiState.value as DetailUiState.Content
        assertTrue(epContent.showStreamsSheet)
        assertEquals("e1", epContent.streamsSheetVideoId)
    }

    @Test
    fun DX4_collectAllPrimaryPlayEmissions_notReadyThenReadyResume_neverReadyStart() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("movie1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val progressFlow = MutableSharedFlow<Map<String, EpisodeProgress>>(replay = 1)
            harness.progressRepository.progressFlowProvider = { progressFlow }

            val emissions = mutableListOf<PrimaryPlayState>()
            val viewModel = harness.createViewModel("movie", "movie1")
            backgroundScope.launch(testDispatcher) {
                viewModel.uiState.collect { state ->
                    if (state is DetailUiState.Content) {
                        emissions.add(state.primaryPlay)
                    }
                }
            }

            assertEquals(listOf(PrimaryPlayState.NotReady), emissions)

            progressFlow.emit(
                mapOf(
                    "movie1" to
                        EpisodeProgress(
                            "movie1",
                            positionMs = 20_000L,
                            durationMs = 60_000L,
                            watched = false,
                            updatedAt = 1000L,
                        ),
                ),
            )

            assertEquals(2, emissions.size)
            assertEquals(PrimaryPlayState.NotReady, emissions[0])
            assertTrue(emissions[1] is PrimaryPlayState.Ready)
            val ready = emissions[1] as PrimaryPlayState.Ready
            assertTrue(ready.intent is PlayIntent.Resume)
            assertTrue(emissions.none { it is PrimaryPlayState.Ready && it.intent is PlayIntent.Start })
        }

    @Test
    fun DX5_movieWithDefaultVideoIdDifferentFromId_resumeComputedFromProgressMetaId() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("movie1", type = "movie").copy(defaultVideoId = "customDefaultVideoId")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "movie1" to
                            EpisodeProgress(
                                "movie1",
                                positionMs = 25_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("movie", "movie1")
            val content = viewModel.uiState.value as DetailUiState.Content
            val ready = content.primaryPlay as PrimaryPlayState.Ready
            assertEquals(
                PlayIntent.Resume("movie1", null, null, 25_000L, 60_000L),
                ready.intent,
            )
        }

    @Test
    fun DG1_liveUpdate_startBecomesResume_whenTheProgressFlowEmits() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("movie1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val progressFlow = MutableSharedFlow<Map<String, EpisodeProgress>>(replay = 1)
            harness.progressRepository.progressFlowProvider = { progressFlow }

            progressFlow.emit(emptyMap())
            val viewModel = harness.createViewModel("movie", "movie1")
            val initialContent = viewModel.uiState.value as DetailUiState.Content
            val initialReady = initialContent.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, initialReady.intent)

            progressFlow.emit(
                mapOf(
                    "movie1" to
                        EpisodeProgress(
                            "movie1",
                            positionMs = 600_000L,
                            durationMs = 7_200_000L,
                            watched = false,
                            updatedAt = 1000L,
                        ),
                ),
            )

            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            val updatedReady = updatedContent.primaryPlay as PrimaryPlayState.Ready
            assertEquals(
                PlayIntent.Resume("movie1", null, null, 600_000L, 7_200_000L),
                updatedReady.intent,
            )
        }

    @Test
    fun DG2_clock_nextEpisodeAppearsWhenTheReleaseDatePasses() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("e4", "Ep 4", "2020-01-01T00:00:00.000Z", 1, 4, null, null),
                    Video("e5", "Ep 5", "2999-01-01T00:00:00.000Z", 1, 5, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val progressFlow = MutableSharedFlow<Map<String, EpisodeProgress>>(replay = 1)
            harness.progressRepository.progressFlowProvider = { progressFlow }

            val initialProgress =
                mapOf(
                    "e4" to
                        EpisodeProgress(
                            "e4",
                            positionMs = 50_000L,
                            durationMs = 50_000L,
                            watched = true,
                            updatedAt = 1000L,
                        ),
                )
            progressFlow.emit(initialProgress)

            var currentTime = 1_700_000_000_000L
            val viewModel = harness.createViewModel("series", "series1", clock = { currentTime })

            val contentBefore = viewModel.uiState.value as DetailUiState.Content
            val readyBefore = contentBefore.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, readyBefore.intent)

            currentTime = 33_000_000_000_000L
            progressFlow.emit(initialProgress)

            val contentAfter = viewModel.uiState.value as DetailUiState.Content
            val readyAfter = contentAfter.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Next("e5", 1, 5), readyAfter.intent)
        }

    @Test
    fun DG3_neverStartThenResume_forATitleWithProgress() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("movie1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val progressFlow = MutableSharedFlow<Map<String, EpisodeProgress>>(replay = 1)
            harness.progressRepository.progressFlowProvider = { progressFlow }

            val emissions = mutableListOf<PrimaryPlayState>()
            val viewModel = harness.createViewModel("movie", "movie1")
            backgroundScope.launch(testDispatcher) {
                viewModel.uiState.collect { state ->
                    if (state is DetailUiState.Content) {
                        emissions.add(state.primaryPlay)
                    }
                }
            }

            progressFlow.emit(
                mapOf(
                    "movie1" to
                        EpisodeProgress(
                            "movie1",
                            positionMs = 20_000L,
                            durationMs = 60_000L,
                            watched = false,
                            updatedAt = 1000L,
                        ),
                ),
            )

            assertEquals(2, emissions.size)
            assertEquals(PrimaryPlayState.NotReady, emissions[0])
            assertTrue(emissions[1] is PrimaryPlayState.Ready)
            val ready = emissions[1] as PrimaryPlayState.Ready
            assertTrue(ready.intent is PlayIntent.Resume)
            assertEquals(listOf(PrimaryPlayState.NotReady, ready), emissions)
        }

    @Test
    fun DG4_movieWithDefaultVideoId_resumeOpensStreamsWithDefaultVideoId() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("kitsu:1", type = "movie").copy(defaultVideoId = "kitsu:1:1")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "kitsu:1" to
                            EpisodeProgress(
                                "kitsu:1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("movie", "kitsu:1")
            val content = viewModel.uiState.value as DetailUiState.Content
            val ready = content.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Resume("kitsu:1", null, null, 20_000L, 60_000L), ready.intent)
            assertEquals("kitsu:1:1", content.activeVideoId)

            viewModel.onEvent(DetailEvent.PlayMain)
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertEquals("kitsu:1:1", updatedContent.streamsSheetVideoId)
        }

    @Test
    fun DG5_movieWithDefaultVideoId_startOpensStreamsWithDefaultVideoId() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("kitsu:1", type = "movie").copy(defaultVideoId = "kitsu:1:1")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("movie", "kitsu:1")
            val content = viewModel.uiState.value as DetailUiState.Content
            val ready = content.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, ready.intent)
            assertEquals("kitsu:1:1", content.activeVideoId)

            viewModel.onEvent(DetailEvent.PlayMain)
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertEquals("kitsu:1:1", updatedContent.streamsSheetVideoId)
        }

    @Test
    fun DG6_movieWithoutDefaultVideoId_resumeOpensStreamsWithMetaId() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("tt1", type = "movie").copy(defaultVideoId = null)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "tt1" to
                            EpisodeProgress(
                                "tt1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("movie", "tt1")
            viewModel.onEvent(DetailEvent.PlayMain)
            val content = viewModel.uiState.value as DetailUiState.Content
            assertEquals("tt1", content.streamsSheetVideoId)
        }

    @Test
    fun DG7_seriesResume_opensStreamsWithTheEpisodeId() =
        runTest(testDispatcher) {
            val videos = listOf(Video("tt1:1:4", "Ep 4", "2020-01-01", 1, 4, null, null))
            val meta = testDetailMeta("tt1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "tt1:1:4" to
                            EpisodeProgress(
                                "tt1:1:4",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "tt1")
            val content = viewModel.uiState.value as DetailUiState.Content
            assertEquals("tt1:1:4", content.activeVideoId)

            viewModel.onEvent(DetailEvent.PlayMain)
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertEquals("tt1:1:4", updatedContent.streamsSheetVideoId)
        }
}
