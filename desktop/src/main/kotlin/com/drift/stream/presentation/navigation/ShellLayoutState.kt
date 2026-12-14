package com.drift.stream.presentation.navigation

import androidx.compose.runtime.Immutable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEvent

@Immutable
data class ShellSearchCallbacks(
    val history: List<String> = emptyList(),
    val onQueryChanged: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onUseRecent: (String) -> Unit = {},
    val onRemoveRecent: (String) -> Unit = {},
    val onClearHistory: () -> Unit = {},
)

data class ShellLayoutState(
    val destinations: List<Destination>,
    val selected: Destination,
    val searchQuery: String,
    val searchFocusRequester: FocusRequester,
    val compactSearchOpen: Boolean = false,
    val pendingSearchFocus: Boolean = false,
    val searchHistory: List<String> = emptyList(),
    val showRecentsPopup: Boolean = false,
    val recentsHighlightedIndex: Int = -1,
    val onClearSearch: () -> Unit = {},
    val onUseRecent: (String) -> Unit = {},
    val onRemoveRecent: (String) -> Unit = {},
    val onClearHistory: () -> Unit = {},
    val onSearchKeyEvent: (KeyEvent) -> Boolean = { false },
)
