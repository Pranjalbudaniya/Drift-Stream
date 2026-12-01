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
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.app_name
import org.jetbrains.compose.resources.stringResource

@Composable
fun IconRailLayout(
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
            modifier = Modifier.width(dimensions.iconRailWidth).fillMaxHeight(),
            tonalElevation = DriftTheme.elevation.level1,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ShellBrandHeader(
                    logoSize = dimensions.iconRailLogoSize,
                    titleStyle = null,
                )
                Spacer(modifier = Modifier.height(spacing.md))
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .selectableGroup()
                            .navArrowNavigation(focusManager, horizontal = false),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    state.destinations.forEach { destination ->
                        IconRailNavItem(
                            destination = destination,
                            selected = destination == state.selected,
                            onClick = { onSelect(destination) },
                        )
                    }
                }
            }
        }
        VerticalDivider(thickness = dimensions.dividerThickness)
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            TopSearchHeader(
                leadingTitle = stringResource(Res.string.app_name),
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
