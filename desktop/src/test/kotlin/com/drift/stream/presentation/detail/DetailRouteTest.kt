package com.drift.stream.presentation.detail

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.theme.DriftTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.awt.Color

@OptIn(ExperimentalTestApi::class)
class DetailRouteTest {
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

    private fun sampleMeta(type: String = "series") =
        MetaDetail(
            id = "tt1",
            type = type,
            name = "Arrival",
            poster = null,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = "A linguist works with the military to communicate with alien lifeforms.",
            releaseInfo = "2016",
            released = "2016-11-11",
            runtime = "116 min",
            imdbRating = "7.9",
            genres = listOf("Drama", "Sci-Fi"),
            cast = emptyList(),
            directors = emptyList(),
            country = null,
            language = null,
            website = null,
            links = emptyList(),
            trailers = emptyList(),
            videos =
                if (type == "series") {
                    listOf(Video("tt1:1:4", "Episode 4", "2016-11-11", 1, 4, null, null))
                } else {
                    emptyList()
                },
            defaultVideoId = null,
        )

    @Test
    fun DR1_loading_showsIndicator() =
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        DetailScreen(
                            titleFallback = "Arrival",
                            uiState = DetailUiState.Loading,
                            onEvent = {},
                            onBack = {},
                            snackbarHostState = remember { SnackbarHostState() },
                        )
                    }
                }
            }

            onNodeWithContentDescription("Loading title details").assertIsDisplayed()
            onNodeWithText("Back").assertIsDisplayed()
            onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()
        }

    @Test
    fun DR2_error_showsRetryWhichEmitsRetry() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        DetailScreen(
                            titleFallback = "Arrival",
                            uiState = DetailUiState.Error(AppError.Network),
                            onEvent = { events.add(it) },
                            onBack = {},
                            snackbarHostState = remember { SnackbarHostState() },
                        )
                    }
                }
            }

            onNodeWithText("Arrival").assertIsDisplayed()
            onNodeWithText("No connection. Check your internet and try again.").assertIsDisplayed()
            onNodeWithText("Retry").assertIsDisplayed().performClick()
            waitForIdle()
            assertEquals(listOf(DetailEvent.Retry), events)
        }

    @Test
    fun DR3_content_showsNameDescriptionAndPrimaryLabel() =
        runComposeUiTest {
            val meta = sampleMeta(type = "series")
            val state =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    seasons = listOf(SeasonGroup(1, meta.videos)),
                    selectedSeason = 1,
                    primaryPlay =
                        PrimaryPlayState.Ready(
                            intent = PlayIntent.Resume("tt1:1:4", 1, 4, 20_000L, 60_000L),
                            targetVideoId = "tt1:1:4",
                        ),
                )

            setContent {
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        DetailScreen(
                            titleFallback = "Arrival",
                            uiState = state,
                            onEvent = {},
                            onBack = {},
                            snackbarHostState = remember { SnackbarHostState() },
                        )
                    }
                }
            }

            onNodeWithText("Arrival").assertIsDisplayed()
            onNodeWithText("2016 · 7.9 · 116 min · Drama, Sci-Fi").assertIsDisplayed()
            onNodeWithText("1 season · 1 episode").assertIsDisplayed()
            onNodeWithText("A linguist works with the military to communicate with alien lifeforms.")
                .assertIsDisplayed()
            onNodeWithText("Resume S1 E4").assertIsDisplayed()
            onNodeWithText("Season 1").assertIsDisplayed()
            onNodeWithText("E4 · Episode 4").assertIsDisplayed()
        }

    @Test
    fun DR4_primaryButtonEmitsPlayMain_andDialogOkEmitsDismissStreamsSheet() =
        runComposeUiTest {
            val events = mutableListOf<DetailEvent>()
            val meta = sampleMeta(type = "movie")
            val baseContent =
                DetailUiState.Content(
                    meta = meta,
                    source = MetaSource.FRESH,
                    primaryPlay =
                        PrimaryPlayState.Ready(
                            intent = PlayIntent.Start,
                            targetVideoId = "tt1",
                        ),
                )

            setContent {
                var state by remember { mutableStateOf(baseContent) }
                CompositionLocalProvider(LocalPosterImageLoader provides fakeImageLoader) {
                    DriftTheme {
                        DetailScreen(
                            titleFallback = "Arrival",
                            uiState = state,
                            onEvent = { event ->
                                events.add(event)
                                when (event) {
                                    DetailEvent.PlayMain -> {
                                        state =
                                            state.copy(
                                                showStreamsSheet = true,
                                                streamsSheetVideoId = state.activeVideoId,
                                            )
                                    }

                                    DetailEvent.DismissStreamsSheet -> {
                                        state =
                                            state.copy(
                                                showStreamsSheet = false,
                                                streamsSheetVideoId = null,
                                            )
                                    }

                                    else -> {}
                                }
                            },
                            onBack = {},
                            snackbarHostState = remember { SnackbarHostState() },
                        )
                    }
                }
            }

            onNodeWithText("Play").performClick()
            waitForIdle()
            onNodeWithText("The streams list arrives with PC05c").assertIsDisplayed()
            onNodeWithText("Target video: tt1").assertIsDisplayed()

            onNodeWithText("OK").performClick()
            waitForIdle()
            onNodeWithText("The streams list arrives with PC05c").assertDoesNotExist()
            assertEquals(listOf(DetailEvent.PlayMain, DetailEvent.DismissStreamsSheet), events)
        }
}
