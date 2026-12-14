package com.drift.stream.presentation.discover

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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.GenreKind
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_DELAY_MS
import com.drift.stream.presentation.theme.trackInputModality
import org.junit.After
import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DiscoverScreenTest {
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
    fun DS1_clickingTypeChip_emitsSelectType() =
        runComposeUiTest {
            val events = mutableListOf<DiscoverEvent>()
            val state =
                contentState(items = listOf(screenMeta("m1", "Arrival"))).copy(
                    types = listOf("movie", "series"),
                    selectedType = "movie",
                )

            setContent {
                DiscoverTestHost(uiState = state, onEvent = { events.add(it) })
            }

            onNodeWithText("Series").assertIsDisplayed().performClick()
            waitForIdle()

            assertTrue(DiscoverEvent.SelectType("series") in events)
        }

    @Test
    fun DS2_catalogDropdown_listsCatalogsAndEmitsSelectCatalog() =
        runComposeUiTest {
            val events = mutableListOf<DiscoverEvent>()
            val cat1 = catalogSpec("c1", "Popular")
            val cat2 = catalogSpec("c2", "Featured")
            val state =
                DiscoverUiState(
                    phase = DiscoverPhase.Content,
                    types = listOf("movie", "series"),
                    selectedType = "movie",
                    catalogs = listOf(cat1, cat2),
                    selectedCatalogKey = cat1.key,
                    items = listOf(screenMeta("m1", "Arrival")),
                )

            setContent {
                DiscoverTestHost(uiState = state, onEvent = { events.add(it) })
            }

            onNodeWithText("Popular").performClick()
            waitForIdle()
            onNodeWithText("Featured").assertIsDisplayed().performClick()
            waitForIdle()

            assertTrue(DiscoverEvent.SelectCatalog(cat2.key) in events)
        }

    @Test
    fun DS3_genreControl_hiddenDrawsNothing_singleEntryDrawsPlainText() =
        runComposeUiTest {
            var uiState by mutableStateOf(
                DiscoverUiState(
                    phase = DiscoverPhase.Content,
                    types = listOf("movie", "series"),
                    selectedType = "movie",
                    catalogs = listOf(catalogSpec("c1", "Popular")),
                    selectedCatalogKey = catalogSpec("c1", "Popular").key,
                    genreUi = null,
                    items = listOf(screenMeta("m1", "Arrival")),
                ),
            )

            setContent {
                DiscoverTestHost(uiState = uiState)
            }

            onNodeWithText("Genre").assertDoesNotExist()
            onNodeWithText("Year").assertDoesNotExist()

            uiState =
                uiState.copy(
                    genreUi =
                        DiscoverGenreUi(
                            options = listOf("2025"),
                            selectedGenre = "2025",
                            isRequired = true,
                            kind = GenreKind.YEAR,
                        ),
                )
            waitForIdle()

            onNodeWithText("Year").assertIsDisplayed()
            onNodeWithText("2025")
                .assertIsDisplayed()
                .assert(!hasClickAction())
        }

    @Test
    fun DS4_grid_showsItemsAndShapeFollowsGridShape() =
        runComposeUiTest {
            val items = listOf(screenMeta("m1", "Arrival"), screenMeta("m2", "Dune"))
            var uiState by mutableStateOf(
                contentState(
                    items = items,
                    gridShape = PosterShape.POSTER,
                ),
            )

            setContent {
                DiscoverTestHost(uiState = uiState)
            }

            onNodeWithText("Arrival").assertIsDisplayed()
            onNodeWithText("Dune").assertIsDisplayed()
            val posterBounds = onNode(hasText("Arrival") and hasClickAction()).getBoundsInRoot()

            uiState = uiState.copy(gridShape = PosterShape.LANDSCAPE)
            waitForIdle()
            val landscapeBounds = onNode(hasText("Arrival") and hasClickAction()).getBoundsInRoot()

            assertTrue(landscapeBounds.width > posterBounds.width)
        }

    @Test
    fun DS5_composingEndOfList_emitsLoadMoreOnce_notOnRecomposition() =
        runComposeUiTest {
            val items = (1..12).map { screenMeta("m$it", "Film $it") }
            var uiState by mutableStateOf(
                contentState(
                    items = items,
                    footer = DiscoverFooter.None,
                ),
            )
            var loadMoreCount = 0

            setContent {
                DiscoverTestHost(
                    uiState = uiState,
                    onEvent = { event ->
                        if (event is DiscoverEvent.LoadMore) {
                            loadMoreCount++
                        }
                    },
                )
            }
            waitForIdle()
            assertEquals(1, loadMoreCount)

            uiState = uiState.copy(posterMarks = mapOf("m1" to PosterMark.WATCHED))
            waitForIdle()

            assertEquals(1, loadMoreCount)
        }

    @Test
    fun DS6_footerError_showsRetryWhichEmitsRetryEvent() =
        runComposeUiTest {
            val events = mutableListOf<DiscoverEvent>()
            val items = (1..4).map { screenMeta("m$it", "Film $it") }
            val state =
                contentState(
                    items = items,
                    footer = DiscoverFooter.Error(AppError.Network),
                )

            setContent {
                DiscoverTestHost(uiState = state, onEvent = { events.add(it) })
            }

            onNodeWithText("Couldn't load more.").assertIsDisplayed()
            onNodeWithText("Retry").assertIsDisplayed().performClick()
            waitForIdle()

            assertEquals(listOf<DiscoverEvent>(DiscoverEvent.Retry), events)
        }

    @Test
    fun DS7_noAddons_showsEmptyViewAndOpenAddonsNavigates() =
        runComposeUiTest {
            var addonsOpened = false
            val state = DiscoverUiState(phase = DiscoverPhase.NoAddons)

            setContent {
                DiscoverTestHost(
                    uiState = state,
                    onOpenAddons = { addonsOpened = true },
                )
            }

            onNodeWithText("No addons installed").assertIsDisplayed()
            onNodeWithText("Open addons").assertIsDisplayed().performClick()
            waitForIdle()

            assertTrue(addonsOpened)
        }

    @Test
    fun DS8_downMovesFocusByColumnCountAndEndGoesToLastItem() =
        runComposeUiTest {
            val items = (1..24).map { screenMeta("m$it", "Film $it") }
            val state = contentState(items = items)

            setContent {
                DiscoverTestHost(uiState = state, widthDp = 900, heightDp = 640)
            }
            waitForIdle()

            val firstBounds = onNode(hasText("Film 1") and hasClickAction()).getBoundsInRoot()
            val topRowCount =
                (1..items.size)
                    .takeWhile { idx ->
                        val matcher = hasText("Film $idx") and hasClickAction()
                        val nodes = onAllNodes(matcher).fetchSemanticsNodes()
                        nodes.isNotEmpty() &&
                            kotlin.math.abs(onNode(matcher).getBoundsInRoot().top.value - firstBounds.top.value) < 4f
                    }.count()
            assertTrue(topRowCount >= 2)

            onNodeWithText("Film 1").performClick()
            waitForIdle()

            onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            waitForIdle()
            val expectedDownTitle = "Film ${1 + topRowCount}"
            onNodeWithText(expectedDownTitle).assertIsFocused()

            onRoot().performKeyInput { pressKey(Key.MoveEnd) }
            waitForIdle()
            onNodeWithText("Film 24").assertIsDisplayed().assertIsFocused()
        }

    @Test
    fun DS9_hoveringGridPoster_opensSharedHoverCardAndWatchlistEmitsToggle() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            val events = mutableListOf<DiscoverEvent>()
            val dune =
                screenMeta("m1", "Dune").copy(
                    description = "Desert planet epic.",
                    genres = listOf("Sci-Fi"),
                )
            val state = contentState(items = listOf(dune))

            setContent {
                DiscoverTestHost(uiState = state, onEvent = { events.add(it) })
            }
            mainClock.advanceTimeByFrame()
            waitForIdle()

            onNodeWithText("Dune").performMouseInput { moveTo(center) }
            mainClock.advanceTimeBy(HOVER_CARD_DELAY_MS + CLOCK_STEP_MS)
            mainClock.advanceTimeByFrame()
            waitForIdle()

            onNodeWithText("Desert planet epic.").assertIsDisplayed()
            onNodeWithText("+ Watchlist").assertIsDisplayed().performClick()
            mainClock.advanceTimeByFrame()
            waitForIdle()

            assertEquals(
                listOf<DiscoverEvent>(DiscoverEvent.ToggleWatchlist(dune)),
                events.filterNot { it is DiscoverEvent.LoadMore },
            )
            assertFalse(events.any { it is DiscoverEvent.Refresh })
        }

    @Test
    fun DS10_refreshButton_emitsRefresh() =
        runComposeUiTest {
            val events = mutableListOf<DiscoverEvent>()
            val state = contentState(items = listOf(screenMeta("m1", "Arrival")))

            setContent {
                DiscoverTestHost(uiState = state, onEvent = { events.add(it) })
            }

            onNodeWithContentDescription("Refresh")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
                .performClick()
            waitForIdle()

            assertEquals(
                listOf<DiscoverEvent>(DiscoverEvent.Refresh),
                events.filterNot { it is DiscoverEvent.LoadMore },
            )
        }

    @androidx.compose.runtime.Composable
    private fun DiscoverTestHost(
        uiState: DiscoverUiState,
        onEvent: (DiscoverEvent) -> Unit = {},
        onOpenDetail: (type: String, id: String, name: String) -> Unit = { _, _, _ -> },
        onOpenAddons: () -> Unit = {},
        widthDp: Int = 1100,
        heightDp: Int = 760,
    ) {
        val modality = remember { InputModality() }
        CompositionLocalProvider(
            LocalInputModality provides modality,
            LocalPosterImageLoader provides fakeImageLoader,
        ) {
            DriftTheme {
                Box(modifier = Modifier.size(widthDp.dp, heightDp.dp).fillMaxSize().trackInputModality(modality)) {
                    DiscoverScreen(
                        uiState = uiState,
                        onEvent = onEvent,
                        onOpenDetail = onOpenDetail,
                        onOpenAddons = onOpenAddons,
                    )
                }
            }
        }
    }

    private fun contentState(
        items: List<MetaPreview>,
        gridShape: PosterShape = PosterShape.POSTER,
        footer: DiscoverFooter = DiscoverFooter.None,
    ): DiscoverUiState {
        val catalog = catalogSpec("c1", "Popular")
        return DiscoverUiState(
            phase = DiscoverPhase.Content,
            types = listOf("movie", "series"),
            selectedType = "movie",
            catalogs = listOf(catalog),
            selectedCatalogKey = catalog.key,
            genreUi = null,
            items = items,
            gridShape = gridShape,
            footer = footer,
        )
    }

    private fun catalogSpec(
        id: String,
        title: String,
    ): DiscoverCatalog =
        DiscoverCatalog(
            key = "https://example.com/manifest.json|movie|$id",
            type = "movie",
            catalogId = id,
            transportUrl = "https://example.com/manifest.json",
            title = title,
            genre = null,
            supportsSkip = true,
        )

    private fun screenMeta(
        id: String,
        name: String,
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = "movie",
            name = name,
            poster = "https://example.com/$id.jpg",
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = "2024",
            imdbRating = "8.5",
            genres = emptyList(),
        )

    private companion object {
        const val IMAGE_W = 100
        const val IMAGE_H = 150
        const val CLOCK_STEP_MS = 20L
    }
}
