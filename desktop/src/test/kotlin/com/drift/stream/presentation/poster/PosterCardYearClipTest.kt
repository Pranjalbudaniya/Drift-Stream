package com.drift.stream.presentation.poster

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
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
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PosterCardYearClipTest {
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

    @Test
    fun YD1_yearFirstDigit_leftmostColumnsRenderUnclipped() =
        runComposeUiTest {
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
                        Surface {
                            Box(modifier = Modifier.padding(16.dp)) {
                                PosterCard(
                                    model =
                                        PosterCardModel(
                                            id = "y1",
                                            title = "Sample Film",
                                            posterUrl = null,
                                            shape = PosterShape.POSTER,
                                            releaseInfo = "2026",
                                            rating = "8.1",
                                        ),
                                    onClick = {},
                                )
                            }
                        }
                    }
                }
            }

            waitForIdle()
            val cardBounds = onNodeWithText("Sample Film").getBoundsInRoot()
            val pixelMap = onRoot().captureToImage().toPixelMap()
            val leftPx = floor(with(density) { cardBounds.left.toPx() }).toInt().coerceAtLeast(0)
            val bottomPx = ceil(with(density) { cardBounds.bottom.toPx() }).toInt().coerceAtMost(pixelMap.height - 1)
            val bandTop = (bottomPx - 5).coerceAtLeast(0)

            var leftmostColPixels = 0
            for (x in leftPx..(leftPx + 1).coerceAtMost(pixelMap.width - 1)) {
                for (y in bandTop..bottomPx) {
                    if (pixelMap[x, y].luminance() > 0.15f) {
                        leftmostColPixels++
                    }
                }
            }

            assertTrue(
                leftmostColPixels > 0,
                "Expected visible pixels for bottom-left of '2' in columns [$leftPx..${leftPx + 1}], " +
                    "rows [$bandTop..$bottomPx], found $leftmostColPixels",
            )
        }
}
