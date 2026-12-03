package com.drift.stream.presentation.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.drift.stream.presentation.theme.DriftTheme

@Composable
fun SidebarLayout(
    state: ShellLayoutState,
    onSelect: (Destination) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFocusChange: (Boolean) -> Unit,
    onSearchFocusHandled: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val focusManager = LocalFocusManager.current

    Row(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.width(dimensions.sidebarWidth).fillMaxHeight(),
            tonalElevation = DriftTheme.elevation.level1,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = spacing.sm, vertical = spacing.lg),
            ) {
                ShellBrandHeader(
                    logoSize = dimensions.sidebarLogoSize,
                    titleStyle = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                )
                Spacer(modifier = Modifier.height(spacing.sm))
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .selectableGroup()
                            .navArrowNavigation(focusManager, horizontal = false),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    state.destinations.forEach { destination ->
                        ShellNavItem(
                            destination = destination,
                            selected = destination == state.selected,
                            showLabel = true,
                            onClick = { onSelect(destination) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        VerticalDivider(thickness = dimensions.dividerThickness)
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            TopSearchHeader(
                query = state.searchQuery,
                onQueryChange = onSearchQueryChange,
                focusRequester = state.searchFocusRequester,
                onFocusChange = onSearchFocusChange,
                pendingFocus = state.pendingSearchFocus,
                onFocusHandled = onSearchFocusHandled,
            )
            HorizontalDivider(thickness = dimensions.dividerThickness)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}
