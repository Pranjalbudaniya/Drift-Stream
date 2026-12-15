package com.drift.stream.presentation.feature.detail

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.EpisodeRef
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.model.toLibrarySnapshot
import com.drift.stream.domain.model.toPreview
import com.drift.stream.domain.repository.MetaResult
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.domain.usecase.TimeLeft
import com.drift.stream.domain.usecase.WatchAction
import com.drift.stream.domain.usecase.timeLeftParts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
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
    fun `initial load moves from Loading to Content on success`() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("m1")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("movie", "m1")

            val state = viewModel.uiState.value
            assertTrue(state is DetailUiState.Content)
            val content = state as DetailUiState.Content
            assertEquals("Test Title", content.meta.name)
            assertEquals(MetaSource.FRESH, content.source)
        }

    @Test
    fun `failure shows Error and Retry reloads`() =
        runTest(testDispatcher) {
            harness.metaRepository.handler = { _, _, _ -> Outcome.Failure(AppError.Network) }

            val viewModel = harness.createViewModel("movie", "m1")

            val state = viewModel.uiState.value
            assertTrue(state is DetailUiState.Error)
            assertEquals(AppError.Network, (state as DetailUiState.Error).error)

            val meta = testDetailMeta("m1")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            viewModel.onEvent(DetailEvent.Retry)

            assertTrue(viewModel.uiState.value is DetailUiState.Content)
        }

    @Test
    fun `ToggleWatchlist calls repository with inverted watchlist state`() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("m1")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.libraryRepository.listStatusesFlow = flowOf(mapOf("m1" to ListStatus.PLAN_TO_WATCH))

            val viewModel = harness.createViewModel("movie", "m1")
            assertTrue((viewModel.uiState.value as DetailUiState.Content).inWatchlist)

            viewModel.onEvent(DetailEvent.ToggleWatchlist)

            assertEquals(
                listOf(meta.toPreview().toLibrarySnapshot() to null),
                harness.libraryRepository.setStatusCalls,
            )
        }

    @Test
    fun `SetListStatus applies a status and updates button label`() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("m1")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            val statusesFlow = MutableStateFlow<Map<String, ListStatus>>(emptyMap())
            harness.libraryRepository.listStatusesFlow = statusesFlow

            val viewModel = harness.createViewModel("movie", "m1")
            val initial = viewModel.uiState.value as DetailUiState.Content
            assertEquals(null, initial.listStatus)
            assertFalse(initial.inWatchlist)

            viewModel.onEvent(DetailEvent.SetListStatus(ListStatus.WATCHING))

            assertEquals(
                listOf(meta.toPreview().toLibrarySnapshot() to ListStatus.WATCHING),
                harness.libraryRepository.setStatusCalls,
            )

            statusesFlow.value = mapOf("m1" to ListStatus.WATCHING)
            val updated = viewModel.uiState.value as DetailUiState.Content
            assertEquals(ListStatus.WATCHING, updated.listStatus)
            assertTrue(updated.inWatchlist)
        }

    @Test
    fun `SelectSeason changes the shown season`() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("s1e1", "Ep 1", "2020-01-01", season = 1, episode = 1, null, null),
                    Video("s2e1", "Ep 2", "2020-01-01", season = 2, episode = 1, null, null),
                )
            val meta = testDetailMeta("s1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("series", "s1")
            var content = viewModel.uiState.value as DetailUiState.Content
            assertEquals(1, content.selectedSeason)

            viewModel.onEvent(DetailEvent.SelectSeason(2))
            content = viewModel.uiState.value as DetailUiState.Content
            assertEquals(2, content.selectedSeason)
        }

    @Test
    fun `an invalid trailer id never emits an open-url effect`() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("m1", trailers = listOf("invalid!id"))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("movie", "m1")
            val content = viewModel.uiState.value as DetailUiState.Content
            assertEquals(null, content.trailerUrl)

            val effects = mutableListOf<DetailEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(DetailEvent.OpenTrailer)

            assertTrue(effects.isEmpty())
            job.cancel()
        }

    @Test
    fun `unreleased episode emits message instead of opening sheet`() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("s1e1", "Ep 1", "2099-01-01", season = 1, episode = 1, null, null),
                )
            val meta = testDetailMeta("s1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("series", "s1")

            val effects = mutableListOf<DetailEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            viewModel.onEvent(DetailEvent.PlayEpisode("s1e1"))

            assertEquals(1, effects.size)
            assertTrue(effects.first() is DetailEffect.ShowMessage)
            assertEquals("Not released yet", (effects.first() as DetailEffect.ShowMessage).message)

            val content = viewModel.uiState.value as DetailUiState.Content
            assertFalse(content.showStreamsSheet)
            job.cancel()
        }

    @Test
    fun `ToggleWatched calls setWatched on progressRepository`() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("s1e1", "Ep 1", "2020-01-01", season = 1, episode = 1, null, null),
                )
            val meta = testDetailMeta("s1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(mapOf("s1e1" to EpisodeProgress("s1e1", 0L, 0L, watched = false, updatedAt = 1000L)))
            }

            val viewModel = harness.createViewModel("series", "s1")

            viewModel.onEvent(DetailEvent.ToggleWatched("s1e1"))

            assertEquals(
                listOf(
                    FakeDetailProgressRepository.SetWatchedCall(
                        meta = meta.toPreview(),
                        episode = EpisodeRef(videoId = "s1e1", type = "series", season = 1, episode = 1),
                        watched = true,
                    ),
                ),
                harness.progressRepository.setWatchedCalls,
            )
        }

    @Test
    fun `OpenWatchOptions lists the actions in state`() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("s1e1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null),
                    Video("s1e2", "Ep 2", "1960-01-01", season = 1, episode = 2, null, null),
                )
            val meta = testDetailMeta("s1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("series", "s1")
            viewModel.onEvent(DetailEvent.OpenWatchOptions)

            val content = viewModel.uiState.value as DetailUiState.Content
            assertTrue(content.showWatchOptionsSheet)
            assertFalse(content.watchActions.isEmpty())
            assertTrue(content.watchActions.any { it is WatchAction.ToggleWatchlist })
            assertTrue(content.watchActions.any { it is WatchAction.SetSeasonWatched })
        }

    @Test
    fun `a multi-episode unwatch needs confirmation and CancelPending changes nothing`() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("s1e1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null),
                    Video("s1e2", "Ep 2", "1960-01-01", season = 1, episode = 2, null, null),
                )
            val meta = testDetailMeta("s1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("series", "s1")
            val action = WatchAction.SetAllWatched(watched = false, count = 2)

            viewModel.onEvent(DetailEvent.ApplyWatchAction(action))

            var content = viewModel.uiState.value as DetailUiState.Content
            assertEquals(action, content.pendingConfirmationAction)
            assertTrue(harness.progressRepository.setWatchedManyCalls.isEmpty())

            viewModel.onEvent(DetailEvent.CancelPending)

            content = viewModel.uiState.value as DetailUiState.Content
            assertEquals(null, content.pendingConfirmationAction)
            assertTrue(harness.progressRepository.setWatchedManyCalls.isEmpty())
        }

    @Test
    fun `a multi-episode unwatch confirmed runs and snackbar carries count`() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("s1e1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null),
                    Video("s1e2", "Ep 2", "1960-01-01", season = 1, episode = 2, null, null),
                    Video("s1e3", "Ep 3", "1960-01-01", season = 1, episode = 3, null, null),
                )
            val meta = testDetailMeta("s1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("series", "s1")
            val effects = mutableListOf<DetailEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            val action = WatchAction.SetSeasonWatched(season = 1, watched = false, count = 3)
            viewModel.onEvent(DetailEvent.ApplyWatchAction(action))
            viewModel.onEvent(DetailEvent.ConfirmPending)

            assertEquals(1, harness.progressRepository.setWatchedManyCalls.size)
            assertFalse(
                harness.progressRepository.setWatchedManyCalls
                    .single()
                    .watched,
            )
            assertEquals(1, effects.size)
            assertEquals("Marked 3 episodes as unwatched", (effects.first() as DetailEffect.ShowMessage).message)

            job.cancel()
        }

    @Test
    fun `a single-item action runs without confirmation`() =
        runTest(testDispatcher) {
            val meta = testDetailMeta("m1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("movie", "m1")
            val effects = mutableListOf<DetailEffect>()
            val job = launch { viewModel.effects.toList(effects) }

            val action = WatchAction.SetMovieWatched(watched = true)
            viewModel.onEvent(DetailEvent.ApplyWatchAction(action))

            val content = viewModel.uiState.value as DetailUiState.Content
            assertEquals(null, content.pendingConfirmationAction)
            assertEquals(1, harness.progressRepository.setWatchedCalls.size)
            assertEquals(
                meta.toPreview(),
                harness.progressRepository.setWatchedCalls
                    .single()
                    .meta,
            )
            assertTrue(
                harness.progressRepository.setWatchedCalls
                    .single()
                    .watched,
            )
            assertEquals(1, effects.size)
            assertEquals("Marked as watched", (effects.first() as DetailEffect.ShowMessage).message)

            job.cancel()
        }

    @Test
    fun DV1_progressFlowNotEmitted_stateNotReady_thenPlayAfterEmission_neverPlayThenResume() =
        runTest(testDispatcher) {
            val progressFlow = MutableSharedFlow<Map<String, EpisodeProgress>>()
            harness.progressRepository.progressFlowProvider = { progressFlow }
            val meta = testDetailMeta("m1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("movie", "m1")

            val initialContent = viewModel.uiState.value as DetailUiState.Content
            assertEquals(PrimaryPlayState.NotReady, initialContent.primaryPlay)

            progressFlow.emit(emptyMap())

            val afterEmission = viewModel.uiState.value as DetailUiState.Content
            val ready = afterEmission.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, ready.intent)
            assertEquals("m1", ready.targetVideoId)
            assertTrue(ready.isEnabled)
        }

    @Test
    fun DV2_movieWithResumableRow_resumeWithFractionAndTimeLeft() =
        runTest(testDispatcher) {
            val position = 15_000L
            val duration = 60_000L
            harness.progressRepository.progressFlowProvider = {
                flowOf(mapOf("m1" to EpisodeProgress("m1", position, duration, watched = false, updatedAt = 1000L)))
            }
            val meta = testDetailMeta("m1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("movie", "m1")

            val content = viewModel.uiState.value as DetailUiState.Content
            val ready = content.primaryPlay as PrimaryPlayState.Ready
            val resume = ready.intent as PlayIntent.Resume
            assertEquals("m1", resume.videoId)
            assertEquals(position, resume.positionMs)
            assertEquals(duration, resume.durationMs)
            val fraction = (resume.positionMs.toFloat() / resume.durationMs.toFloat()).coerceIn(0f, 1f)
            assertEquals(0.25f, fraction, 0.001f)
            assertEquals(TimeLeft(0, 1), timeLeftParts(resume.positionMs, resume.durationMs))
        }

    @Test
    fun DV3_seriesS1E4InProgress_resumeS1E4() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("e1", "Ep 1", "2020-01-01", 1, 1, null, null),
                    Video("e2", "Ep 2", "2020-01-01", 1, 2, null, null),
                    Video("e3", "Ep 3", "2020-01-01", 1, 3, null, null),
                    Video("e4", "Ep 4", "2020-01-01", 1, 4, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "e4" to
                            EpisodeProgress(
                                "e4",
                                positionMs = 15_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "series1")

            val content = viewModel.uiState.value as DetailUiState.Content
            val ready = content.primaryPlay as PrimaryPlayState.Ready
            val resume = ready.intent as PlayIntent.Resume
            assertEquals("e4", resume.videoId)
            assertEquals(1, resume.season)
            assertEquals(4, resume.episode)
            assertEquals("e4", content.activeVideoId)
        }

    @Test
    fun DV4_seriesS1E4Watched_nextS1E5() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("e4", "Ep 4", "2020-01-01", 1, 4, null, null),
                    Video("e5", "Ep 5", "2020-01-01", 1, 5, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "e4" to
                            EpisodeProgress(
                                "e4",
                                positionMs = 45_000L,
                                durationMs = 50_000L,
                                watched = true,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "series1", clock = { 1_700_000_000_000L })

            val content = viewModel.uiState.value as DetailUiState.Content
            val ready = content.primaryPlay as PrimaryPlayState.Ready
            val next = ready.intent as PlayIntent.Next
            assertEquals("e5", next.videoId)
            assertEquals(1, next.season)
            assertEquals(5, next.episode)
            assertEquals("e5", content.activeVideoId)
        }

    @Test
    fun DV5_userSelectsAnotherSeasonTab_primaryStateUnchanged() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("s1e4", "Ep 4", "2020-01-01", 1, 4, null, null),
                    Video("s2e1", "Ep 1", "2020-01-01", 2, 1, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "s1e4" to
                            EpisodeProgress(
                                "s1e4",
                                positionMs = 15_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "series1")

            val initialContent = viewModel.uiState.value as DetailUiState.Content
            val initialPlay = initialContent.primaryPlay

            viewModel.onEvent(DetailEvent.SelectSeason(2))

            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertEquals(2, updatedContent.selectedSeason)
            assertEquals(initialPlay, updatedContent.primaryPlay)
        }

    @Test
    fun DV6_progressFlowEmitsNewRowWhileDetailOpen_stateUpdatesWithoutReopening() =
        runTest(testDispatcher) {
            val progressFlow = MutableStateFlow<Map<String, EpisodeProgress>>(emptyMap())
            harness.progressRepository.progressFlowProvider = { progressFlow }
            val videos =
                listOf(
                    Video("e1", "Ep 1", "2020-01-01", 1, 1, null, null),
                    Video("e2", "Ep 2", "2020-01-01", 1, 2, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            val viewModel = harness.createViewModel("series", "series1")

            val initialContent = viewModel.uiState.value as DetailUiState.Content
            val initialReady = initialContent.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, initialReady.intent)

            progressFlow.value =
                mapOf(
                    "e1" to
                        EpisodeProgress(
                            "e1",
                            positionMs = 20_000L,
                            durationMs = 60_000L,
                            watched = false,
                            updatedAt = 2000L,
                        ),
                )

            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            val updatedReady = updatedContent.primaryPlay as PrimaryPlayState.Ready
            val resume = updatedReady.intent as PlayIntent.Resume
            assertEquals("e1", resume.videoId)
        }

    @Test
    fun DV7_tapOnResume_movieAndEpisode_opensStreamsSheetWithTargetVideoId() =
        runTest(testDispatcher) {
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "m1" to
                            EpisodeProgress(
                                "m1",
                                positionMs = 15_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }
            val movieMeta = testDetailMeta("m1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(movieMeta, MetaSource.FRESH)) }

            val movieVm = harness.createViewModel("movie", "m1")
            movieVm.onEvent(DetailEvent.PlayMain)

            val movieContent = movieVm.uiState.value as DetailUiState.Content
            assertTrue(movieContent.showStreamsSheet)
            assertEquals("m1", movieContent.streamsSheetVideoId)

            val episodeVideos = listOf(Video("e4", "Ep 4", "2020-01-01", 1, 4, null, null))
            val seriesMeta = testDetailMeta("series1", type = "series", videos = episodeVideos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(seriesMeta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "e4" to
                            EpisodeProgress(
                                "e4",
                                positionMs = 15_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val seriesVm = harness.createViewModel("series", "series1")
            seriesVm.onEvent(DetailEvent.PlayMain)

            val seriesContent = seriesVm.uiState.value as DetailUiState.Content
            assertTrue(seriesContent.showStreamsSheet)
            assertEquals("e4", seriesContent.streamsSheetVideoId)
        }

    @Test
    fun DV8_tapOnNext_opensStreamsSheetWithNextEpisodeVideoId() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("e4", "Ep 4", "2020-01-01", 1, 4, null, null),
                    Video("e5", "Ep 5", "2020-01-01", 1, 5, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "e4" to
                            EpisodeProgress(
                                "e4",
                                positionMs = 45_000L,
                                durationMs = 50_000L,
                                watched = true,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "series1", clock = { 1_700_000_000_000L })
            viewModel.onEvent(DetailEvent.PlayMain)

            val content = viewModel.uiState.value as DetailUiState.Content
            assertTrue(content.showStreamsSheet)
            assertEquals("e5", content.streamsSheetVideoId)
        }

    @Test
    fun DV9_clock_fakeClockChangesReleasedEpisodeResult() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("e1", "Ep 1", "2020-01-01", 1, 1, null, null),
                    Video("e2", "Ep 2", "2025-06-01", 1, 2, null, null),
                )
            val meta = testDetailMeta("series1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "e1" to
                            EpisodeProgress(
                                "e1",
                                positionMs = 50_000L,
                                durationMs = 50_000L,
                                watched = true,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val pastVm = harness.createViewModel("series", "series1", clock = { 1_704_067_200_000L })
            val pastContent = pastVm.uiState.value as DetailUiState.Content
            val pastReady = pastContent.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Start, pastReady.intent)

            val futureVm = harness.createViewModel("series", "series1", clock = { 1_767_225_600_000L })
            val futureContent = futureVm.uiState.value as DetailUiState.Content
            val futureReady = futureContent.primaryPlay as PrimaryPlayState.Ready
            assertEquals(PlayIntent.Next("e2", 1, 2), futureReady.intent)
        }
}
