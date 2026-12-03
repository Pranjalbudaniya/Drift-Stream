package com.drift.stream.presentation.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.presentation.settings.SettingsEvent
import com.drift.stream.presentation.theme.DriftTheme
import org.junit.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ShellUiTest {
    @Test
    fun UI1_sidebar_clickingADestination_showsItsScreen() =
        runComposeUiTest {
            setContent {
                val navigator = remember { Navigator() }
                DriftTheme {
                    Shell(
                        settings = AppSettings(),
                        navigator = navigator,
                        onSettingsEvent = {},
                    )
                }
            }

            onNodeWithText("Home — coming soon").assertIsDisplayed()

            onNodeWithText("Discover").performClick()
            waitForIdle()
            onNodeWithText("Discover — coming soon").assertIsDisplayed()

            onNodeWithText("Settings").performClick()
            waitForIdle()
            onNodeWithText("Appearance").assertIsDisplayed()
        }

    @Test
    fun UI2_changingTheLayoutSetting_switchesTheShellWithoutRestart() =
        runComposeUiTest {
            var latestLayout = NavLayout.SIDEBAR

            setContent {
                var settings by remember { mutableStateOf(AppSettings(navLayout = NavLayout.SIDEBAR)) }
                val navigator = remember { Navigator() }
                DriftTheme(settings = settings) {
                    Shell(
                        settings = settings,
                        navigator = navigator,
                        onSettingsEvent = { event ->
                            if (event is SettingsEvent.SelectLayout) {
                                latestLayout = event.layout
                                settings = settings.copy(navLayout = event.layout)
                            }
                        },
                    )
                }
            }

            onNodeWithText("Settings").performClick()
            waitForIdle()
            onNodeWithText("Appearance").assertIsDisplayed()
            onNodeWithText("Discover").assertIsDisplayed()

            onNodeWithText("Top bar").performClick()
            waitForIdle()
            assertEquals(NavLayout.TOP_BAR, latestLayout)
            onNodeWithText("Appearance").assertIsDisplayed()
            onNodeWithText("Discover").assertIsDisplayed()

            onNodeWithText("Icon rail").performClick()
            waitForIdle()
            assertEquals(NavLayout.ICON_RAIL, latestLayout)
            onNodeWithText("Appearance").assertIsDisplayed()
            onNodeWithContentDescription("Discover").assertIsDisplayed()
            onNodeWithText("Discover").assertDoesNotExist()
        }

    @Test
    fun UI3_searchShortcuts_focusSearchField() =
        runComposeUiTest {
            setContent {
                val navigator = remember { Navigator() }
                DriftTheme {
                    Shell(
                        settings = AppSettings(),
                        navigator = navigator,
                        onSettingsEvent = {},
                    )
                }
            }

            onNodeWithText("Discover").performClick()
            waitForIdle()

            onRoot().performKeyInput { pressKey(Key.Slash) }
            waitForIdle()
            onNodeWithText("Search").assertIsFocused()

            onNodeWithText("Search").performTextInput("a/b")
            waitForIdle()
            onNodeWithText("a/b").assertIsDisplayed()

            onNodeWithText("Library").performClick()
            waitForIdle()

            onRoot().performKeyInput {
                withKeyDown(Key.CtrlLeft) {
                    pressKey(Key.F)
                }
            }
            waitForIdle()
            onNodeWithText("a/b").assertIsFocused()
        }
}
