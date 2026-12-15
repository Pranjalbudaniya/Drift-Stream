package com.drift.stream.presentation.feature.detail

import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.Outcome
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.repository.MetaResult
import com.drift.stream.domain.repository.MetaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelStreamsSheetTest {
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
    fun FR1_detailResumeTap_requestHasAutoResumeTrue() =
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
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.PlayMain)
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertTrue(updatedContent.showStreamsSheet)
            assertTrue(updatedContent.streamsSheetAutoResume)
            assertEquals("kitsu:1:1", updatedContent.streamsSheetVideoId)
            assertEquals("Test Title", updatedContent.streamsSheetTitle)
        }

    @Test
    fun FR2_detailStartAndNextTap_autoResumeFalse() =
        runTest(testDispatcher) {
            val metaMovie = testDetailMeta("m1", type = "movie")
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(metaMovie, MetaSource.FRESH)) }

            val startVm = harness.createViewModel("movie", "m1")
            val startContent = startVm.uiState.value as DetailUiState.Content
            assertTrue(startContent.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((startContent.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Start)

            startVm.onEvent(DetailEvent.PlayMain)
            val updatedStartContent = startVm.uiState.value as DetailUiState.Content
            assertFalse(updatedStartContent.streamsSheetAutoResume)

            val videos =
                listOf(
                    Video("tt1:1:1", "Ep 1", null, 1, 1, null, null),
                    Video("tt1:1:2", "Ep 2", null, 1, 2, null, null),
                )
            val metaSeries = testDetailMeta("tt1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(metaSeries, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "tt1:1:1" to
                            EpisodeProgress(
                                "tt1:1:1",
                                watched = true,
                                positionMs = 60_000L,
                                durationMs = 60_000L,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val nextVm = harness.createViewModel("series", "tt1")
            val nextContent = nextVm.uiState.value as DetailUiState.Content
            assertTrue(nextContent.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((nextContent.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Next)

            nextVm.onEvent(DetailEvent.PlayMain)
            val updatedNextContent = nextVm.uiState.value as DetailUiState.Content
            assertFalse(updatedNextContent.streamsSheetAutoResume)
        }

    @Test
    fun FR3_episodeRowTap_autoResumeFalse() =
        runTest(testDispatcher) {
            val videos =
                listOf(
                    Video("tt1:1:1", "Ep 1", null, 1, 1, null, null),
                    Video("tt1:1:2", "Ep 2", null, 1, 2, null, null),
                )
            val meta = testDetailMeta("tt1", type = "series", videos = videos)
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "tt1:1:1" to
                            EpisodeProgress(
                                "tt1:1:1",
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
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.PlayEpisode("tt1:1:2"))
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertTrue(updatedContent.showStreamsSheet)
            assertFalse(updatedContent.streamsSheetAutoResume)
            assertEquals("tt1:1:2", updatedContent.streamsSheetVideoId)
            assertEquals("Test Title - Ep 2", updatedContent.streamsSheetTitle)
        }

    @Test
    fun DL1_chooseSource_onResume_opensTheSheetWithAutoResumeFalse() =
        runTest(testDispatcher) {
            val v1 = Video("tt1:1:1", "S1 E1", "2020-01-01", 1, 1, null, null)
            val meta = testDetailMeta("tt1", type = "series", videos = listOf(v1))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "tt1:1:1" to
                            EpisodeProgress(
                                "tt1:1:1",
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
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.ChooseSource)
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertTrue(updatedContent.showStreamsSheet)
            assertFalse(updatedContent.streamsSheetAutoResume)
            assertEquals("tt1:1:1", updatedContent.streamsSheetVideoId)
        }

    @Test
    fun DL2_tapOnResume_stillUsesAutoResumeTrue() =
        runTest(testDispatcher) {
            val v1 = Video("tt1:1:1", "S1 E1", "2020-01-01", 1, 1, null, null)
            val meta = testDetailMeta("tt1", type = "series", videos = listOf(v1))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "tt1:1:1" to
                            EpisodeProgress(
                                "tt1:1:1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "tt1")
            viewModel.onEvent(DetailEvent.PlayMain)
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertTrue(updatedContent.showStreamsSheet)
            assertTrue(updatedContent.streamsSheetAutoResume)
            assertEquals("tt1:1:1", updatedContent.streamsSheetVideoId)
        }

    @Test
    fun DL3_chooseSource_onStartOrNext_doesNothing() =
        runTest(testDispatcher) {
            val v1 = Video("tt1:1:1", "S1 E1", null, 1, 1, null, null)
            val v2 = Video("tt1:1:2", "S1 E2", null, 1, 2, null, null)
            val meta = testDetailMeta("tt1", type = "series", videos = listOf(v1, v2))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }

            harness.progressRepository.progressFlowProvider = { flowOf(emptyMap()) }
            val vmStart = harness.createViewModel("series", "tt1")
            val contentStart = vmStart.uiState.value as DetailUiState.Content
            assertTrue((contentStart.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Start)
            vmStart.onEvent(DetailEvent.ChooseSource)
            assertFalse((vmStart.uiState.value as DetailUiState.Content).showStreamsSheet)

            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "tt1:1:1" to
                            EpisodeProgress(
                                "tt1:1:1",
                                positionMs = 60_000L,
                                durationMs = 60_000L,
                                watched = true,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }
            val vmNext = harness.createViewModel("series", "tt1")
            val contentNext = vmNext.uiState.value as DetailUiState.Content
            assertTrue((contentNext.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Next)
            vmNext.onEvent(DetailEvent.ChooseSource)
            assertFalse((vmNext.uiState.value as DetailUiState.Content).showStreamsSheet)
        }

    @Test
    fun DL4_chooseSource_whenNotReady_doesNothing() =
        runTest(testDispatcher) {
            harness.metaRepository.handler = { _, _, _ -> Outcome.Failure(AppError.Network) }
            val viewModel = harness.createViewModel("movie", "m1")
            assertTrue(viewModel.uiState.value is DetailUiState.Error)
            viewModel.onEvent(DetailEvent.ChooseSource)
            assertTrue(viewModel.uiState.value is DetailUiState.Error)
        }

    @Test
    fun DL5_chooseSource_movieWithDefaultVideoId_usesDefaultVideoId() =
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
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.ChooseSource)
            val updatedContent = viewModel.uiState.value as DetailUiState.Content
            assertTrue(updatedContent.showStreamsSheet)
            assertFalse(updatedContent.streamsSheetAutoResume)
            assertEquals("kitsu:1:1", updatedContent.streamsSheetVideoId)
        }

    @Test
    fun RD1_detailResumeTap_sheetRequestHasAutoResumeTrue() =
        runTest(testDispatcher) {
            val video = Video("m1:1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null)
            val meta = testDetailMeta("m1", type = "series", videos = listOf(video))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "m1:1" to
                            EpisodeProgress(
                                "m1:1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "m1")
            val content = viewModel.uiState.value as DetailUiState.Content
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.PlayMain)
            val stateAfter = viewModel.uiState.value as DetailUiState.Content
            assertTrue(stateAfter.showStreamsSheet)
            assertTrue(stateAfter.streamsSheetAutoResume)
            assertEquals("m1:1", stateAfter.streamsSheetVideoId)
        }

    @Test
    fun RD2_detailChooseSource_sheetRequestHasAutoResumeFalse() =
        runTest(testDispatcher) {
            val video = Video("m1:1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null)
            val meta = testDetailMeta("m1", type = "series", videos = listOf(video))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "m1:1" to
                            EpisodeProgress(
                                "m1:1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "m1")
            val content = viewModel.uiState.value as DetailUiState.Content
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.ChooseSource)
            val stateAfter = viewModel.uiState.value as DetailUiState.Content
            assertTrue(stateAfter.showStreamsSheet)
            assertFalse(stateAfter.streamsSheetAutoResume)
            assertEquals("m1:1", stateAfter.streamsSheetVideoId)
        }

    @Test
    fun RD3_episodeRowTap_sheetRequestHasAutoResumeFalse() =
        runTest(testDispatcher) {
            val v1 = Video("m1:1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null)
            val v2 = Video("m1:2", "Ep 2", "1960-01-01", season = 1, episode = 2, null, null)
            val meta = testDetailMeta("m1", type = "series", videos = listOf(v1, v2))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "m1:1" to
                            EpisodeProgress(
                                "m1:1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "m1")
            val content = viewModel.uiState.value as DetailUiState.Content
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.PlayEpisode("m1:2"))
            val stateAfter = viewModel.uiState.value as DetailUiState.Content
            assertTrue(stateAfter.showStreamsSheet)
            assertFalse(stateAfter.streamsSheetAutoResume)
            assertEquals("m1:2", stateAfter.streamsSheetVideoId)
        }

    @Test
    fun RD4_startAndNextTaps_sheetRequestHasAutoResumeFalse() =
        runTest(testDispatcher) {
            val v1 = Video("m1:1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null)
            val metaStart = testDetailMeta("m1", type = "series", videos = listOf(v1))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(metaStart, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = { flowOf(emptyMap()) }

            val vmStart = harness.createViewModel("series", "m1")
            val contentStart = vmStart.uiState.value as DetailUiState.Content
            assertTrue(contentStart.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((contentStart.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Start)

            vmStart.onEvent(DetailEvent.PlayMain)
            val stateStartAfter = vmStart.uiState.value as DetailUiState.Content
            assertTrue(stateStartAfter.showStreamsSheet)
            assertFalse(stateStartAfter.streamsSheetAutoResume)

            val v2 = Video("m1:2", "Ep 2", "1960-01-01", season = 1, episode = 2, null, null)
            val metaNext = testDetailMeta("m1", type = "series", videos = listOf(v1, v2))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(metaNext, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "m1:1" to
                            EpisodeProgress(
                                "m1:1",
                                positionMs = 60_000L,
                                durationMs = 60_000L,
                                watched = true,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val vmNext = harness.createViewModel("series", "m1")
            val contentNext = vmNext.uiState.value as DetailUiState.Content
            assertTrue(contentNext.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((contentNext.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Next)

            vmNext.onEvent(DetailEvent.PlayMain)
            val stateNextAfter = vmNext.uiState.value as DetailUiState.Content
            assertTrue(stateNextAfter.showStreamsSheet)
            assertFalse(stateNextAfter.streamsSheetAutoResume)
        }

    @Test
    fun RD5_tapThenChooseThenTap_noStickyFlag() =
        runTest(testDispatcher) {
            val video = Video("m1:1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null)
            val meta = testDetailMeta("m1", type = "series", videos = listOf(video))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "m1:1" to
                            EpisodeProgress(
                                "m1:1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "m1")

            viewModel.onEvent(DetailEvent.PlayMain)
            val s1 = viewModel.uiState.value as DetailUiState.Content
            assertTrue(s1.showStreamsSheet)
            assertTrue(s1.streamsSheetAutoResume)

            viewModel.onEvent(DetailEvent.DismissStreamsSheet)
            viewModel.onEvent(DetailEvent.ChooseSource)
            val s2 = viewModel.uiState.value as DetailUiState.Content
            assertTrue(s2.showStreamsSheet)
            assertFalse(s2.streamsSheetAutoResume)

            viewModel.onEvent(DetailEvent.DismissStreamsSheet)
            viewModel.onEvent(DetailEvent.PlayMain)
            val s3 = viewModel.uiState.value as DetailUiState.Content
            assertTrue(s3.showStreamsSheet)
            assertTrue(s3.streamsSheetAutoResume)
        }

    @Test
    fun RD6_dismiss_resetsTheFlag_andTheVideoId() =
        runTest(testDispatcher) {
            val video = Video("m1:1", "Ep 1", "1960-01-01", season = 1, episode = 1, null, null)
            val meta = testDetailMeta("m1", type = "series", videos = listOf(video))
            harness.metaRepository.handler = { _, _, _ -> Outcome.Success(MetaResult(meta, MetaSource.FRESH)) }
            harness.progressRepository.progressFlowProvider = {
                flowOf(
                    mapOf(
                        "m1:1" to
                            EpisodeProgress(
                                "m1:1",
                                positionMs = 20_000L,
                                durationMs = 60_000L,
                                watched = false,
                                updatedAt = 1000L,
                            ),
                    ),
                )
            }

            val viewModel = harness.createViewModel("series", "m1")
            viewModel.onEvent(DetailEvent.PlayMain)
            val sBefore = viewModel.uiState.value as DetailUiState.Content
            assertTrue(sBefore.showStreamsSheet)
            assertTrue(sBefore.streamsSheetAutoResume)
            assertEquals("m1:1", sBefore.streamsSheetVideoId)

            viewModel.onEvent(DetailEvent.DismissStreamsSheet)
            val sAfter = viewModel.uiState.value as DetailUiState.Content
            assertFalse(sAfter.showStreamsSheet)
            assertFalse(sAfter.streamsSheetAutoResume)
            assertNull(sAfter.streamsSheetVideoId)
        }

    @Test
    fun RD7_movieWithDefaultVideoId_resumeRequestUsesDefaultVideoId_andAutoResumeTrue() =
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
            assertTrue(content.primaryPlay is PrimaryPlayState.Ready)
            assertTrue((content.primaryPlay as PrimaryPlayState.Ready).intent is PlayIntent.Resume)

            viewModel.onEvent(DetailEvent.PlayMain)
            val stateAfter = viewModel.uiState.value as DetailUiState.Content
            assertTrue(stateAfter.showStreamsSheet)
            assertEquals("kitsu:1:1", stateAfter.streamsSheetVideoId)
            assertTrue(stateAfter.streamsSheetAutoResume)
        }
}
