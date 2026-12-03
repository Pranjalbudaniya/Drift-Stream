package com.drift.stream.presentation.navigation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.TopBarSizeTokens

@Composable
fun TopBarLayout(
    state: ShellLayoutState,
    onSelect: (Destination) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    onOpenCompactSearch: () -> Unit,
    onCloseCompactSearch: () -> Unit,
    onSearchFocusHandled: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val focusManager = LocalFocusManager.current

    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val availableWidthDp = maxWidth.value
            val mode = topBarMode(availableWidthDp)
            val showNavLabels = mode == TopBarMode.FULL
            val scrollNeeded = availableWidthDp < TOP_BAR_ICONS_AND_SEARCH_BUTTON_MIN_WIDTH_DP
            val itemsBudget =
                if (showNavLabels) {
                    TopBarSizeTokens.LABELLED_ITEMS_DP
                } else {
                    TopBarSizeTokens.ICON_ITEMS_DP
                }
            val searchWidth =
                (
                    availableWidthDp -
                        TopBarSizeTokens.CONTAINER_OVERHEAD_DP -
                        TopBarSizeTokens.BRAND_WITH_NAME_DP -
                        itemsBudget
                ).dp.coerceIn(dimensions.topBarSearchMinWidth, dimensions.searchFieldWidth)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = DriftTheme.elevation.level1,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.md, vertical = spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        ShellBrandHeader(
                            logoSize = dimensions.topBarLogoSize,
                            titleStyle = MaterialTheme.typography.titleMedium,
                        )
                        Row(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .then(
                                        if (scrollNeeded) {
                                            Modifier.horizontalScroll(rememberScrollState())
                                        } else {
                                            Modifier
                                        },
                                    ).selectableGroup()
                                    .navArrowNavigation(focusManager, horizontal = true),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            state.destinations.forEach { destination ->
                                ShellNavItem(
                                    destination = destination,
                                    selected = destination == state.selected,
                                    showLabel = showNavLabels,
                                    horizontalPadding = spacing.sm,
                                    iconSpacing = spacing.xs,
                                    onClick = { onSelect(destination) },
                                    modifier =
                                        if (showNavLabels) {
                                            Modifier
                                        } else {
                                            Modifier.width(dimensions.topBarIconItemWidth)
                                        },
                                )
                            }
                        }
                        if (mode == TopBarMode.ICONS_AND_SEARCH_BUTTON) {
                            ShellSearchIconButton(
                                onClick = {
                                    if (state.compactSearchOpen) {
                                        onCloseCompactSearch()
                                    } else {
                                        onOpenCompactSearch()
                                    }
                                },
                            )
                        } else {
                            ShellSearchField(
                                query = state.searchQuery,
                                onQueryChange = onSearchQueryChange,
                                focusRequester = state.searchFocusRequester,
                                onFocusChange = onSearchFocusChange,
                                pendingFocus = state.pendingSearchFocus,
                                onFocusHandled = onSearchFocusHandled,
                                modifier = Modifier.width(searchWidth),
                            )
                        }
                    }
                    if (mode == TopBarMode.ICONS_AND_SEARCH_BUTTON && state.compactSearchOpen) {
                        HorizontalDivider(thickness = dimensions.dividerThickness)
                        ShellSearchField(
                            query = state.searchQuery,
                            onQueryChange = onSearchQueryChange,
                            focusRequester = state.searchFocusRequester,
                            onFocusChange = onSearchFocusChange,
                            pendingFocus = state.pendingSearchFocus,
                            onFocusHandled = onSearchFocusHandled,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = spacing.md, vertical = spacing.sm)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                                            onCloseCompactSearch()
                                            true
                                        } else {
                                            false
                                        }
                                    },
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = dimensions.dividerThickness)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}
