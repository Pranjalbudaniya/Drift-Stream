package com.drift.stream.presentation.poster

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.home.HomeEvent
import com.drift.stream.presentation.home.HomeRow
import com.drift.stream.presentation.home.HomeScreen
import com.drift.stream.presentation.home.HomeUiState
import com.drift.stream.presentation.home.RowStatus
import com.drift.stream.presentation.navigation.FocusRingVisible
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.trackInputModality
import org.junit.After
import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PosterContextMenuTest {
    private val fakeImageLoader: ImageLoader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components {
                add(
                    Fetcher.Factory<Uri> { _, _, _ ->
                        Fetcher {
                            ImageFetchResult(
                                image = ColorImage(color = Color.DARK_GRAY.rgb, width = IMAGE_W, height = IMAGE_H),
                                isSampled = false,
                                dataSource = DataSource.MEMORY,
                            )
                        }
                    },
                )
            }.build()

    @After
    fun tearDown() {
        fakeImageLoader.shutdown()
    }

    @Test
    fun CM1_rightClick_opensMenuWithPlayDetailsAndWatchlist_andExcludesForbiddenItems() =
        runComposeUiTest {
            val events = mutableListOf<HomeEvent>()
            val openedDetails = mutableListOf<Triple<String, String, String>>()
            val movie = sampleMeta("m1", "Inception")
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Popular - Movies"),
                                status = RowStatus.Loaded(listOf(movie)),
                            ),
                        ),
                )

            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(TEST_W.dp, TEST_H.dp).trackInputModality(modality)) {
                            HomeScreen(
                                uiState = state,
                                onEvent = events::add,
                                onOpenDetail = { type, id, name ->
                                    openedDetails.add(Triple(type, id, name))
                                },
                            )
                        }
                    }
                }
            }

            onNodeWithText("Inception").performMouseInput { rightClick(center) }
            waitForIdle()

            onNodeWithText("Play").assertIsDisplayed()
            onNodeWithText("Details").assertIsDisplayed()
            onNodeWithText("Add to watchlist").assertIsDisplayed()
            onNodeWithText("Trailer").assertDoesNotExist()
            onNodeWithText("Remove from history").assertDoesNotExist()
            onNodeWithText("Remove from Continue watching").assertDoesNotExist()

            onNodeWithText("Add to watchlist").performClick()
            waitForIdle()
            assertEquals(listOf<HomeEvent>(HomeEvent.ToggleWatchlist(movie)), events)
            onNodeWithText("Add to watchlist").assertDoesNotExist()

            onNodeWithText("Inception").performMouseInput { rightClick(center) }
            waitForIdle()
            onNodeWithText("Play").performClick()
            waitForIdle()
            assertEquals(listOf(Triple("movie", "m1", "Inception")), openedDetails)
        }

    @Test
    fun CM2_shiftF10OnFocusedPoster_opensMenu_arrowsNavigate_escClosesAndRestoresFocus() =
        runComposeUiTest {
            val movie = sampleMeta("m1", "Arrival")
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Popular"),
                                status = RowStatus.Loaded(listOf(movie)),
                            ),
                        ),
                )

            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.fillMaxSize().trackInputModality(modality)) {
                            HomeScreen(
                                uiState = state,
                                onEvent = {},
                                onOpenDetail = { _, _, _ -> },
                            )
                        }
                    }
                }
            }

            onRoot().performKeyInput {
                pressKey(Key.Tab)
                pressKey(Key.Tab)
            }
            waitForIdle()
            onNodeWithText("Arrival").assertIsFocused()

            onNode(isFocused()).performKeyInput {
                withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) }
            }
            waitForIdle()

            onNodeWithText("Play").assertIsDisplayed()
            onNodeWithText("Details").assertIsDisplayed()
            onNodeWithText("Add to watchlist").assertIsDisplayed()
            onNodeWithText("Play")
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))

            onNodeWithText("Play").performKeyInput { pressKey(Key.DirectionDown) }
            waitForIdle()
            onNodeWithText("Details")
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))

            onNodeWithText("Details").performKeyInput { pressKey(Key.Escape) }
            waitForIdle()

            onNodeWithText("Play").assertDoesNotExist()
            onNodeWithText("Arrival")
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))
        }

    @Test
    fun CM3_watchlistMenuOnWatchingTitle_opensConfirmDialog_cancelKeeps_removeEmitsConfirm() =
        runComposeUiTest {
            val movie = sampleMeta("m1", "Severance", type = "series")
            val events = mutableListOf<HomeEvent>()
            setContent {
                WatchlistRemovalHost(movie = movie, onRecordEvent = events::add)
            }

            onNodeWithText("Severance").performMouseInput { rightClick(center) }
            waitForIdle()
            onNodeWithText("Remove from watchlist").performClick()
            waitForIdle()

            onNodeWithText("Remove from watchlist?").assertIsDisplayed()
            onNodeWithText("Remove from watchlist? It is marked Watching.").assertIsDisplayed()

            onNodeWithText("Cancel").performClick()
            waitForIdle()
            assertTrue(HomeEvent.DismissRemoveDialog in events)
            onNodeWithText("Remove from watchlist?").assertDoesNotExist()

            onNodeWithText("Severance").performMouseInput { rightClick(center) }
            waitForIdle()
            onNodeWithText("Remove from watchlist").assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithText("Remove").performClick()
            waitForIdle()

            assertEquals(HomeEvent.ConfirmRemoveWatchlist(movie), events.last())
            onNodeWithText("Remove from watchlist?").assertDoesNotExist()
        }

    @Test
    fun CM4_continueWatchingCardMenu_hasRemoveFromContinueWatching_andEmitsRemoveContinue() =
        runComposeUiTest {
            val events = mutableListOf<HomeEvent>()
            val cwItem =
                ContinueWatchingItem(
                    metaId = "cw1",
                    type = "series",
                    name = "Breaking Bad",
                    poster = null,
                    videoId = "cw1:1:2",
                    season = 1,
                    episode = 2,
                    positionMs = 500L,
                    durationMs = 1000L,
                    updatedAt = 10_000L,
                )
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    continueWatching = listOf(cwItem),
                )

            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(TEST_W.dp, TEST_H.dp).trackInputModality(modality)) {
                            HomeScreen(
                                uiState = state,
                                onEvent = events::add,
                                onOpenDetail = { _, _, _ -> },
                            )
                        }
                    }
                }
            }

            onNodeWithText("Breaking Bad").performMouseInput { rightClick(center) }
            waitForIdle()

            onNodeWithText("Play").assertIsDisplayed()
            onNodeWithText("Details").assertIsDisplayed()
            onNodeWithText("Add to watchlist").assertIsDisplayed()
            onNodeWithText("Remove from Continue watching").assertIsDisplayed().performMouseInput { click(center) }
            waitForIdle()

            assertEquals(listOf<HomeEvent>(HomeEvent.RemoveContinue("cw1")), events)
        }

    @androidx.compose.runtime.Composable
    private fun WatchlistRemovalHost(
        movie: MetaPreview,
        onRecordEvent: (HomeEvent) -> Unit,
    ) {
        val modality = remember { InputModality() }
        var uiState by remember {
            mutableStateOf(
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    watchlistIds = setOf(movie.id),
                    listStatuses = mapOf(movie.id to ListStatus.WATCHING),
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Series"),
                                status = RowStatus.Loaded(listOf(movie)),
                            ),
                        ),
                ),
            )
        }
        CompositionLocalProvider(
            LocalInputModality provides modality,
            LocalPosterImageLoader provides fakeImageLoader,
        ) {
            DriftTheme {
                Box(modifier = Modifier.size(TEST_W.dp, TEST_H.dp).trackInputModality(modality)) {
                    HomeScreen(
                        uiState = uiState,
                        onEvent = { event ->
                            onRecordEvent(event)
                            uiState = reduceWatchlistEvent(uiState, event)
                        },
                        onOpenDetail = { _, _, _ -> },
                    )
                }
            }
        }
    }

    private fun reduceWatchlistEvent(
        uiState: HomeUiState,
        event: HomeEvent,
    ): HomeUiState =
        when (event) {
            is HomeEvent.ToggleWatchlist -> {
                val status = uiState.listStatuses[event.item.id]
                if (status != null && status != ListStatus.PLAN_TO_WATCH) {
                    uiState.copy(confirmRemoveItem = event.item to status)
                } else {
                    uiState
                }
            }

            HomeEvent.DismissRemoveDialog -> {
                uiState.copy(confirmRemoveItem = null)
            }

            is HomeEvent.ConfirmRemoveWatchlist -> {
                uiState.copy(
                    confirmRemoveItem = null,
                    watchlistIds = uiState.watchlistIds - event.item.id,
                    listStatuses = uiState.listStatuses - event.item.id,
                )
            }

            else -> {
                uiState
            }
        }

    private fun sampleMeta(
        id: String,
        name: String,
        type: String = "movie",
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = type,
            name = name,
            poster = null,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = "2024",
            imdbRating = "8.5",
            genres = listOf("Sci-Fi"),
        )

    private fun rowSpec(
        key: String,
        title: String,
    ): HomeRowSpec =
        HomeRowSpec(
            key = key,
            title = title,
            transportUrl = "https://example.com/manifest.json",
            type = "movie",
            catalogId = key,
        )

    private companion object {
        const val TEST_W = 900
        const val TEST_H = 700
        const val IMAGE_W = 100
        const val IMAGE_H = 150
    }
}
