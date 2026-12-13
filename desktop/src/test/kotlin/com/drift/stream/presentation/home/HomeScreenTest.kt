package com.drift.stream.presentation.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.navigation.FocusRingVisible
import com.drift.stream.presentation.navigation.Navigator
import com.drift.stream.presentation.navigation.Shell
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.trackInputModality
import org.junit.After
import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HomeScreenTest {
    private val fakeImageLoader: ImageLoader =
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

    @After
    fun tearDown() {
        fakeImageLoader.shutdown()
    }

    private fun navTab(label: String): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and
            (hasText(label) or hasContentDescription(label))

    private fun rowSpec(
        key: String,
        title: String,
    ): HomeRowSpec =
        HomeRowSpec(
            key = key,
            title = title,
            transportUrl = "https://example.invalid/manifest.json",
            type = "movie",
            catalogId = key,
        )

    private fun sampleItem(
        id: String,
        name: String,
        type: String = "movie",
        releaseInfo: String? = "2024",
        imdbRating: String? = "8.1",
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = type,
            name = name,
            poster = "https://example.invalid/$id.jpg",
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = releaseInfo,
            imdbRating = imdbRating,
            genres = emptyList(),
        )

    @Test
    fun HP1_twoRows_showsBothTitlesAndPosterNames() =
        runComposeUiTest {
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Popular - Movies"),
                                status =
                                    RowStatus.Loaded(
                                        listOf(
                                            sampleItem("m1", "Inception"),
                                            sampleItem("m2", "Interstellar"),
                                        ),
                                    ),
                            ),
                            HomeRow(
                                spec = rowSpec("r2", "Popular - Series"),
                                status =
                                    RowStatus.Loaded(
                                        listOf(
                                            sampleItem("s1", "Severance", type = "series"),
                                            sampleItem("s2", "Dark", type = "series"),
                                        ),
                                    ),
                            ),
                        ),
                )

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                    }
                }
            }

            onNodeWithText("Popular - Movies").assertIsDisplayed()
            onNodeWithText("Inception").assertIsDisplayed()
            onNodeWithText("Interstellar").assertIsDisplayed()
            onNodeWithText("Popular - Series").assertIsDisplayed()
            onNodeWithText("Severance").assertIsDisplayed()
            onNodeWithText("Dark").assertIsDisplayed()
        }

    @Test
    fun HP2_loadingRowShows8Placeholders_failedRowEmitsRetry() =
        runComposeUiTest {
            val events = mutableListOf<HomeEvent>()
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(spec = rowSpec("r_load", "Loading Row"), status = RowStatus.Loading),
                            HomeRow(
                                spec = rowSpec("r_fail", "Failed Row"),
                                status = RowStatus.Failed(AppError.Network),
                            ),
                        ),
                )

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        HomeScreen(
                            uiState = state,
                            onEvent = events::add,
                            onOpenDetail = { _, _, _ -> },
                        )
                    }
                }
            }

            onAllNodesWithContentDescription("Loading title").assertCountEquals(8)
            onNodeWithText("Retry").performClick()
            assertEquals(listOf<HomeEvent>(HomeEvent.Retry("r_fail")), events)
        }

    @Test
    fun HP3_continueWatchingFirst_showsProgressAndRemoveEmitsEvent() =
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
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Popular - Movies"),
                                status = RowStatus.Loaded(listOf(sampleItem("m1", "Dune"))),
                            ),
                        ),
                )

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        Box(modifier = Modifier.size(900.dp, 700.dp)) {
                            HomeScreen(
                                uiState = state,
                                onEvent = events::add,
                                onOpenDetail = { _, _, _ -> },
                            )
                        }
                    }
                }
            }

            val cwBounds = onNodeWithText("Continue watching").assertIsDisplayed().getBoundsInRoot()
            val rowBounds = onNodeWithText("Popular - Movies").assertIsDisplayed().getBoundsInRoot()
            assertTrue(cwBounds.top < rowBounds.top)

            onNode(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(0.5f, 0f..1f),
                ),
            ).assertIsDisplayed()

            onNodeWithText("Breaking Bad").performMouseInput { moveTo(center) }
            waitForIdle()
            onNodeWithContentDescription("Remove Breaking Bad from Continue watching").performClick()
            assertEquals(listOf<HomeEvent>(HomeEvent.RemoveContinue("cw1")), events)
        }

    @Test
    fun HP4_clickingPoster_callsOnOpenDetail() =
        runComposeUiTest {
            var opened: Triple<String, String, String>? = null
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Popular - Movies"),
                                status = RowStatus.Loaded(listOf(sampleItem("tt2543164", "Arrival"))),
                            ),
                        ),
                )

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        HomeScreen(
                            uiState = state,
                            onEvent = {},
                            onOpenDetail = { type, id, name -> opened = Triple(type, id, name) },
                        )
                    }
                }
            }

            onNodeWithText("Arrival").performClick()
            assertEquals(Triple("movie", "tt2543164", "Arrival"), opened)
        }

    @Test
    fun HP5_clickHidesRingWhileFocused_tabOntoRowShowsRing() =
        runComposeUiTest {
            lateinit var modality: InputModality
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Row One"),
                                status =
                                    RowStatus.Loaded(
                                        listOf(
                                            sampleItem("m1", "Inception"),
                                            sampleItem("m2", "Dune"),
                                        ),
                                    ),
                            ),
                            HomeRow(
                                spec = rowSpec("r2", "Row Two"),
                                status = RowStatus.Loaded(listOf(sampleItem("s1", "Severance", type = "series"))),
                            ),
                        ),
                )

            setContent {
                modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.fillMaxSize().trackInputModality(modality)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            onNodeWithText("Inception").performClick()
            waitForIdle()
            assertFalse(modality.keyboardActive)
            onNodeWithText("Inception")
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, false))

            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            assertTrue(modality.keyboardActive)
            onNodeWithText("Severance")
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))
        }

    @Test
    fun HP6_arrowAndEndKeys_navigateWithinAndAcrossRows() =
        runComposeUiTest {
            val rowOneItems = (1..12).map { sampleItem("m$it", "Movie $it") }
            val rowTwoItems = (1..2).map { sampleItem("s$it", "Show $it", type = "series") }
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(spec = rowSpec("r1", "Row One"), status = RowStatus.Loaded(rowOneItems)),
                            HomeRow(spec = rowSpec("r2", "Row Two"), status = RowStatus.Loaded(rowTwoItems)),
                        ),
                )

            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(900.dp, 700.dp).trackInputModality(modality)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            onNodeWithText("Movie 1").performClick()
            waitForIdle()

            onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            waitForIdle()
            onNodeWithText("Movie 2").assertIsFocused()

            onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            waitForIdle()
            onNodeWithText("Show 2").assertIsFocused()

            onRoot().performKeyInput { pressKey(Key.DirectionUp) }
            waitForIdle()
            onNodeWithText("Movie 2").assertIsFocused()

            onRoot().performKeyInput { pressKey(Key.MoveEnd) }
            waitForIdle()
            onNodeWithText("Movie 12").assertIsDisplayed().assertIsFocused()

            onRoot().performKeyInput { pressKey(Key.DirectionDown) }
            waitForIdle()
            onNodeWithText("Show 2").assertIsFocused()
        }

    @Test
    fun HP7_rowPagingButton_scrollsByOnePage() =
        runComposeUiTest {
            val items = (1..15).map { sampleItem("m$it", "Film $it") }
            val state =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(spec = rowSpec("r1", "Popular - Movies"), status = RowStatus.Loaded(items)),
                        ),
                )

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            onNodeWithText("Film 1").assertIsDisplayed()
            onNodeWithText("Popular - Movies").performMouseInput { moveTo(center) }
            waitForIdle()

            onNodeWithContentDescription("Next items in Popular - Movies").assertIsDisplayed().performClick()
            waitForIdle()

            onNodeWithText("Film 1").assertDoesNotExist()
            onNodeWithText("Film 4").assertIsDisplayed()
        }

    @Test
    fun HP8_emptyViewSeedFailed_emitsRetrySeed() =
        runComposeUiTest {
            val events = mutableListOf<HomeEvent>()
            val state =
                HomeUiState(
                    hasAddons = false,
                    hasCatalogRows = false,
                    seedFailed = true,
                )

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        HomeScreen(
                            uiState = state,
                            onEvent = events::add,
                            onOpenDetail = { _, _, _ -> },
                        )
                    }
                }
            }

            onNodeWithText("Couldn't add Cinemeta. Check your connection.").assertIsDisplayed()
            onNodeWithText("Add Cinemeta").assertIsDisplayed()
            onNodeWithText("Retry").performClick()
            assertEquals(listOf<HomeEvent>(HomeEvent.RetrySeed), events)
        }

    @Test
    fun HP9_offlineBanner_showsWhenOffline() =
        runComposeUiTest {
            val events = mutableListOf<HomeEvent>()
            val state = HomeUiState(offline = true)

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        HomeScreen(
                            uiState = state,
                            onEvent = events::add,
                            onOpenDetail = { _, _, _ -> },
                        )
                    }
                }
            }

            onNodeWithText("Couldn't reach your addons. Check your connection.").assertIsDisplayed()
            onNodeWithText("Retry all").performClick()
            assertEquals(listOf<HomeEvent>(HomeEvent.Refresh), events)
        }

    @Test
    fun HP10_detailPlaceholder_backPopsAndKeepsHomeSelected() =
        runComposeUiTest {
            val currentState =
                HomeUiState(
                    hasAddons = true,
                    hasCatalogRows = true,
                    rows =
                        listOf(
                            HomeRow(
                                spec = rowSpec("r1", "Popular - Movies"),
                                status = RowStatus.Loaded(listOf(sampleItem("tt2543164", "Arrival"))),
                            ),
                        ),
                )

            setContent {
                val navigator = remember { Navigator() }
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        Shell(
                            settings = AppSettings(),
                            navigator = navigator,
                            onSettingsEvent = {},
                            homeContent = { onOpenDetail ->
                                HomeScreen(
                                    uiState = currentState,
                                    onEvent = {},
                                    onOpenDetail = onOpenDetail,
                                )
                            },
                        )
                    }
                }
            }

            onNodeWithText("Arrival").performClick()
            waitForIdle()

            onNodeWithText("Arrival").assertIsDisplayed()
            onNodeWithText("The detail screen arrives with PC05").assertIsDisplayed()
            onNode(navTab("Home")).assertIsSelected()

            onNodeWithText("Back").performClick()
            waitForIdle()

            onNodeWithText("The detail screen arrives with PC05").assertDoesNotExist()
            onNodeWithText("Popular - Movies").assertIsDisplayed()
        }
}
