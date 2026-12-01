package com.drift.stream.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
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

    @Test
    fun UI4_smallWindow_topBar_showsAllSixDestinations() =
        runComposeUiTest {
            var windowWidth by mutableStateOf(640.dp)
            var windowHeight by mutableStateOf(400.dp)

            setContent {
                val navigator = remember { Navigator() }
                DriftTheme(settings = AppSettings(navLayout = NavLayout.TOP_BAR)) {
                    Box(modifier = Modifier.size(width = windowWidth, height = windowHeight)) {
                        Shell(
                            settings = AppSettings(navLayout = NavLayout.TOP_BAR),
                            navigator = navigator,
                            onSettingsEvent = {},
                        )
                    }
                }
            }

            val labels = listOf("Home", "Discover", "Library", "Downloads", "Add-ons", "Settings")
            for (label in labels) {
                onNodeWithContentDescription(label).assertIsDisplayed()
            }

            onNodeWithContentDescription("Search").performClick()
            waitForIdle()
            onNodeWithText("Search").assertIsDisplayed().assertIsFocused()

            onNodeWithContentDescription("Settings").performClick()
            waitForIdle()
            onNodeWithText("Appearance").assertIsDisplayed()

            windowWidth = 960.dp
            windowHeight = 600.dp
            waitForIdle()

            for (label in labels) {
                onNodeWithText(label).assertIsDisplayed()
            }
            onNodeWithText("Search").assertIsDisplayed()
        }

    @Test
    fun UI5_shortWindow_sidebarAndRail_reachAllSixDestinations() =
        runComposeUiTest {
            var currentLayout by mutableStateOf(NavLayout.SIDEBAR)

            setContent {
                val navigator = remember { Navigator() }
                val settings = AppSettings(navLayout = currentLayout)
                DriftTheme(settings = settings) {
                    Box(modifier = Modifier.size(width = 640.dp, height = 400.dp)) {
                        Shell(
                            settings = settings,
                            navigator = navigator,
                            onSettingsEvent = {},
                        )
                    }
                }
            }

            onNodeWithText("Settings").performScrollTo().assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithText("Appearance").assertIsDisplayed()

            currentLayout = NavLayout.ICON_RAIL
            waitForIdle()

            onNodeWithContentDescription("Home").performScrollTo().assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithText("Home — coming soon").assertIsDisplayed()

            onNodeWithContentDescription("Settings").performScrollTo().assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithText("Appearance").assertIsDisplayed()
        }

    @Test
    fun UI6_rail_labelHiddenUntilHovered_thenShown() =
        runComposeUiTest {
            setContent {
                val navigator = remember { Navigator() }
                val settings = AppSettings(navLayout = NavLayout.ICON_RAIL)
                DriftTheme(settings = settings) {
                    Shell(
                        settings = settings,
                        navigator = navigator,
                        onSettingsEvent = {},
                    )
                }
            }

            onNodeWithText("Discover").assertDoesNotExist()
            onNodeWithContentDescription("Discover").assertIsDisplayed()

            onNodeWithContentDescription("Discover").performMouseInput {
                moveTo(center)
            }
            waitForIdle()

            onNodeWithText("Discover").assertIsDisplayed()
        }
}
