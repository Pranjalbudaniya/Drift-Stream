package com.drift.stream.presentation.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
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
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.usecase.SEARCH_DEBOUNCE_MS
import com.drift.stream.domain.usecase.isSearchable
import com.drift.stream.domain.usecase.normalizeSearchQuery
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.navigation.Destination
import com.drift.stream.presentation.navigation.Navigator
import com.drift.stream.presentation.navigation.Route
import com.drift.stream.presentation.navigation.Shell
import com.drift.stream.presentation.navigation.ShellSearchCallbacks
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.trackInputModality
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SearchScreenTest {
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
    fun SR1_twoChars_showsSearchingRowsAfterDebounce_andNotBefore() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            var state by mutableStateOf(SearchUiState())
            setContent {
                LaunchedEffect(state.rawQuery) {
                    val normalized = normalizeSearchQuery(state.rawQuery)
                    if (isSearchable(normalized)) {
                        delay(SEARCH_DEBOUNCE_MS)
                        state =
                            state.copy(
                                normalizedQuery = normalized,
                                phase = SearchPhase.Searching,
                                isSearching = true,
                            )
                    }
                }
                SearchShellHost(
                    uiState = state,
                    onEvent = { event ->
                        if (event is SearchEvent.QueryChanged) {
                            state =
                                state.copy(
                                    rawQuery = event.raw,
                                    normalizedQuery = normalizeSearchQuery(event.raw),
                                )
                        }
                    },
                    fakeImageLoader = fakeImageLoader,
                )
            }
            mainClock.advanceTimeByFrame()

            onNodeWithText("Search").performTextInput("du")
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeBy(SEARCH_DEBOUNCE_MS - DEBOUNCE_MARGIN_MS)
            mainClock.advanceTimeByFrame()
            assertTrue(onAllNodesWithContentDescription("Loading title").fetchSemanticsNodes().isEmpty())

            mainClock.advanceTimeBy(DEBOUNCE_MARGIN_MS * 2)
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            assertTrue(onAllNodesWithContentDescription("Loading title").fetchSemanticsNodes().isNotEmpty())
        }

    @Test
    fun SR2_oneNonCjkChar_showsHintAndSendsNoRequest() =
        runComposeUiTest {
            var requestTriggered = false
            var state by mutableStateOf(SearchUiState())
            setContent {
                SearchShellHost(
                    uiState = state,
                    onEvent = { event ->
                        if (event is SearchEvent.QueryChanged) {
                            val norm = normalizeSearchQuery(event.raw)
                            if (isSearchable(norm)) {
                                requestTriggered = true
                            }
                            state =
                                state.copy(
                                    rawQuery = event.raw,
                                    normalizedQuery = norm,
                                    phase =
                                        when {
                                            norm.isEmpty() -> SearchPhase.Idle
                                            !isSearchable(norm) -> SearchPhase.TooShort
                                            else -> SearchPhase.Searching
                                        },
                                )
                        }
                    },
                    fakeImageLoader = fakeImageLoader,
                )
            }

            onNodeWithText("Search").performTextInput("a")
            mainClock.advanceTimeBy(1_000)
            waitForIdle()

            onNodeWithText("Type at least 2 characters.").assertIsDisplayed()
            assertFalse(requestTriggered)
        }

    @Test
    fun SR3_focusedEmptyFieldWithHistory_showsRecentsPopupNewestFirst() =
        runComposeUiTest {
            val state = SearchUiState(history = listOf("newest", "older", "oldest"))
            setContent {
                SearchShellHost(uiState = state, onEvent = {}, fakeImageLoader = fakeImageLoader)
            }

            onNodeWithText("Search").performClick()
            waitForIdle()

            onNodeWithText("Recent searches").assertIsDisplayed()
            onNodeWithText("Clear all").assertIsDisplayed()
            val top1 = onNodeWithText("newest").assertIsDisplayed().getBoundsInRoot().top
            val top2 = onNodeWithText("older").assertIsDisplayed().getBoundsInRoot().top
            val top3 = onNodeWithText("oldest").assertIsDisplayed().getBoundsInRoot().top
            assertTrue(top1 < top2 && top2 < top3)
        }

    @Test
    fun SR4_clickingRecent_emitsUseRecent() =
        runComposeUiTest {
            val events = mutableListOf<SearchEvent>()
            val state = SearchUiState(history = listOf("inception", "dune"))
            setContent {
                SearchShellHost(uiState = state, onEvent = events::add, fakeImageLoader = fakeImageLoader)
            }

            onNodeWithText("Search").performClick()
            waitForIdle()
            onNodeWithText("dune").performClick()
            waitForIdle()

            assertTrue(SearchEvent.UseRecent("dune") in events)
        }

    @Test
    fun SR5_removeButtonAndClearAll_emitHistoryEvents() =
        runComposeUiTest {
            val events = mutableListOf<SearchEvent>()
            val state = SearchUiState(history = listOf("inception", "dune"))
            setContent {
                SearchShellHost(uiState = state, onEvent = events::add, fakeImageLoader = fakeImageLoader)
            }

            onNodeWithText("Search").performClick()
            waitForIdle()

            onNodeWithContentDescription("Remove inception from recent searches").performClick()
            onNodeWithText("Clear all").performClick()
            waitForIdle()

            assertTrue(SearchEvent.RemoveRecent("inception") in events)
            assertTrue(SearchEvent.ClearHistory in events)
        }

    @Test
    fun SR6_downDownEnterInField_usesSecondRecent() =
        runComposeUiTest {
            val events = mutableListOf<SearchEvent>()
            val state = SearchUiState(history = listOf("inception", "dune", "alien"))
            setContent {
                SearchShellHost(uiState = state, onEvent = events::add, fakeImageLoader = fakeImageLoader)
            }

            onNodeWithText("Search").performClick()
            waitForIdle()
            onNodeWithText("Search").assertIsFocused().performKeyInput {
                pressKey(Key.DirectionDown)
                pressKey(Key.DirectionDown)
                pressKey(Key.Enter)
            }
            waitForIdle()

            assertTrue(SearchEvent.UseRecent("dune") in events)
            onNodeWithText("dune").assertIsDisplayed()
        }

    @Test
    fun SR7_esc_clearsQueryClosesPopupAndShowsDestinationAgain() =
        runComposeUiTest {
            val events = mutableListOf<SearchEvent>()
            var state by mutableStateOf(
                SearchUiState(phase = SearchPhase.NoResults, normalizedQuery = "dune", history = listOf("inception")),
            )
            setContent {
                SearchShellHost(
                    uiState = state,
                    onEvent = {
                        events.add(it)
                        if (it is SearchEvent.ClearQuery) {
                            state = state.copy(rawQuery = "", normalizedQuery = "", phase = SearchPhase.Idle)
                        }
                    },
                    fakeImageLoader = fakeImageLoader,
                )
            }

            onNodeWithText("Search").performClick()
            waitForIdle()
            onNodeWithText("Recent searches").assertIsDisplayed()

            onNodeWithText("Search").performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            onNodeWithText("Recent searches").assertDoesNotExist()
            onNodeWithText("Home Destination Body").assertIsDisplayed()

            onNodeWithText("Search").performClick()
            onNodeWithText("Search").performTextInput("dune")
            waitForIdle()
            onNodeWithText("Home Destination Body").assertDoesNotExist()

            onNodeWithText("dune").performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertTrue(SearchEvent.ClearQuery in events)
            onNodeWithText("Recent searches").assertDoesNotExist()
            onNodeWithText("Home Destination Body").assertIsDisplayed()

            onRoot().performKeyInput { pressKey(Key.Slash) }
            waitForIdle()
            onNodeWithText("Recent searches").assertIsDisplayed()
        }

    @Test
    fun SR8_resultsShowTitledRowPerCatalog_andEnterOnPosterOpensDetailAndEmitsResultOpened() =
        runComposeUiTest {
            val events = mutableListOf<SearchEvent>()
            val movieRow =
                SearchRow(
                    catalog = searchCatalog("top_m", "Popular", "movie"),
                    items = listOf(searchMeta("tt1375666", "Inception", "movie")),
                )
            val seriesRow =
                SearchRow(
                    catalog = searchCatalog("top_s", "Trending", "series"),
                    items = listOf(searchMeta("tt5753856", "Dark", "series")),
                )
            val state =
                SearchUiState(
                    rawQuery = "in",
                    normalizedQuery = "in",
                    phase = SearchPhase.Results,
                    rows = listOf(movieRow, seriesRow),
                )
            setContent {
                SearchShellHost(uiState = state, onEvent = events::add, fakeImageLoader = fakeImageLoader)
            }

            onNodeWithText("Search").performClick()
            onNodeWithText("Search").performTextInput("in")
            waitForIdle()

            onNodeWithText("Popular - Movies").assertIsDisplayed()
            onNodeWithText("Trending - Series").assertIsDisplayed()

            onNodeWithText("in").performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            onNodeWithText("Inception").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()

            assertTrue(SearchEvent.ResultOpened("movie", "tt1375666") in events)
            onNodeWithText("Back").assertIsDisplayed()
        }

    @Test
    fun SR9_noSearchAddons_showsEmptyViewAndOpenAddonsNavigates() =
        runComposeUiTest {
            val state = SearchUiState(rawQuery = "dune", normalizedQuery = "dune", phase = SearchPhase.NoSearchAddons)
            lateinit var navigator: Navigator
            setContent {
                navigator = remember { Navigator(start = Route.TopLevel(Destination.HOME)) }
                SearchShellHost(
                    uiState = state,
                    onEvent = {},
                    navigator = navigator,
                    fakeImageLoader = fakeImageLoader,
                )
            }

            onNodeWithText("Search").performTextInput("dune")
            waitForIdle()

            onNodeWithText("None of your addons supports search").assertIsDisplayed()
            onNodeWithText("Open addons").assertIsDisplayed().performClick()
            waitForIdle()

            assertEquals(Route.TopLevel(Destination.ADDONS), navigator.current)
            onNodeWithText("Addons Destination Body").assertIsDisplayed()
        }

    @Test
    fun SR10_partialFailure_showsCountAndRetry() =
        runComposeUiTest {
            val events = mutableListOf<SearchEvent>()
            val state =
                SearchUiState(
                    rawQuery = "in",
                    normalizedQuery = "in",
                    phase = SearchPhase.Results,
                    isSearching = false,
                    failedCount = 2,
                    rows =
                        listOf(
                            SearchRow(
                                catalog = searchCatalog("top_m", "Popular", "movie"),
                                items = listOf(searchMeta("tt1375666", "Inception", "movie")),
                            ),
                        ),
                )
            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        SearchResults(
                            uiState = state,
                            onEvent = events::add,
                            onOpenDetail = { _, _, _ -> },
                        )
                    }
                }
            }

            onNodeWithText("2 add-ons did not answer.").assertIsDisplayed()
            onNodeWithText("Retry").performClick()
            waitForIdle()

            assertTrue(SearchEvent.Retry in events)
        }
}

private const val IMAGE_W = 100
private const val IMAGE_H = 150
private const val DEBOUNCE_MARGIN_MS = 50L

@Composable
private fun SearchShellHost(
    uiState: SearchUiState,
    onEvent: (SearchEvent) -> Unit,
    fakeImageLoader: ImageLoader,
    navigator: Navigator = remember { Navigator() },
) {
    val modality = remember { InputModality() }
    val callbacks =
        buildSearchCallbacks(
            history = uiState.history,
            onEvent = onEvent,
        )
    CompositionLocalProvider(
        LocalInputModality provides modality,
        LocalPosterImageLoader provides fakeImageLoader,
    ) {
        DriftTheme {
            Box(modifier = Modifier.size(1100.dp, 760.dp).fillMaxSize().trackInputModality(modality)) {
                Shell(
                    settings = AppSettings(),
                    navigator = navigator,
                    onSettingsEvent = {},
                    homeContent = { Text("Home Destination Body") },
                    addonsContent = { Text("Addons Destination Body") },
                    searchCallbacks = callbacks,
                    searchContent = { onOpenDetail, onOpenAddons, onRegisterTabForward ->
                        SearchResults(
                            uiState = uiState,
                            onEvent = onEvent,
                            onOpenDetail = onOpenDetail,
                            onOpenAddons = onOpenAddons,
                            onRegisterTabForward = onRegisterTabForward,
                        )
                    },
                )
            }
        }
    }
}

private fun buildSearchCallbacks(
    history: List<String>,
    onEvent: (SearchEvent) -> Unit,
): ShellSearchCallbacks =
    ShellSearchCallbacks(
        history = history,
        onQueryChanged = { onEvent(SearchEvent.QueryChanged(it)) },
        onSubmit = { onEvent(SearchEvent.Submit) },
        onClear = { onEvent(SearchEvent.ClearQuery) },
        onUseRecent = { onEvent(SearchEvent.UseRecent(it)) },
        onRemoveRecent = { onEvent(SearchEvent.RemoveRecent(it)) },
        onClearHistory = { onEvent(SearchEvent.ClearHistory) },
    )

private fun searchCatalog(
    id: String,
    title: String,
    type: String,
): DiscoverCatalog =
    DiscoverCatalog(
        key = "https://example.com/manifest.json|$type|$id",
        type = type,
        catalogId = id,
        transportUrl = "https://example.com/manifest.json",
        title = title,
        genre = null,
        supportsSkip = false,
    )

private fun searchMeta(
    id: String,
    name: String,
    type: String,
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
        releaseInfo = "2010",
        imdbRating = "8.8",
        genres = emptyList(),
    )
