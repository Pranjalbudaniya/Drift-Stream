package com.drift.stream.presentation.navigation

import androidx.compose.ui.focus.FocusRequester

data class ShellLayoutState(
    val destinations: List<Destination>,
    val selected: Destination,
    val searchQuery: String,
    val searchFocusRequester: FocusRequester,
    val compactSearchOpen: Boolean = false,
    val pendingSearchFocus: Boolean = false,
)
