package com.drift.stream.presentation.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.domain.usecase.WatchAction
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.navigation.FocusRingVisible
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.trackInputModality
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.awt.Color
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FIXED_NOW_MS = 1_700_000_000_000L

private fun testImageLoader(): ImageLoader =
    ImageLoader
        .Builder(PlatformContext.INSTANCE)
        .components {
            add(
                Fetcher.Factory<Uri> { _, _, _ ->
                    Fetcher {
                        ImageFetchResult(
                            image = ColorImage(color = Color.BLUE.rgb, width = 100, height = 150),
                            isSampled = false,
                            dataSource = DataSource.MEMORY,
                        )
                    }
                },
            )
        }.build()

private fun sampleMovieMeta(
    name: String = "Interstellar",
    description: String =
        List(10) {
            "A team of explorers travels through a wormhole in space to ensure survival."
        }.joinToString(" "),
    cast: List<String> = emptyList(),
    directors: List<String> = listOf("Christopher Nolan"),
): MetaDetail =
    MetaDetail(
        id = "tt0816692",
        type = "movie",
        name = name,
        poster = null,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description = description,
        releaseInfo = "2014",
        released = "2014-11-07",
        runtime = "169 min",
        imdbRating = "8.7",
        genres = listOf("Adventure", "Drama", "Sci-Fi"),
        cast = cast,
        directors = directors,
        country = null,
        language = null,
        website = null,
        links = emptyList(),
        trailers = emptyList(),
        videos = emptyList(),
        defaultVideoId = null,
    )

private fun sampleSeriesMeta(
    seasonsCount: Int = 2,
    videos: List<Video> =
        listOf(
            Video("tt2:1:1", "Pilot", "2020-01-01", 1, 1, null, "The first episode."),
            Video("tt2:1:2", "Second Step", "2020-01-08", 1, 2, null, "The second episode."),
            Video("tt2:2:1", "Season Two", "2021-01-01", 2, 1, null, "New season begins."),
        ),
): MetaDetail =
    MetaDetail(
        id = "tt2",
        type = "series",
        name = "Signal",
        poster = null,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description = "Detectives across time solve cold cases together.",
        releaseInfo = if (seasonsCount > 0) "2020" else null,
        released = "2020-01-01",
        runtime = "60 min",
        imdbRating = "8.5",
        genres = listOf("Crime", "Mystery"),
        cast = emptyList(),
        directors = emptyList(),
        country = null,
        language = null,
        website = null,
        links = emptyList(),
        trailers = emptyList(),
        videos = videos,
        defaultVideoId = null,
    )

@Composable
private fun TestDetailHost(
    uiState: DetailUiState,
    imageLoader: ImageLoader,
    modality: InputModality = remember { InputModality(keyboardActive = false) },
    onEvent: (DetailEvent) -> Unit = {},
    onBack: () -> Unit = {},
    onOpenAddons: () -> Unit = {},
) {
    CompositionLocalProvider(
        LocalInputModality provides modality,
        LocalPosterImageLoader provides imageLoader,
    ) {
        Box(modifier = Modifier.fillMaxSize().trackInputModality(modality)) {
            DriftTheme {
                DetailScreen(
                    uiState = uiState,
                    onEvent = onEvent,
                    onBack = onBack,
                    onOpenAddons = onOpenAddons,
                    titleFallback = "Interstellar",
                    nowMillis = FIXED_NOW_MS,
                )
            }
        }
    }
}

@Composable
private fun WatchOptionsTestHost(
    meta: MetaDetail,
    actions: List<WatchAction>,
    imageLoader: ImageLoader,
    onRecordEvent: (DetailEvent) -> Unit,
) {
    var state by remember {
        mutableStateOf(
            DetailUiState.Content(
                meta = meta,
                source = MetaSource.FRESH,
                seasons = listOf(SeasonGroup(1, meta.videos.take(2))),
                selectedSeason = 1,
                primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, "tt2:1:1"),
            ),
        )
    }
    TestDetailHost(
        uiState = state,
        imageLoader = imageLoader,
        onEvent = { event ->
            onRecordEvent(event)
            state =
                when (event) {
                    DetailEvent.OpenWatchOptions -> {
                        state.copy(showWatchOptionsSheet = true, watchActions = actions)
                    }

                    DetailEvent.DismissWatchOptions -> {
                        state.copy(showWatchOptionsSheet = false)
                    }

                    is DetailEvent.ApplyWatchAction -> {
                        state.copy(showWatchOptionsSheet = false, pendingConfirmationAction = event.action)
                    }

                    DetailEvent.CancelPending,
                    DetailEvent.ConfirmPending,
                    -> {
                        state.copy(pendingConfirmationAction = null)
                    }

                    else -> {
                        state
                    }
                }
        },
    )
}

@OptIn(ExperimentalTestApi::class)
class DetailScreenTest {
    private val fakeImageLoader = testImageLoader()

    @After
    fun tearDown() {
        fakeImageLoader.shutdown()
    }

    @Test
    fun DE1_headerShowsTitleInfoAndDescription_readMoreEmitsToggleSynopsis() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val meta = sampleMovieMeta()
            val state =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, meta.id),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("Interstellar").assertIsDisplayed()
            onNodeWithText("2014 · 8.7 · 169 min · Adventure, Drama, Sci-Fi").assertIsDisplayed()
            onNodeWithText(meta.description!!).assertIsDisplayed()

            onNodeWithText("Read more").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.ToggleSynopsis), events)
        }

    @Test
    fun DE2_primaryButton_showsLabelAndEmitsPlayMain_disabledWhenNotEnabled() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val meta = sampleSeriesMeta()
            var currentState by
                mutableStateOf(
                    DetailUiState.Content(
                        meta = meta,
                        source = MetaSource.FRESH,
                        seasons = listOf(SeasonGroup(1, meta.videos.take(2))),
                        selectedSeason = 1,
                        primaryPlay =
                            PrimaryPlayState.Ready(
                                intent = PlayIntent.Resume("tt2:1:2", 1, 2, 120_000L, 600_000L),
                                targetVideoId = "tt2:1:2",
                                isEnabled = true,
                            ),
                    ),
                )

            setContent {
                TestDetailHost(uiState = currentState, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("Resume S1 E2").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.PlayMain), events)

            events.clear()
            currentState =
                currentState.copy(
                    primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, targetVideoId = null, isEnabled = false),
                )
            waitForIdle()

            onNodeWithText("Play").assertIsNotEnabled()
            onNodeWithText("Play").performClick()
            waitForIdle()
            assertTrue(events.isEmpty())
        }

    @Test
    fun DE3_watchlistControl_showsStatusClickToggles_menuEntrySetsStatus() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val meta = sampleMovieMeta()
            var state by
                mutableStateOf(
                    DetailUiState.Content(
                        meta = meta,
                        source = MetaSource.FRESH,
                        inWatchlist = false,
                        listStatus = null,
                        primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, meta.id),
                    ),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("+ Watchlist").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.ToggleWatchlist), events)

            events.clear()
            state = state.copy(inWatchlist = true, listStatus = ListStatus.WATCHING)
            waitForIdle()

            onNodeWithText("Watching").assertIsDisplayed()
            onNodeWithContentDescription("Choose watchlist status for Interstellar").performClick()
            waitForIdle()

            onNodeWithText("Completed").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.SetListStatus(ListStatus.COMPLETED)), events)
        }

    @Test
    fun DE4_trailerButton_onlyWithTrailerUrl_clickEmitsOpenTrailer() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val meta = sampleMovieMeta()
            var state by
                mutableStateOf(
                    DetailUiState.Content(
                        meta = meta,
                        source = MetaSource.FRESH,
                        trailerUrl = null,
                        primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, meta.id),
                    ),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("Trailer").assertDoesNotExist()
            onNodeWithText("Download").assertIsDisplayed()

            state = state.copy(trailerUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            waitForIdle()

            onNodeWithText("Trailer").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.OpenTrailer), events)
        }

    @Test
    fun DE5_watchOptions_listsActionsAndApplies_unwatchConfirmCancelAndConfirm() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val meta = sampleSeriesMeta()
            val seasonUnwatch = WatchAction.SetSeasonWatched(season = 1, watched = false, count = 3)
            val actions = listOf(WatchAction.ToggleWatchlist(add = true), seasonUnwatch)

            setContent {
                WatchOptionsTestHost(
                    meta = meta,
                    actions = actions,
                    imageLoader = fakeImageLoader,
                    onRecordEvent = { events.add(it) },
                )
            }

            onNodeWithText("Watch options").performClick()
            waitForIdle()
            onNodeWithText("Add to watchlist").assertIsDisplayed()
            onNodeWithText("Mark Season 1 as unwatched").assertIsDisplayed().performClick()
            waitForIdle()

            assertTrue(events.contains(DetailEvent.OpenWatchOptions))
            assertTrue(events.contains(DetailEvent.ApplyWatchAction(seasonUnwatch)))
            onNodeWithText("Mark 3 episodes as unwatched? This clears your progress for them.")
                .assertIsDisplayed()

            onNodeWithText("Cancel").performClick()
            waitForIdle()
            assertTrue(events.contains(DetailEvent.CancelPending))
            onNodeWithText("Mark 3 episodes as unwatched? This clears your progress for them.")
                .assertDoesNotExist()

            onNodeWithText("Watch options").performClick()
            waitForIdle()
            onNodeWithText("Mark Season 1 as unwatched").performClick()
            waitForIdle()
            onNodeWithText("Confirm").performClick()
            waitForIdle()
            assertTrue(events.contains(DetailEvent.ConfirmPending))
        }

    @Test
    fun DE6_castAllButton_opensDialogWithEveryName_escClosesAndEmitsDismissAllSheet() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val castNames = (1..12).map { "Actor $it" }
            val meta = sampleMovieMeta(description = "Short.", cast = castNames)
            var state by
                mutableStateOf(
                    DetailUiState.Content(
                        meta = meta,
                        source = MetaSource.FRESH,
                        primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, meta.id),
                    ),
                )

            setContent {
                TestDetailHost(
                    uiState = state,
                    imageLoader = fakeImageLoader,
                    onEvent = { event ->
                        events.add(event)
                        when (event) {
                            is DetailEvent.OpenAll -> {
                                state = state.copy(allSheetKind = event.kind)
                            }

                            DetailEvent.DismissAllSheet -> {
                                state = state.copy(allSheetKind = null)
                            }

                            else -> {}
                        }
                    },
                )
            }

            onNodeWithText("Actor 1").assertIsDisplayed()
            onNodeWithText("Actor 12").assertDoesNotExist()
            onNodeWithContentDescription("Show all Cast").assertIsDisplayed().performClick()
            waitForIdle()

            assertTrue(events.contains(DetailEvent.OpenAll(AllItemsKind.CAST)))
            onNodeWithText("Close").assertIsDisplayed()
            onNode(hasScrollAction() and hasAnyAncestor(isDialog()))
                .performScrollToNode(hasText("Actor 12"))
            onNodeWithText("Actor 12").assertIsDisplayed()

            onNodeWithText("Close").performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            onNodeWithText("Close").assertDoesNotExist()
            assertTrue(events.contains(DetailEvent.DismissAllSheet))
        }

    @Test
    fun DE7_seriesShowsSeasonTabsAndSelectsSeason_movieShowsNoSeasons() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val seriesMeta = sampleSeriesMeta()
            val movieMeta = sampleMovieMeta(description = "Short.")
            var state by
                mutableStateOf(
                    DetailUiState.Content(
                        meta = seriesMeta,
                        source = MetaSource.FRESH,
                        seasons =
                            listOf(
                                SeasonGroup(1, seriesMeta.videos.filter { it.season == 1 }),
                                SeasonGroup(2, seriesMeta.videos.filter { it.season == 2 }),
                            ),
                        selectedSeason = 1,
                        primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, "tt2:1:1"),
                    ),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("Season 1").assertIsDisplayed()
            onNodeWithText("Download").assertDoesNotExist()
            onNodeWithText("Season 2").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.SelectSeason(2)), events)

            events.clear()
            onNodeWithText("Season 2").performKeyInput { pressKey(Key.DirectionLeft) }
            waitForIdle()
            onNodeWithText("Season 1").assertIsFocused()
            assertEquals(listOf(DetailEvent.SelectSeason(1)), events)

            state =
                DetailUiState.Content(
                    meta = movieMeta,
                    source = MetaSource.FRESH,
                    primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, movieMeta.id),
                )
            waitForIdle()
            onNodeWithText("Season 1").assertDoesNotExist()
            onNodeWithText("No episode list available.").assertDoesNotExist()
        }

    @Test
    fun DE8_episodeRow_showsTitleProgressDownloadAndWatched_rowPlaysAndDownloadDoesNotPlay() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val ep1 = Video("tt2:1:1", "Pilot", "2020-01-01", 1, 1, null, "First ep")
            val ep2 = Video("tt2:1:2", "Second", "2020-01-08", 1, 2, null, "Done ep")
            val meta = sampleSeriesMeta(videos = listOf(ep1, ep2))
            val state =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    seasons = listOf(SeasonGroup(1, listOf(ep1, ep2))),
                    selectedSeason = 1,
                    episodeProgress =
                        mapOf(
                            "tt2:1:1" to
                                EpisodeProgress(
                                    videoId = "tt2:1:1",
                                    positionMs = 300_000L,
                                    durationMs = 600_000L,
                                    watched = false,
                                    updatedAt = 1_000L,
                                ),
                            "tt2:1:2" to
                                EpisodeProgress(
                                    videoId = "tt2:1:2",
                                    positionMs = 600_000L,
                                    durationMs = 600_000L,
                                    watched = true,
                                    updatedAt = 2_000L,
                                ),
                        ),
                    primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, "tt2:1:1"),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("E1 · Pilot").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.PlayEpisode("tt2:1:1")), events)
            events.clear()

            onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.5f, 0f..1f))).assertIsDisplayed()

            onNodeWithContentDescription("Download Pilot").assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithText("Downloads arrive with PC09").assertIsDisplayed()
            assertTrue(events.isEmpty())

            onNode(hasScrollAction()).performScrollToNode(hasText("E2 · Second"))
            waitForIdle()
            onNodeWithContentDescription("Watched", useUnmergedTree = true).assertIsDisplayed()
        }

    @Test
    fun DE9_unreleasedEpisode_showsUnreleasedLabel() =
        runComposeUiTest {
            val futureEp = Video("tt2:1:9", "Future Ep", "2099-12-31", 1, 9, null, "Coming soon.")
            val meta = sampleSeriesMeta(videos = listOf(futureEp))
            val state =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    seasons = listOf(SeasonGroup(1, listOf(futureEp))),
                    selectedSeason = 1,
                    primaryPlay = PrimaryPlayState.NotReady,
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader)
            }

            onNodeWithText("E9 · Future Ep").assertIsDisplayed()
            onNodeWithText("Not released yet").assertIsDisplayed()
        }

    @Test
    fun DE10_episodeList_downMovesFocusAndEnterEmitsPlayEpisode() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val episodes =
                listOf(
                    Video("tt2:1:1", "Pilot", "2020-01-01", 1, 1, null, null),
                    Video("tt2:1:2", "Second Step", "2020-01-08", 1, 2, null, null),
                )
            val meta = sampleSeriesMeta(videos = episodes)
            val state =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    seasons = listOf(SeasonGroup(1, episodes)),
                    selectedSeason = 1,
                    primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, "tt2:1:1"),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("Season 1").performClick()
            waitForIdle()
            events.clear()
            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()

            onNodeWithText("E1 · Pilot").assertIsFocused()

            onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
            waitForIdle()
            onNodeWithText("E2 · Second Step").assertIsFocused()
            onNodeWithText("E1 · Pilot").assertIsNotFocused()

            onNode(isFocused()).performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            assertEquals(listOf(DetailEvent.PlayEpisode("tt2:1:2")), events)
        }

    @Test
    fun DE11_focusedEpisode_shiftF10_opensMenuWithPlayAndMarkAsWatched() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val episodes = listOf(Video("tt2:1:1", "Pilot", "2020-01-01", 1, 1, null, null))
            val meta = sampleSeriesMeta(videos = episodes)
            val state =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    seasons = listOf(SeasonGroup(1, episodes)),
                    selectedSeason = 1,
                    primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, "tt2:1:1"),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("Season 1").performClick()
            waitForIdle()
            events.clear()
            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()

            onNodeWithText("E1 · Pilot").assertIsFocused()
            onNode(isFocused()).performKeyInput {
                withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) }
            }
            waitForIdle()

            onAllNodesWithText("Play").assertCountEquals(2)
            onNodeWithText("Mark as watched").assertIsDisplayed()
            onNodeWithText("Mark as watched").performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.ToggleWatched("tt2:1:1")), events)
        }

    @Test
    fun DE12_escWithNothingOpenCallsOnBack_withDialogOpenClosesOnlyDialog() =
        runComposeUiTest {
            var backCalls = 0
            val events = mutableListOf<DetailEvent>()
            val castNames = (1..12).map { "Actor $it" }
            val meta = sampleMovieMeta(description = "Short.", cast = castNames)
            var state by
                mutableStateOf(
                    DetailUiState.Content(
                        meta = meta,
                        source = MetaSource.FRESH,
                        allSheetKind = AllItemsKind.CAST,
                        primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, meta.id),
                    ),
                )

            setContent {
                TestDetailHost(
                    uiState = state,
                    imageLoader = fakeImageLoader,
                    onEvent = { event ->
                        events.add(event)
                        if (event == DetailEvent.DismissAllSheet) {
                            state = state.copy(allSheetKind = null)
                        }
                    },
                    onBack = { backCalls++ },
                )
            }

            onNodeWithText("Close").assertIsDisplayed().performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertEquals(listOf(DetailEvent.DismissAllSheet), events)
            assertEquals(0, backCalls)
            onNodeWithText("Close").assertDoesNotExist()

            onRoot().performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertEquals(1, backCalls)
        }

    @Test
    fun DE13_mouseClickPrimaryButtonHidesFocusRing_tabShowsFocusRing() =
        runComposeUiTest {
            lateinit var modality: InputModality
            val meta = sampleMovieMeta(description = "Short.")
            val state =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    trailerUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                    primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, meta.id),
                )

            setContent {
                modality = remember { InputModality(keyboardActive = false) }
                TestDetailHost(
                    uiState = state,
                    imageLoader = fakeImageLoader,
                    modality = modality,
                )
            }

            onNodeWithText("Play").performMouseInput { click(center) }
            waitForIdle()

            assertFalse(modality.keyboardActive)
            onNodeWithText("Play")
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, false))

            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            assertTrue(modality.keyboardActive)
            onNodeWithText("Trailer")
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))
        }

    @Test
    fun DE14_errorShowsRetry_andAddonsButtonOnlyForNotFound() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            var addonsOpened = 0
            var errorState: DetailUiState by mutableStateOf(DetailUiState.Error(AppError.NotFound))

            setContent {
                TestDetailHost(
                    uiState = errorState,
                    imageLoader = fakeImageLoader,
                    onEvent = { events.add(it) },
                    onOpenAddons = { addonsOpened++ },
                )
            }

            onNodeWithText("None of your addons has details for this title.").assertIsDisplayed()
            onNodeWithText("Retry").assertIsDisplayed()
            onNodeWithText("Add-ons").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(1, addonsOpened)

            errorState = DetailUiState.Error(AppError.Network)
            waitForIdle()
            onNodeWithText("No connection. Check your internet and try again.").assertIsDisplayed()
            onNodeWithText("Add-ons").assertDoesNotExist()
            onNodeWithText("Retry").performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.Retry), events)
        }

    @Test
    fun DE15_staleBannerShowsRefreshWhichEmitsRefresh() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val meta = sampleMovieMeta(description = "Short.")
            var state by
                mutableStateOf(
                    DetailUiState.Content(
                        meta = meta,
                        source = MetaSource.STALE,
                        primaryPlay = PrimaryPlayState.Ready(PlayIntent.Start, meta.id),
                    ),
                )

            setContent {
                TestDetailHost(uiState = state, imageLoader = fakeImageLoader, onEvent = { events.add(it) })
            }

            onNodeWithText("Showing saved info. Couldn't refresh.").assertIsDisplayed()
            onNodeWithText("Refresh").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.Refresh), events)

            state = state.copy(source = MetaSource.FRESH)
            waitForIdle()
            onNodeWithText("Showing saved info. Couldn't refresh.").assertDoesNotExist()
        }
}
