package com.drift.stream.presentation.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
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
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HomeRowScrollTest {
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

    private fun SemanticsNodeInteractionsProvider.assertTextNotDisplayed(text: String) {
        val matches = onAllNodesWithText(text).fetchSemanticsNodes()
        if (matches.isNotEmpty()) {
            onNodeWithText(text).assertIsNotDisplayed()
        }
    }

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
            releaseInfo = "2024",
            imdbRating = "8.1",
            genres = emptyList(),
        )

    private fun singleRowState(count: Int = 15): HomeUiState {
        val items = (1..count).map { sampleItem("m$it", "Film $it") }
        return HomeUiState(
            hasAddons = true,
            hasCatalogRows = true,
            rows = listOf(HomeRow(spec = rowSpec("r1", "Popular - Movies"), status = RowStatus.Loaded(items))),
        )
    }

    @Test
    fun RS1_horizontalScroll_movesFirstVisibleCardForward() =
        runComposeUiTest {
            val state = singleRowState()
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp).trackInputModality(modality)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            onNodeWithText("Film 1").assertIsDisplayed()
            onNodeWithText("Film 2").performMouseInput {
                moveTo(center)
                scroll(8f, ScrollWheel.Horizontal)
            }
            waitForIdle()

            assertTextNotDisplayed("Film 1")
            onNodeWithText("Film 5").assertIsDisplayed()
        }

    @Test
    fun RS2_shiftPlusVerticalWheel_movesRowForward() =
        runComposeUiTest {
            val state = singleRowState()
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp).trackInputModality(modality)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            onNodeWithText("Film 1").assertIsDisplayed()
            onRoot().performKeyInput { keyDown(Key.ShiftLeft) }
            onNodeWithText("Film 2").performMouseInput {
                moveTo(center)
                scroll(3f, ScrollWheel.Vertical)
            }
            onRoot().performKeyInput { keyUp(Key.ShiftLeft) }
            waitForIdle()

            assertTextNotDisplayed("Film 1")
            onNodeWithText("Film 5").assertIsDisplayed()
        }

    @Test
    fun RS3_plainVerticalWheel_doesNotMoveRowAndScrollsPage() =
        runComposeUiTest {
            val rows =
                (1..4).map { r ->
                    val items = (1..10).map { c -> sampleItem("r${r}_$c", "R$r Film $c") }
                    HomeRow(spec = rowSpec("r$r", "Row $r"), status = RowStatus.Loaded(items))
                }
            val state = HomeUiState(hasAddons = true, hasCatalogRows = true, rows = rows)

            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp).trackInputModality(modality)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            val beforeBounds = onNodeWithText("R1 Film 1").getBoundsInRoot()
            onNodeWithText("R1 Film 2").performMouseInput {
                moveTo(center)
                scroll(1f, ScrollWheel.Vertical)
            }
            waitForIdle()

            val afterBounds = onNodeWithText("R1 Film 1").getBoundsInRoot()
            assertEquals(beforeBounds.left, afterBounds.left)
            assertTrue(
                afterBounds.top < beforeBounds.top,
                "Expected page to scroll vertically, beforeTop=${beforeBounds.top}, afterTop=${afterBounds.top}",
            )
        }

    @Test
    fun RS4_negativeHorizontalScroll_movesRowBack() =
        runComposeUiTest {
            val state = singleRowState()
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp).trackInputModality(modality)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            onNodeWithText("Film 1").assertIsDisplayed()
            onNodeWithText("Film 2").performMouseInput {
                moveTo(center)
                scroll(8f, ScrollWheel.Horizontal)
            }
            waitForIdle()
            assertTextNotDisplayed("Film 1")

            onNodeWithText("Film 4").performMouseInput {
                moveTo(center)
                scroll(-8f, ScrollWheel.Horizontal)
            }
            waitForIdle()
            onNodeWithText("Film 1").assertIsDisplayed()
        }

    @Test
    fun RS5_mouseDrag_movesRowAndDoesNotOpenDetail() =
        runComposeUiTest {
            val state = singleRowState()
            var opened = 0
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp).trackInputModality(modality)) {
                            HomeScreen(
                                uiState = state,
                                onEvent = {},
                                onOpenDetail = { _, _, _ -> opened++ },
                            )
                        }
                    }
                }
            }

            onNodeWithText("Film 1").assertIsDisplayed()
            onNodeWithText("Film 3").performMouseInput {
                moveTo(center)
                press(MouseButton.Primary)
                moveBy(Offset(-100f, 0f))
                moveBy(Offset(-100f, 0f))
                moveBy(Offset(-100f, 0f))
                release(MouseButton.Primary)
            }
            waitForIdle()

            assertEquals(0, opened)
            assertTextNotDisplayed("Film 1")
            onNodeWithText("Film 5").assertIsDisplayed()
        }

    @Test
    fun RS6_clickWithoutDrag_opensDetail() =
        runComposeUiTest {
            val state = singleRowState()
            val opened = mutableListOf<String>()
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp).trackInputModality(modality)) {
                            HomeScreen(
                                uiState = state,
                                onEvent = {},
                                onOpenDetail = { _, id, _ -> opened.add(id) },
                            )
                        }
                    }
                }
            }

            onNodeWithText("Film 2").performClick()
            waitForIdle()

            assertEquals(listOf("m2"), opened)
        }

    @Test
    fun RS7_pagingButtonsAndKeys_workAlongsideScrollAndDragModifiers() =
        runComposeUiTest {
            val state = singleRowState()
            setContent {
                val modality = remember { InputModality() }
                CompositionLocalProvider(
                    LocalInputModality provides modality,
                    LocalPosterImageLoader provides fakeImageLoader,
                ) {
                    DriftTheme {
                        Box(modifier = Modifier.size(800.dp, 500.dp).trackInputModality(modality)) {
                            HomeScreen(uiState = state, onEvent = {}, onOpenDetail = { _, _, _ -> })
                        }
                    }
                }
            }

            onNodeWithText("Film 1").performClick()
            waitForIdle()
            onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            waitForIdle()
            onNodeWithText("Film 2").assertIsFocused()

            onRoot().performKeyInput { pressKey(Key.MoveEnd) }
            waitForIdle()
            onNodeWithText("Film 15").assertIsDisplayed().assertIsFocused()

            onNodeWithText("Popular - Movies").performMouseInput { moveTo(center) }
            waitForIdle()
            onNodeWithContentDescription("Previous items in Popular - Movies").assertIsDisplayed().performClick()
            waitForIdle()
            assertTextNotDisplayed("Film 15")
            onNodeWithText("Film 9").assertIsDisplayed()
        }
}
