package com.drift.stream.presentation.navigation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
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
    content: @Composable () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val motion = DriftTheme.motion
    val elevation = DriftTheme.elevation
    val focusManager = LocalFocusManager.current
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    var hasChildFocus by remember { mutableStateOf(false) }
    val expanded = isHovered || hasChildFocus
    val railWidth by animateDpAsState(
        targetValue = if (expanded) dimensions.iconRailExpandedWidth else dimensions.iconRailCollapsedWidth,
        animationSpec = tween(durationMillis = motion.durationShort, easing = motion.standardEasing),
        label = "iconRailWidth",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(start = dimensions.iconRailCollapsedWidth),
        ) {
            TopSearchHeader(
                leadingTitle = stringResource(Res.string.app_name),
                query = state.searchQuery,
                onQueryChange = onSearchQueryChange,
                focusRequester = state.searchFocusRequester,
                onFocusChange = onSearchFocusChange,
            )
            HorizontalDivider(thickness = dimensions.dividerThickness)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
        Surface(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxHeight()
                    .width(railWidth)
                    .clipToBounds()
                    .hoverable(hoverSource)
                    .onFocusChanged { hasChildFocus = it.hasFocus },
            tonalElevation = if (expanded) elevation.level2 else elevation.level1,
            shadowElevation = if (expanded) elevation.level2 else elevation.level0,
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = spacing.sm, vertical = spacing.lg)
                            .selectableGroup()
                            .navArrowNavigation(focusManager, horizontal = false),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    state.destinations.forEach { destination ->
                        ShellNavItem(
                            destination = destination,
                            selected = destination == state.selected,
                            showLabel = expanded,
                            onClick = { onSelect(destination) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                VerticalDivider(thickness = dimensions.dividerThickness)
            }
        }
    }
}
