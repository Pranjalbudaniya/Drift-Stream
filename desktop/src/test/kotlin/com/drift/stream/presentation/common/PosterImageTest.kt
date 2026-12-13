package com.drift.stream.presentation.common

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import coil3.ColorImage
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.Uri
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import com.drift.stream.presentation.theme.DriftTheme
import org.junit.Test
import java.awt.Color
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PosterImageTest {
    private val imageRoleMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Image)

    private fun fakeImageLoader(
        succeed: Boolean,
        onFetch: () -> Unit = {},
    ): ImageLoader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components {
                add(
                    Fetcher.Factory<Uri> { data, _, _ ->
                        Fetcher {
                            onFetch()
                            if (succeed) {
                                ImageFetchResult(
                                    image = ColorImage(color = Color.BLUE.rgb, width = 100, height = 150),
                                    isSampled = false,
                                    dataSource = DataSource.MEMORY,
                                )
                            } else {
                                error("Simulated image load failure for $data")
                            }
                        }
                    },
                )
            }.build()

    @Test
    fun PI1_success_showsImageNode() =
        runComposeUiTest {
            var fetches = 0
            val loader = fakeImageLoader(succeed = true, onFetch = { fetches++ })
            setContent {
                DriftTheme {
                    PosterImage(
                        url = "https://example.invalid/arrival.jpg",
                        name = "Arrival",
                        modifier = Modifier.size(120.dp, 180.dp),
                        imageLoader = loader,
                    )
                }
            }

            waitForIdle()
            assertEquals(1, fetches)
            onNode(imageRoleMatcher).assertIsDisplayed()
            onNodeWithContentDescription("Arrival").assertIsDisplayed()
            onNodeWithText("A").assertDoesNotExist()
            loader.shutdown()
        }

    @Test
    fun PI2_error_showsLetterTile() =
        runComposeUiTest {
            var fetches = 0
            val loader = fakeImageLoader(succeed = false, onFetch = { fetches++ })
            setContent {
                DriftTheme {
                    PosterImage(
                        url = "https://example.invalid/broken.jpg",
                        name = "Dune",
                        modifier = Modifier.size(120.dp, 180.dp),
                        imageLoader = loader,
                    )
                }
            }

            waitForIdle()
            assertEquals(1, fetches)
            onNode(imageRoleMatcher).assertDoesNotExist()
            onNodeWithText("D").assertIsDisplayed()
            loader.shutdown()
        }

    @Test
    fun PI3_nullUrl_showsLetterTile() =
        runComposeUiTest {
            var fetches = 0
            val loader = fakeImageLoader(succeed = true, onFetch = { fetches++ })
            setContent {
                DriftTheme {
                    PosterImage(
                        url = null,
                        name = "Inception",
                        modifier = Modifier.size(120.dp, 180.dp),
                        imageLoader = loader,
                    )
                }
            }

            waitForIdle()
            assertEquals(0, fetches)
            onNode(imageRoleMatcher).assertDoesNotExist()
            onNodeWithText("I").assertIsDisplayed()
            loader.shutdown()
        }
}
