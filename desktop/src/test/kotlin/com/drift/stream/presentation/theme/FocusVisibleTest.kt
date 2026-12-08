package com.drift.stream.presentation.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.presentation.navigation.Destination
import com.drift.stream.presentation.navigation.FocusRingVisible
import com.drift.stream.presentation.navigation.Navigator
import com.drift.stream.presentation.navigation.Route
import com.drift.stream.presentation.navigation.Shell
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FocusVisibleTest {
    private fun navTab(label: String): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and
            (hasText(label) or hasContentDescription(label))

    @Test
    fun FV1_focusRingVisible_coversAllEightCombinations() {
        assertFalse(focusRingVisible(focused = false, textInput = false, keyboardActive = false))
        assertFalse(focusRingVisible(focused = false, textInput = false, keyboardActive = true))
        assertFalse(focusRingVisible(focused = false, textInput = true, keyboardActive = false))
        assertFalse(focusRingVisible(focused = false, textInput = true, keyboardActive = true))
        assertFalse(focusRingVisible(focused = true, textInput = false, keyboardActive = false))
        assertTrue(focusRingVisible(focused = true, textInput = false, keyboardActive = true))
        assertTrue(focusRingVisible(focused = true, textInput = true, keyboardActive = false))
        assertTrue(focusRingVisible(focused = true, textInput = true, keyboardActive = true))
    }

    @Test
    fun FV2_unhostedDefault_focusedNavItem_showsFocusRing() =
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

            onNode(navTab("Discover")).performClick()
            waitForIdle()
            onNode(navTab("Discover"))
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))
        }

    @Test
    fun FV3_hosted_clickingNavItem_hidesRingWhileFocusedAndSelected() =
        runComposeUiTest {
            lateinit var modality: InputModality
            lateinit var navigator: Navigator
            setContent {
                modality = remember { InputModality() }
                navigator = remember { Navigator() }
                HostedShell(
                    modality = modality,
                    settings = AppSettings(),
                    navigator = navigator,
                )
            }

            onNode(navTab("Discover")).performClick()
            waitForIdle()

            assertFalse(modality.keyboardActive)
            assertEquals(Route.TopLevel(Destination.DISCOVER), navigator.current)
            onNode(navTab("Discover"))
                .assertIsSelected()
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, false))
        }

    @Test
    fun FV4_hosted_tabShowsRing_thenMousePressHidesRing() =
        runComposeUiTest {
            lateinit var modality: InputModality
            setContent {
                modality = remember { InputModality() }
                val navigator = remember { Navigator() }
                HostedShell(
                    modality = modality,
                    settings = AppSettings(),
                    navigator = navigator,
                )
            }

            onNode(navTab("Home")).performClick()
            waitForIdle()

            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            assertTrue(modality.keyboardActive)
            onNode(navTab("Discover"))
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))

            onNode(navTab("Library")).performClick()
            waitForIdle()
            assertFalse(modality.keyboardActive)
            onNode(navTab("Library"))
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, false))
        }

    @Test
    fun FV5_hosted_clickingSearchField_showsRingEvenInMouseModality() =
        runComposeUiTest {
            lateinit var modality: InputModality
            setContent {
                modality = remember { InputModality() }
                val navigator = remember { Navigator() }
                HostedShell(
                    modality = modality,
                    settings = AppSettings(),
                    navigator = navigator,
                )
            }

            onNodeWithText("Search").performClick()
            waitForIdle()

            assertFalse(modality.keyboardActive)
            onNodeWithText("Search").assertIsFocused()
            onNode(
                hasAnyDescendant(hasText("Search")) and
                    SemanticsMatcher.keyIsDefined(FocusRingVisible),
            ).assert(SemanticsMatcher.expectValue(FocusRingVisible, true))
        }

    @Test
    fun FV6_hostedIconRail_clickHidesLabelAfterExit_tabShowsLabel() =
        runComposeUiTest {
            lateinit var modality: InputModality
            setContent {
                modality = remember { InputModality() }
                val navigator = remember { Navigator() }
                HostedShell(
                    modality = modality,
                    settings = AppSettings(navLayout = NavLayout.ICON_RAIL),
                    navigator = navigator,
                )
            }

            onNode(navTab("Discover")).performMouseInput {
                moveTo(center)
                click()
                moveTo(Offset(right + 100f, bottom + 100f))
            }
            mainClock.advanceTimeBy(1_000L)
            waitForIdle()

            onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText("Discover"))
                .assertDoesNotExist()
            onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasContentDescription("Discover"),
            ).assertIsDisplayed()
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, false))

            onNode(navTab("Home")).performMouseInput {
                moveTo(center)
                click()
                moveTo(Offset(right + 100f, bottom + 100f))
            }
            waitForIdle()

            onRoot().performKeyInput { pressKey(Key.Tab) }
            mainClock.advanceTimeBy(1_000L)
            waitForIdle()

            onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText("Discover"))
                .assertIsDisplayed()
                .assertIsFocused()
                .assert(SemanticsMatcher.expectValue(FocusRingVisible, true))
            onNode(
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasContentDescription("Discover"),
            ).assertDoesNotExist()
        }

    @Test
    fun FV7_trackInputModality_consumesNothing_ctrlFAndClicksWork() =
        runComposeUiTest {
            lateinit var modality: InputModality
            lateinit var navigator: Navigator
            setContent {
                modality = remember { InputModality() }
                navigator = remember { Navigator() }
                HostedShell(
                    modality = modality,
                    settings = AppSettings(),
                    navigator = navigator,
                )
            }

            onNode(navTab("Discover")).performClick()
            waitForIdle()
            assertEquals(Route.TopLevel(Destination.DISCOVER), navigator.current)

            onRoot().performKeyInput {
                withKeyDown(Key.CtrlLeft) {
                    pressKey(Key.F)
                }
            }
            waitForIdle()
            onNodeWithText("Search").assertIsFocused()
            assertTrue(modality.keyboardActive)
        }
}

@Composable
private fun HostedShell(
    modality: InputModality,
    settings: AppSettings,
    navigator: Navigator,
) {
    CompositionLocalProvider(LocalInputModality provides modality) {
        Box(modifier = Modifier.fillMaxSize().trackInputModality(modality)) {
            DriftTheme(settings = settings) {
                Shell(
                    settings = settings,
                    navigator = navigator,
                    onSettingsEvent = {},
                )
            }
        }
    }
}
