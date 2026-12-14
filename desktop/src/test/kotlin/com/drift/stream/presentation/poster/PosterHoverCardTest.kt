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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.home.HomeEvent
import com.drift.stream.presentation.home.HomeRow
import com.drift.stream.presentation.home.HomeScreen
import com.drift.stream.presentation.home.HomeUiState
import com.drift.stream.presentation.home.RowStatus
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_DELAY_MS
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_GRACE_MS
import com.drift.stream.presentation.theme.trackInputModality
import org.junit.After
import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PosterHoverCardTest {
    private val loadedUrls = mutableListOf<String>()

    private val fakeImageLoader: ImageLoader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components {
                add(
                    Fetcher.Factory<Uri> { data, _, _ ->
                        loadedUrls.add(data.toString())
                        Fetcher {
                            ImageFetchResult(
                                image = ColorImage(color = Color.BLUE.rgb, width = IMAGE_W, height = IMAGE_H),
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
    fun HC1_restingForDelay_opensCardWithMetadataDescriptionAndThreeButtons() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val inception =
                sampleHoverMeta(
                    id = "m1",
                    name = "Inception",
                    background = "https://example.com/inception-bg.jpg",
                    description = "A thief who steals secrets through dream sharing.",
                    genres = listOf("Action", "Sci-Fi", "Thriller", "Mystery"),
                )
            setContent { HoverHomeHost(items = listOf(inception)) }
            waitForClock()

            onNodeWithText("Inception").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS - CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Details").assertDoesNotExist()

            mainClock.advanceTimeBy(CLOCK_STEP_MS * 2)
            waitForClock()
            onNodeWithText("2024 · 8.5 · Action · Sci-Fi · Thriller").assertIsDisplayed()
            onNodeWithText("A thief who steals secrets through dream sharing.").assertIsDisplayed()
            onNodeWithText("Play").assertIsDisplayed()
            onNodeWithText("+ Watchlist").assertIsDisplayed()
            onNodeWithText("Details").assertIsDisplayed()
            kotlin.test.assertTrue("https://example.com/inception-bg.jpg" in loadedUrls)
        }

    @Test
    fun HC2_leavingPoster_closesCardAfterGracePeriodAndNotBefore() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val movie = sampleHoverMeta(id = "m1", name = "Arrival", description = "Linguist meets visitors.")
            setContent { HoverHomeHost(items = listOf(movie)) }
            waitForClock()

            onNodeWithText("Arrival").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Linguist meets visitors.").assertIsDisplayed()

            onNode(hasText("Arrival", substring = true) and hasClickAction())
                .performMouseInput { moveTo(Offset(OUTSIDE_PX, OUTSIDE_PX)) }
            mainClock.advanceTimeBy(HOVER_CARD_GRACE_MS - CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Linguist meets visitors.").assertIsDisplayed()

            mainClock.advanceTimeBy(CLOCK_STEP_MS * 2)
            waitForClock()
            onNodeWithText("Linguist meets visitors.").assertDoesNotExist()
        }

    @Test
    fun HC3_draggingPreventsOpening_andRowScrollClosesOpenCard() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val items =
                listOf(
                    sampleHoverMeta(id = "m1", name = "Dune", description = "Desert epic."),
                    sampleHoverMeta(id = "m2", name = "Blade Runner", description = "Replicant hunt."),
                )
            setContent { HoverHomeHost(items = items) }
            waitForClock()

            val dunePoster = hasText("Dune", substring = true) and hasClickAction()
            onNode(dunePoster).performMouseInput {
                moveTo(center)
                press(MouseButton.Primary)
                moveBy(Offset(DRAG_DELTA_PX, 0f))
            }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Desert epic.").assertDoesNotExist()
            onNode(dunePoster).performMouseInput { release(MouseButton.Primary) }
            waitForClock()

            onNode(dunePoster).performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Desert epic.").assertIsDisplayed()

            onNode(dunePoster).performMouseInput { scroll(1f, ScrollWheel.Horizontal) }
            waitForClock()
            onNodeWithText("Desert epic.").assertDoesNotExist()
        }

    @Test
    fun HC4_watchlistButton_emitsToggleWatchlist_andReflectsUpdatedState() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val movie = sampleHoverMeta(id = "m1", name = "Heat", description = "Bank heist showdown.")
            val events = mutableListOf<HomeEvent>()
            setContent { HoverHomeHost(items = listOf(movie), onRecordEvent = events::add) }
            waitForClock()

            onNodeWithText("Heat").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()

            onNodeWithContentDescription("Add Heat to watchlist").performMouseInput { click(center) }
            waitForClock()
            assertEquals(listOf<HomeEvent>(HomeEvent.ToggleWatchlist(movie)), events)
            onNodeWithText("In watchlist").assertIsDisplayed()
        }

    @Test
    fun HC5_playAndDetails_callOnOpenDetail() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val movie = sampleHoverMeta(id = "m1", name = "Drive", description = "Stunt driver by day.")
            val opened = mutableListOf<Triple<String, String, String>>()
            setContent {
                HoverHomeHost(
                    items = listOf(movie),
                    onOpenDetail = { type, id, name -> opened.add(Triple(type, id, name)) },
                )
            }
            waitForClock()

            onNodeWithText("Drive").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Play").performMouseInput { click(center) }
            waitForClock()
            assertEquals(listOf(Triple("movie", "m1", "Drive")), opened)

            onNodeWithText("Drive").performMouseInput { moveTo(Offset(OUTSIDE_PX, OUTSIDE_PX)) }
            waitForClock()
            onNodeWithText("Drive").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Details").performMouseInput { click(center) }
            waitForClock()
            assertEquals(
                listOf(Triple("movie", "m1", "Drive"), Triple("movie", "m1", "Drive")),
                opened,
            )
        }

    @Test
    fun HC6_keyboardFocusNeverOpensCard_andOpenCardDoesNotStealFocus() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val items =
                listOf(
                    sampleHoverMeta(id = "m1", name = "Memento", description = "Reverse chronology."),
                    sampleHoverMeta(id = "m2", name = "Tenet", description = "Time inversion."),
                )
            setContent { HoverHomeHost(items = items) }
            waitForClock()

            onRoot().performKeyInput {
                pressKey(Key.Tab)
                pressKey(Key.Tab)
            }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS * 2)
            waitForClock()
            onNodeWithText("Memento").assertIsFocused()
            onNodeWithText("Reverse chronology.").assertDoesNotExist()

            onNodeWithText("Tenet").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Time inversion.").assertIsDisplayed()
            onNodeWithText("Memento").assertIsFocused()
        }

    @Test
    fun HC7_escapeKey_closesOpenHoverCard() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val movie = sampleHoverMeta(id = "m1", name = "Interstellar", description = "Beyond our galaxy.")
            setContent { HoverHomeHost(items = listOf(movie)) }
            waitForClock()

            onRoot().performKeyInput {
                pressKey(Key.Tab)
                pressKey(Key.Tab)
            }
            waitForClock()
            onNodeWithText("Interstellar").assertIsFocused()

            onNodeWithText("Interstellar").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("Beyond our galaxy.").assertIsDisplayed()

            onAllNodes(hasText("Interstellar", substring = true) and hasClickAction())
                .onFirst()
                .performKeyInput { pressKey(Key.Escape) }
            waitForClock()
            onNodeWithText("Beyond our galaxy.").assertDoesNotExist()
            onNode(hasText("Interstellar", substring = true) and hasClickAction()).assertIsFocused()
        }

    @Test
    fun HC8_hoveringSecondPoster_closesFirstCardAndShowsSecond() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val items =
                listOf(
                    sampleHoverMeta(id = "m1", name = "Alien", description = "First poster plot."),
                    sampleHoverMeta(id = "m2", name = "Mid One", description = "Filler one."),
                    sampleHoverMeta(id = "m3", name = "Mid Two", description = "Filler two."),
                    sampleHoverMeta(id = "m4", name = "Target Film", description = "Second poster plot."),
                )
            setContent { HoverHomeHost(items = items) }
            waitForClock()

            onNodeWithText("Alien").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("First poster plot.").assertIsDisplayed()

            onNodeWithText("Target Film").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            waitForClock()
            onNodeWithText("First poster plot.").assertDoesNotExist()
            onNodeWithText("Second poster plot.").assertIsDisplayed()
        }

    @androidx.compose.runtime.Composable
    private fun HoverHomeHost(
        items: List<MetaPreview>,
        onRecordEvent: (HomeEvent) -> Unit = {},
        onOpenDetail: (type: String, id: String, name: String) -> Unit = { _, _, _ -> },
    ) {
        val modality = remember { InputModality() }
        var uiState by remember {
            mutableStateOf(
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(
                                spec =
                                    HomeRowSpec(
                                        key = "r1",
                                        title = "Popular",
                                        transportUrl = "https://example.com/manifest.json",
                                        type = "movie",
                                        catalogId = "r1",
                                    ),
                                status = RowStatus.Loaded(items),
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
                Box(modifier = Modifier.size(TEST_W.dp, TEST_H.dp).fillMaxSize().trackInputModality(modality)) {
                    HomeScreen(
                        uiState = uiState,
                        onEvent = { event ->
                            onRecordEvent(event)
                            if (event is HomeEvent.ToggleWatchlist) {
                                val nextIds =
                                    if (event.item.id in uiState.watchlistIds) {
                                        uiState.watchlistIds - event.item.id
                                    } else {
                                        uiState.watchlistIds + event.item.id
                                    }
                                uiState = uiState.copy(watchlistIds = nextIds)
                            }
                        },
                        onOpenDetail = onOpenDetail,
                    )
                }
            }
        }
    }

    private fun ComposeUiTest.waitForClock() {
        mainClock.advanceTimeByFrame()
        waitForIdle()
    }

    private fun sampleHoverMeta(
        id: String,
        name: String,
        description: String,
        background: String? = null,
        genres: List<String> = listOf("Sci-Fi"),
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = "movie",
            name = name,
            poster = "https://example.com/$id-poster.jpg",
            posterShape = PosterShape.POSTER,
            background = background,
            logo = null,
            description = description,
            releaseInfo = "2024",
            imdbRating = "8.5",
            genres = genres,
        )

    private companion object {
        const val TEST_W = 1100
        const val TEST_H = 720
        const val IMAGE_W = 100
        const val IMAGE_H = 150
        const val CLOCK_STEP_MS = 20L
        const val OUTSIDE_PX = -50f
        const val DRAG_DELTA_PX = -90f
    }
}
