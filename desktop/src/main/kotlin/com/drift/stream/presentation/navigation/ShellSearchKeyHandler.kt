package com.drift.stream.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.drift.stream.domain.usecase.normalizeSearchQuery

@Stable
internal class ShellSearchStateHolder(
    val searchFocusRequester: FocusRequester = FocusRequester(),
) {
    var searchQuery by mutableStateOf("")
    var searchFocused by mutableStateOf(false)
    var recentsDismissed by mutableStateOf(false)
    var recentsHighlightedIndex by mutableIntStateOf(-1)
    var compactSearchOpen by mutableStateOf(false)
    var pendingSearchFocus by mutableStateOf(false)
    var releaseFocusTick by mutableIntStateOf(0)
    var tabToSearchFirstRow by mutableStateOf<() -> Boolean>({ false })

    fun clear(
        dismissRecents: Boolean,
        clearFocus: Boolean,
        focusManager: FocusManager,
        callbacks: ShellSearchCallbacks?,
    ) {
        searchQuery = ""
        recentsDismissed = dismissRecents
        recentsHighlightedIndex = -1
        compactSearchOpen = false
        pendingSearchFocus = false
        callbacks?.onClear?.invoke()
        if (clearFocus) {
            focusManager.clearFocus()
            releaseFocusTick++
        }
    }

    fun onQueryChange(
        raw: String,
        popDetailIfNeeded: () -> Unit,
        callbacks: ShellSearchCallbacks?,
    ) {
        searchQuery = raw
        recentsHighlightedIndex = -1
        recentsDismissed = false
        if (normalizeSearchQuery(raw).isNotEmpty()) {
            popDetailIfNeeded()
        }
        callbacks?.onQueryChanged?.invoke(raw)
    }

    fun onUseRecent(
        recent: String,
        popDetailIfNeeded: () -> Unit,
        callbacks: ShellSearchCallbacks?,
    ) {
        searchQuery = recent
        recentsHighlightedIndex = -1
        recentsDismissed = true
        popDetailIfNeeded()
        callbacks?.onUseRecent?.invoke(recent)
    }

    fun onFocusChange(focused: Boolean) {
        searchFocused = focused
        recentsHighlightedIndex = -1
        if (focused) {
            recentsDismissed = false
        }
    }

    fun triggerSearch() {
        recentsDismissed = false
        compactSearchOpen = true
        pendingSearchFocus = true
    }

    fun closeCompactSearch() {
        compactSearchOpen = false
        searchFocused = false
        pendingSearchFocus = false
    }

    fun toLayoutState(
        input: SearchLayoutInput,
        callbacks: ShellSearchCallbacks?,
        focusManager: FocusManager,
        popDetailIfNeeded: () -> Unit,
    ): ShellLayoutState {
        val onUseRecent: (String) -> Unit = { recent ->
            onUseRecent(recent, popDetailIfNeeded, callbacks)
        }
        return ShellLayoutState(
            destinations = input.destinations,
            selected = input.selected,
            searchQuery = searchQuery,
            searchFocusRequester = searchFocusRequester,
            compactSearchOpen = compactSearchOpen,
            pendingSearchFocus = pendingSearchFocus,
            searchHistory = input.history,
            showRecentsPopup = input.showRecentsPopup,
            recentsHighlightedIndex = recentsHighlightedIndex,
            onClearSearch = {
                popDetailIfNeeded()
                clear(dismissRecents = false, clearFocus = false, focusManager, callbacks)
            },
            onUseRecent = onUseRecent,
            onRemoveRecent = { callbacks?.onRemoveRecent?.invoke(it) },
            onClearHistory = { callbacks?.onClearHistory?.invoke() },
            onSearchKeyEvent = { event ->
                handleShellSearchKey(
                    event = event,
                    params =
                        SearchKeyParams(
                            searchEnabled = input.searchEnabled,
                            queryNonEmpty = searchQuery.isNotEmpty(),
                            compactSearchOpen = compactSearchOpen,
                            showRecentsPopup = input.showRecentsPopup,
                            history = input.history,
                            highlightedIndex = recentsHighlightedIndex,
                            showingSearch = input.showingSearch,
                        ),
                    actions =
                        SearchKeyActions(
                            onUpdateHighlight = { recentsHighlightedIndex = it },
                            onUseRecent = onUseRecent,
                            onSubmit = { callbacks?.onSubmit?.invoke() },
                            onEscape = {
                                clear(
                                    dismissRecents = true,
                                    clearFocus = true,
                                    focusManager = focusManager,
                                    callbacks = callbacks,
                                )
                            },
                            onTabForward = tabToSearchFirstRow,
                        ),
                )
            },
        )
    }
}

internal data class SearchLayoutInput(
    val destinations: List<Destination>,
    val selected: Destination,
    val history: List<String>,
    val showRecentsPopup: Boolean,
    val showingSearch: Boolean,
    val searchEnabled: Boolean,
)

internal data class ShellSearchFlags(
    val showingSearch: Boolean,
    val showRecentsPopup: Boolean,
)

internal fun resolveSearchFlags(
    searchContentPresent: Boolean,
    callbacks: ShellSearchCallbacks?,
    currentRoute: Route,
    normalizedQuery: String,
    searchState: ShellSearchStateHolder,
): ShellSearchFlags =
    ShellSearchFlags(
        showingSearch = searchContentPresent && currentRoute is Route.TopLevel && normalizedQuery.isNotEmpty(),
        showRecentsPopup =
            callbacks != null &&
                searchState.searchFocused &&
                !searchState.recentsDismissed &&
                normalizedQuery.isEmpty() &&
                callbacks.history.isNotEmpty(),
    )

@Composable
internal fun rememberShellSearchState(): ShellSearchStateHolder = remember { ShellSearchStateHolder() }

internal data class SearchKeyParams(
    val searchEnabled: Boolean,
    val queryNonEmpty: Boolean,
    val compactSearchOpen: Boolean,
    val showRecentsPopup: Boolean,
    val history: List<String>,
    val highlightedIndex: Int,
    val showingSearch: Boolean,
)

internal data class SearchKeyActions(
    val onUpdateHighlight: (Int) -> Unit,
    val onUseRecent: (String) -> Unit,
    val onSubmit: () -> Unit,
    val onEscape: () -> Unit,
    val onTabForward: () -> Boolean,
)

internal fun handleShellSearchKey(
    event: KeyEvent,
    params: SearchKeyParams,
    actions: SearchKeyActions,
): Boolean {
    val hasModifiers = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
    if (event.type != KeyEventType.KeyDown || hasModifiers) return false

    return when (event.key) {
        Key.Escape -> handleEscapeKey(params, actions)

        Key.DirectionDown -> moveRecentHighlight(params, actions, delta = 1)

        Key.DirectionUp -> moveRecentHighlight(params, actions, delta = -1)

        Key.Enter,
        Key.NumPadEnter,
        -> handleEnterKey(params, actions)

        Key.Tab -> !event.isShiftPressed && params.showingSearch && actions.onTabForward()

        else -> false
    }
}

private fun handleEscapeKey(
    params: SearchKeyParams,
    actions: SearchKeyActions,
): Boolean {
    val active = params.searchEnabled || params.queryNonEmpty || params.compactSearchOpen
    if (active) {
        actions.onEscape()
    }
    return active
}

private fun moveRecentHighlight(
    params: SearchKeyParams,
    actions: SearchKeyActions,
    delta: Int,
): Boolean {
    if (!params.showRecentsPopup || params.history.isEmpty()) return false
    val next =
        if (delta > 0) {
            if (params.highlightedIndex < 0) 0 else (params.highlightedIndex + 1).coerceAtMost(params.history.lastIndex)
        } else {
            if (params.highlightedIndex <= 0) -1 else params.highlightedIndex - 1
        }
    actions.onUpdateHighlight(next)
    return true
}

private fun handleEnterKey(
    params: SearchKeyParams,
    actions: SearchKeyActions,
): Boolean =
    when {
        params.showRecentsPopup && params.highlightedIndex in params.history.indices -> {
            actions.onUseRecent(params.history[params.highlightedIndex])
            true
        }

        params.searchEnabled -> {
            actions.onSubmit()
            true
        }

        else -> {
            false
        }
    }
