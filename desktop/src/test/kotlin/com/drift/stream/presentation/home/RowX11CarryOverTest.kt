package com.drift.stream.presentation.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.MouseInjectionScope
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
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
class RowX11CarryOverTest {
    private val fakeImageLoader: ImageLoader =
        ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components {
                add(
                    Fetcher.Factory<Uri> { _, _, _ ->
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
    fun RX1_backPressOnX11_movesRowLeft() =
        runComposeUiTest {
            setContent { TestRowHost(toolkitClassName = X11_TOOLKIT) }
            waitForIdle()

            // First move forward so the row can scroll left toward item 1.
            repeat(SCROLL_REPEATS) {
                onNodeWithText("Film 2").performMouseInput { clickButton(FORWARD_BUTTON_ID) }
            }
            waitForIdle()
            val afterForwardLeft = onNodeWithText("Film 2").getBoundsInRoot().left

            onNodeWithText("Film 2").performMouseInput { clickButton(BACK_BUTTON_ID) }
            waitForIdle()
            val afterBackLeft = onNodeWithText("Film 2").getBoundsInRoot().left

            assertTrue(
                afterBackLeft > afterForwardLeft,
                "Expected Back press to move row left (items shift right): " +
                    "before=$afterForwardLeft after=$afterBackLeft",
            )
        }

    @Test
    fun RX2_forwardPressOnX11_movesRowRight_andConsumesPressAndRelease() =
        runComposeUiTest {
            var pressUnconsumed = true
            var releaseUnconsumed = true
            setContent {
                TestRowHost(
                    toolkitClassName = X11_TOOLKIT,
                    rowFinalObserver =
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    if (event.type == PointerEventType.Press) {
                                        pressUnconsumed = event.changes.any { !it.isConsumed }
                                    } else if (event.type == PointerEventType.Release) {
                                        releaseUnconsumed = event.changes.any { !it.isConsumed }
                                    }
                                }
                            }
                        },
                )
            }
            waitForIdle()

            val initialLeft = onNodeWithText("Film 1").getBoundsInRoot().left
            onNodeWithText("Film 1").performMouseInput { clickButton(FORWARD_BUTTON_ID) }
            waitForIdle()
            val afterLeft = onNodeWithText("Film 1").getBoundsInRoot().left

            assertTrue(
                afterLeft < initialLeft,
                "Expected Forward press to scroll row right (item shifts left): before=$initialLeft after=$afterLeft",
            )
            assertFalse(pressUnconsumed)
            assertFalse(releaseUnconsumed)
        }

    @Test
    fun RX3_nonX11Toolkit_ignoresBackAndForwardPressesWithoutConsuming() =
        runComposeUiTest {
            var pressUnconsumed = false
            setContent {
                TestRowHost(
                    toolkitClassName = "sun.awt.windows.WToolkit",
                    rowFinalObserver =
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    if (event.type == PointerEventType.Press) {
                                        pressUnconsumed = event.changes.any { !it.isConsumed }
                                    }
                                }
                            }
                        },
                )
            }
            waitForIdle()

            val initialLeft = onNodeWithText("Film 1").getBoundsInRoot().left
            onNodeWithText("Film 1").performMouseInput { clickButton(FORWARD_BUTTON_ID) }
            onNodeWithText("Film 1").performMouseInput { clickButton(BACK_BUTTON_ID) }
            waitForIdle()
            val afterLeft = onNodeWithText("Film 1").getBoundsInRoot().left

            assertEquals(initialLeft, afterLeft)
            assertTrue(pressUnconsumed)
        }

    @Test
    fun RX4_pressOutsideRow_isNotConsumedAndDoesNotScrollRow() =
        runComposeUiTest {
            var outsidePressUnconsumed = false
            setContent {
                TestRowHost(
                    toolkitClassName = X11_TOOLKIT,
                    outsideAreaObserver =
                        Modifier.pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    if (event.type == PointerEventType.Press) {
                                        outsidePressUnconsumed = event.changes.any { !it.isConsumed }
                                    }
                                }
                            }
                        },
                )
            }
            waitForIdle()

            val initialLeft = onNodeWithText("Film 1").getBoundsInRoot().left
            onNodeWithTag(OUTSIDE_TAG).performMouseInput { clickButton(FORWARD_BUTTON_ID) }
            waitForIdle()
            val afterLeft = onNodeWithText("Film 1").getBoundsInRoot().left

            assertEquals(initialLeft, afterLeft)
            assertTrue(outsidePressUnconsumed)
        }

    @Test
    fun RX5_isX11Toolkit_matchesOnlyXToolkit() {
        assertTrue(isX11Toolkit("sun.awt.X11.XToolkit"))
        assertFalse(isX11Toolkit("sun.awt.windows.WToolkit"))
        assertFalse(isX11Toolkit("sun.lwawt.macosx.LWCToolkit"))
        assertFalse(isX11Toolkit(""))
    }

    @androidx.compose.runtime.Composable
    private fun TestRowHost(
        toolkitClassName: String,
        rowFinalObserver: Modifier = Modifier,
        outsideAreaObserver: Modifier = Modifier,
    ) {
        val modality = remember { InputModality() }
        val items = remember { (1..ITEMS_COUNT).map { i -> sampleItem("m$i", "Film $i") } }
        val state =
            HomeUiState(
                hasAddons = true,
                hasCatalogRows = true,
                rows =
                    listOf(
                        HomeRow(
                            spec =
                                HomeRowSpec(
                                    key = "r1",
                                    title = "Row One",
                                    transportUrl = "https://example.com/manifest.json",
                                    type = "movie",
                                    catalogId = "r1",
                                ),
                            status = RowStatus.Loaded(items),
                        ),
                    ),
            )
        CompositionLocalProvider(
            LocalInputModality provides modality,
            LocalPosterImageLoader provides fakeImageLoader,
            LocalToolkitClassName provides toolkitClassName,
        ) {
            DriftTheme {
                Column(modifier = Modifier.size(TEST_W.dp, TEST_H.dp).trackInputModality(modality)) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(OUTSIDE_H.dp)
                                .testTag(OUTSIDE_TAG)
                                .then(outsideAreaObserver),
                    )
                    Box(modifier = Modifier.fillMaxWidth().weight(1f).then(rowFinalObserver)) {
                        HomeScreen(
                            uiState = state,
                            onEvent = {},
                            onOpenDetail = { _, _, _ -> },
                        )
                    }
                }
            }
        }
    }

    private fun sampleItem(
        id: String,
        name: String,
    ): MetaPreview =
        MetaPreview(
            id = id,
            type = "movie",
            name = name,
            poster = null,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = "2024",
            imdbRating = "8.0",
            genres = emptyList(),
        )

    private fun MouseInjectionScope.clickButton(buttonId: Int) {
        val button = MouseButton(buttonId)
        moveTo(center)
        press(button)
        release(button)
    }

    private companion object {
        const val X11_TOOLKIT = "sun.awt.X11.XToolkit"
        const val OUTSIDE_TAG = "outside_row_area"
        const val BACK_BUTTON_ID = 3
        const val FORWARD_BUTTON_ID = 4
        const val SCROLL_REPEATS = 4
        const val ITEMS_COUNT = 12
        const val TEST_W = 800
        const val TEST_H = 560
        const val OUTSIDE_H = 60
        const val IMAGE_W = 100
        const val IMAGE_H = 150
    }
}
