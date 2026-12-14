package com.drift.stream.presentation.poster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.common.LocalPosterImageLoader
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.InputModality
import com.drift.stream.presentation.theme.LocalInputModality
import org.junit.After
import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PosterBadgesTest {
    private val fakeImageLoader: ImageLoader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components {
                add(
                    Fetcher.Factory<Uri> { _, _, _ ->
                        Fetcher {
                            ImageFetchResult(
                                image = ColorImage(color = Color.GRAY.rgb, width = IMAGE_W, height = IMAGE_H),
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
    fun PK1_watchedBadgeRenders_andDoesNotShiftCaptionBounds() =
        runComposeUiTest {
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
                        Surface {
                            Row(
                                modifier = Modifier.padding(DriftTheme.spacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(DriftTheme.spacing.lg),
                            ) {
                                PosterCard(
                                    model =
                                        PosterCardModel(
                                            id = "plain",
                                            title = "Plain Title",
                                            posterUrl = null,
                                            shape = PosterShape.POSTER,
                                            releaseInfo = "2026",
                                            rating = "8.1",
                                        ),
                                    onClick = {},
                                )
                                PosterCard(
                                    model =
                                        PosterCardModel(
                                            id = "watched",
                                            title = "Watched Title",
                                            posterUrl = null,
                                            shape = PosterShape.POSTER,
                                            releaseInfo = "2026",
                                            rating = "8.1",
                                            mark = PosterMark.WATCHED,
                                        ),
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }

            onNodeWithContentDescription("Watched", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("Watching", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithContentDescription("In watchlist", useUnmergedTree = true).assertDoesNotExist()

            val plainTitleBounds = onNodeWithText("Plain Title", useUnmergedTree = true).getBoundsInRoot()
            val watchedTitleBounds = onNodeWithText("Watched Title", useUnmergedTree = true).getBoundsInRoot()
            assertEquals(plainTitleBounds.top, watchedTitleBounds.top)
            assertEquals(plainTitleBounds.bottom, watchedTitleBounds.bottom)
        }

    @Test
    fun PK2_watchingBadgeRenders() =
        runComposeUiTest {
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
                        Surface {
                            PosterCard(
                                model =
                                    PosterCardModel(
                                        id = "watching",
                                        title = "Watching Title",
                                        posterUrl = null,
                                        shape = PosterShape.POSTER,
                                        mark = PosterMark.WATCHING,
                                    ),
                                onClick = {},
                            )
                        }
                    }
                }
            }

            onNodeWithContentDescription("Watching", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("Watched", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithContentDescription("In watchlist", useUnmergedTree = true).assertDoesNotExist()
        }

    @Test
    fun PK3_watchlistBadgeRenders() =
        runComposeUiTest {
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
                        Surface {
                            PosterCard(
                                model =
                                    PosterCardModel(
                                        id = "watchlist",
                                        title = "Watchlist Title",
                                        posterUrl = null,
                                        shape = PosterShape.POSTER,
                                        inWatchlist = true,
                                        mark = PosterMark.WATCHED,
                                    ),
                                onClick = {},
                            )
                        }
                    }
                }
            }

            onNodeWithContentDescription("In watchlist", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("Watched", useUnmergedTree = true).assertIsDisplayed()
        }

    private companion object {
        const val IMAGE_W = 100
        const val IMAGE_H = 150
    }
}
