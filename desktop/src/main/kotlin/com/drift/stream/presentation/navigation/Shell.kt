package com.drift.stream.presentation.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.settings.SettingsEvent
import com.drift.stream.presentation.settings.SettingsScreen
import com.drift.stream.presentation.theme.DriftTheme

@Composable
fun Shell(
    settings: AppSettings,
    navigator: Navigator,
    onSettingsEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    addonsContent: @Composable (onTextInputFocusChange: (Boolean) -> Unit) -> Unit = {
        PlaceholderScreen(destination = Destination.ADDONS)
    },
) {
    val stack by navigator.stack.collectAsState()
    val currentRoute = stack.last()
    val selectedDestination =
        stack
            .asReversed()
            .firstNotNullOfOrNull { (it as? Route.TopLevel)?.destination }
            ?: Destination.HOME
    val spec = remember(settings.navLayout) { shellSpec(settings.navLayout) }
    var searchQuery by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var childTextInputFocused by remember { mutableStateOf(false) }
    var compactSearchOpen by remember { mutableStateOf(false) }
    var pendingSearchFocus by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    val layoutState =
        ShellLayoutState(
            destinations = spec.destinations,
            selected = selectedDestination,
            searchQuery = searchQuery,
            searchFocusRequester = searchFocusRequester,
            compactSearchOpen = compactSearchOpen,
            pendingSearchFocus = pendingSearchFocus,
        )

    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .searchShortcut(
                    searchFocused = searchFocused || childTextInputFocused,
                    onTriggerSearch = {
                        compactSearchOpen = true
                        pendingSearchFocus = true
                    },
                ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (spec.placement) {
                NavPlacement.LEFT -> {
                    SidebarLayout(
                        state = layoutState,
                        onSelect = navigator::navigateTop,
                        onSearchQueryChange = { searchQuery = it },
                        onSearchFocusChange = { searchFocused = it },
                        onSearchFocusHandled = { pendingSearchFocus = false },
                    ) {
                        ShellRouteContent(
                            route = currentRoute,
                            settings = settings,
                            onSettingsEvent = onSettingsEvent,
                            addonsContent = addonsContent,
                            onChildTextInputFocusChange = { childTextInputFocused = it },
                            onBack = { navigator.pop() },
                        )
                    }
                }

                NavPlacement.TOP -> {
                    TopBarLayout(
                        state = layoutState,
                        onSelect = navigator::navigateTop,
                        onSearchQueryChange = { searchQuery = it },
                        onSearchFocusChange = { searchFocused = it },
                        onOpenCompactSearch = {
                            compactSearchOpen = true
                            pendingSearchFocus = true
                        },
                        onCloseCompactSearch = {
                            compactSearchOpen = false
                            searchFocused = false
                            pendingSearchFocus = false
                        },
                        onSearchFocusHandled = { pendingSearchFocus = false },
                    ) {
                        ShellRouteContent(
                            route = currentRoute,
                            settings = settings,
                            onSettingsEvent = onSettingsEvent,
                            addonsContent = addonsContent,
                            onChildTextInputFocusChange = { childTextInputFocused = it },
                            onBack = { navigator.pop() },
                        )
                    }
                }

                NavPlacement.LEFT_RAIL -> {
                    IconRailLayout(
                        state = layoutState,
                        onSelect = navigator::navigateTop,
                        onSearchQueryChange = { searchQuery = it },
                        onSearchFocusChange = { searchFocused = it },
                        onSearchFocusHandled = { pendingSearchFocus = false },
                    ) {
                        ShellRouteContent(
                            route = currentRoute,
                            settings = settings,
                            onSettingsEvent = onSettingsEvent,
                            addonsContent = addonsContent,
                            onChildTextInputFocusChange = { childTextInputFocused = it },
                            onBack = { navigator.pop() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellRouteContent(
    route: Route,
    settings: AppSettings,
    onSettingsEvent: (SettingsEvent) -> Unit,
    addonsContent: @Composable (onTextInputFocusChange: (Boolean) -> Unit) -> Unit,
    onChildTextInputFocusChange: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    when (route) {
        is Route.TopLevel -> {
            ShellDestinationContent(
                destination = route.destination,
                settings = settings,
                onSettingsEvent = onSettingsEvent,
                addonsContent = addonsContent,
                onChildTextInputFocusChange = onChildTextInputFocusChange,
            )
        }

        is Route.Detail -> {
            DetailPlaceholderScreen(
                name = route.name,
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun ShellDestinationContent(
    destination: Destination,
    settings: AppSettings,
    onSettingsEvent: (SettingsEvent) -> Unit,
    addonsContent: @Composable (onTextInputFocusChange: (Boolean) -> Unit) -> Unit,
    onChildTextInputFocusChange: (Boolean) -> Unit,
) {
    when (destination) {
        Destination.SETTINGS -> SettingsScreen(settings = settings, onEvent = onSettingsEvent)

        Destination.ADDONS -> addonsContent(onChildTextInputFocusChange)

        Destination.HOME,
        Destination.DISCOVER,
        Destination.LIBRARY,
        Destination.DOWNLOADS,
        -> PlaceholderScreen(destination = destination)
    }
}

private fun Modifier.searchShortcut(
    searchFocused: Boolean,
    onTriggerSearch: () -> Unit,
): Modifier =
    onPreviewKeyEvent { event ->
        val triggered = isSearchShortcut(event, searchFocused)
        if (triggered) {
            onTriggerSearch()
        }
        triggered
    }

internal fun isSearchShortcut(
    event: KeyEvent,
    searchFocused: Boolean,
): Boolean =
    if (event.type != KeyEventType.KeyDown) {
        false
    } else if (event.isCtrlPressed && !event.isAltPressed && event.key == Key.F) {
        true
    } else {
        !searchFocused &&
            !event.isCtrlPressed &&
            !event.isAltPressed &&
            !event.isMetaPressed &&
            !event.isShiftPressed &&
            event.key == Key.Slash
    }

@Preview
@Composable
internal fun ShellLightPreview() {
    val settings = AppSettings(themeMode = ThemeMode.LIGHT, navLayout = NavLayout.SIDEBAR)
    DriftTheme(settings = settings) {
        Shell(
            settings = settings,
            navigator = remember { Navigator() },
            onSettingsEvent = {},
        )
    }
}

@Preview
@Composable
internal fun ShellDarkPreview() {
    val settings = AppSettings(themeMode = ThemeMode.DARK, navLayout = NavLayout.SIDEBAR)
    DriftTheme(settings = settings) {
        Shell(
            settings = settings,
            navigator = remember { Navigator() },
            onSettingsEvent = {},
        )
    }
}
