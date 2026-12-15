package com.drift.stream.presentation.navigation

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.domain.usecase.normalizeSearchQuery
import com.drift.stream.presentation.settings.SettingsEvent
import com.drift.stream.presentation.settings.SettingsScreen
import com.drift.stream.presentation.theme.DriftTheme

@Composable
fun Shell(
    settings: AppSettings,
    navigator: Navigator,
    onSettingsEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    homeContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit = {
        PlaceholderScreen(destination = Destination.HOME)
    },
    discoverContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit = {
        PlaceholderScreen(destination = Destination.DISCOVER)
    },
    addonsContent: @Composable (onTextInputFocusChange: (Boolean) -> Unit) -> Unit = {
        PlaceholderScreen(destination = Destination.ADDONS)
    },
    searchCallbacks: ShellSearchCallbacks? = null,
    searchContent: (
        @Composable (
            onOpenDetail: (type: String, id: String, name: String) -> Unit,
            onOpenAddons: () -> Unit,
            onRegisterTabForward: ((() -> Boolean) -> Unit),
        ) -> Unit
    )? = null,
    detailContent: @Composable (type: String, id: String, name: String, onBack: () -> Unit) -> Unit = {
        _,
        _,
        name,
        onBack,
        ->
        DetailPlaceholderScreen(name = name, onBack = onBack)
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
    val focusManager = LocalFocusManager.current
    val searchState = rememberShellSearchState()
    val idleFocusRequester = remember { FocusRequester() }
    var idleFocusable by remember { mutableStateOf(false) }
    var childTextInputFocused by remember { mutableStateOf(false) }

    LaunchedEffect(searchState.releaseFocusTick) {
        if (searchState.releaseFocusTick > 0) {
            idleFocusable = true
            withFrameNanos { }
            idleFocusRequester.requestFocus()
        }
    }

    val searchEnabled = searchContent != null || searchCallbacks != null
    val normalizedQuery = remember(searchState.searchQuery) { normalizeSearchQuery(searchState.searchQuery) }
    val history = searchCallbacks?.history.orEmpty()
    val flags =
        resolveSearchFlags(
            searchContentPresent = searchContent != null,
            callbacks = searchCallbacks,
            currentRoute = currentRoute,
            normalizedQuery = normalizedQuery,
            searchState = searchState,
        )

    val popDetailIfNeeded: () -> Unit = {
        if (currentRoute is Route.Detail) navigator.pop()
    }
    val layoutState =
        searchState.toLayoutState(
            input =
                SearchLayoutInput(
                    destinations = spec.destinations,
                    selected = selectedDestination,
                    history = history,
                    showRecentsPopup = flags.showRecentsPopup,
                    showingSearch = flags.showingSearch,
                    searchEnabled = searchEnabled,
                ),
            callbacks = searchCallbacks,
            focusManager = focusManager,
            popDetailIfNeeded = popDetailIfNeeded,
        )

    val onQueryChange: (String) -> Unit = { raw ->
        searchState.onQueryChange(raw, popDetailIfNeeded, searchCallbacks)
    }
    val onSelectDestination: (Destination) -> Unit = { destination ->
        if (searchEnabled) {
            searchState.clear(dismissRecents = false, clearFocus = false, focusManager, searchCallbacks)
        }
        navigator.navigateTop(destination)
    }

    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .searchShortcut(
                    searchFocused = searchState.searchFocused || childTextInputFocused,
                    onTriggerSearch = searchState::triggerSearch,
                ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier =
                    Modifier
                        .focusRequester(idleFocusRequester)
                        .focusProperties { canFocus = idleFocusable }
                        .onFocusChanged {
                            if (!it.isFocused) {
                                idleFocusable = false
                            }
                        }.focusable(),
            )
            ShellPlacementHost(
                placement = spec.placement,
                layoutState = layoutState,
                searchState = searchState,
                onSelectDestination = onSelectDestination,
                onQueryChange = onQueryChange,
            ) {
                ShellBodySlot(
                    showingSearch = flags.showingSearch,
                    searchContent = searchContent,
                    route = currentRoute,
                    settings = settings,
                    onSettingsEvent = onSettingsEvent,
                    homeContent = homeContent,
                    discoverContent = discoverContent,
                    addonsContent = addonsContent,
                    onChildTextInputFocusChange = { childTextInputFocused = it },
                    onOpenDetail = { type, id, name -> navigator.push(Route.Detail(type, id, name)) },
                    onOpenAddonsFromSearch = {
                        searchState.clear(dismissRecents = false, clearFocus = false, focusManager, searchCallbacks)
                        navigator.navigateTop(Destination.ADDONS)
                    },
                    onRegisterTabForward = { searchState.tabToSearchFirstRow = it },
                    onBack = { navigator.pop() },
                    detailContent = detailContent,
                )
            }
        }
    }
}

@Composable
private fun ShellPlacementHost(
    placement: NavPlacement,
    layoutState: ShellLayoutState,
    searchState: ShellSearchStateHolder,
    onSelectDestination: (Destination) -> Unit,
    onQueryChange: (String) -> Unit,
    bodyContent: @Composable () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (placement) {
            NavPlacement.LEFT -> {
                SidebarLayout(
                    state = layoutState,
                    onSelect = onSelectDestination,
                    onSearchQueryChange = onQueryChange,
                    onSearchFocusChange = searchState::onFocusChange,
                    onSearchFocusHandled = { searchState.pendingSearchFocus = false },
                    content = bodyContent,
                )
            }

            NavPlacement.TOP -> {
                TopBarLayout(
                    state = layoutState,
                    onSelect = onSelectDestination,
                    onSearchQueryChange = onQueryChange,
                    onSearchFocusChange = searchState::onFocusChange,
                    onOpenCompactSearch = searchState::triggerSearch,
                    onCloseCompactSearch = searchState::closeCompactSearch,
                    onSearchFocusHandled = { searchState.pendingSearchFocus = false },
                    content = bodyContent,
                )
            }

            NavPlacement.LEFT_RAIL -> {
                IconRailLayout(
                    state = layoutState,
                    onSelect = onSelectDestination,
                    onSearchQueryChange = onQueryChange,
                    onSearchFocusChange = searchState::onFocusChange,
                    onSearchFocusHandled = { searchState.pendingSearchFocus = false },
                    content = bodyContent,
                )
            }
        }
    }
}

@Composable
private fun ShellBodySlot(
    showingSearch: Boolean,
    searchContent: (
        @Composable (
            onOpenDetail: (type: String, id: String, name: String) -> Unit,
            onOpenAddons: () -> Unit,
            onRegisterTabForward: ((() -> Boolean) -> Unit),
        ) -> Unit
    )?,
    route: Route,
    settings: AppSettings,
    onSettingsEvent: (SettingsEvent) -> Unit,
    homeContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit,
    discoverContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit,
    addonsContent: @Composable (onTextInputFocusChange: (Boolean) -> Unit) -> Unit,
    onChildTextInputFocusChange: (Boolean) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddonsFromSearch: () -> Unit,
    onRegisterTabForward: ((() -> Boolean) -> Unit),
    onBack: () -> Unit,
    detailContent: @Composable (type: String, id: String, name: String, onBack: () -> Unit) -> Unit,
) {
    if (showingSearch && searchContent != null) {
        searchContent(onOpenDetail, onOpenAddonsFromSearch, onRegisterTabForward)
    } else {
        ShellRouteContent(
            route = route,
            settings = settings,
            onSettingsEvent = onSettingsEvent,
            homeContent = homeContent,
            discoverContent = discoverContent,
            addonsContent = addonsContent,
            onChildTextInputFocusChange = onChildTextInputFocusChange,
            onOpenDetail = onOpenDetail,
            onBack = onBack,
            detailContent = detailContent,
        )
    }
}

@Composable
private fun ShellRouteContent(
    route: Route,
    settings: AppSettings,
    onSettingsEvent: (SettingsEvent) -> Unit,
    homeContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit,
    discoverContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit,
    addonsContent: @Composable (onTextInputFocusChange: (Boolean) -> Unit) -> Unit,
    onChildTextInputFocusChange: (Boolean) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onBack: () -> Unit,
    detailContent: @Composable (type: String, id: String, name: String, onBack: () -> Unit) -> Unit,
) {
    when (route) {
        is Route.TopLevel -> {
            ShellDestinationContent(
                destination = route.destination,
                settings = settings,
                onSettingsEvent = onSettingsEvent,
                homeContent = homeContent,
                discoverContent = discoverContent,
                addonsContent = addonsContent,
                onChildTextInputFocusChange = onChildTextInputFocusChange,
                onOpenDetail = onOpenDetail,
            )
        }

        is Route.Detail -> {
            detailContent(route.type, route.id, route.name, onBack)
        }
    }
}

@Composable
private fun ShellDestinationContent(
    destination: Destination,
    settings: AppSettings,
    onSettingsEvent: (SettingsEvent) -> Unit,
    homeContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit,
    discoverContent: @Composable (onOpenDetail: (type: String, id: String, name: String) -> Unit) -> Unit,
    addonsContent: @Composable (onTextInputFocusChange: (Boolean) -> Unit) -> Unit,
    onChildTextInputFocusChange: (Boolean) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
) {
    when (destination) {
        Destination.HOME -> homeContent(onOpenDetail)

        Destination.DISCOVER -> discoverContent(onOpenDetail)

        Destination.SETTINGS -> SettingsScreen(settings = settings, onEvent = onSettingsEvent)

        Destination.ADDONS -> addonsContent(onChildTextInputFocusChange)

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
