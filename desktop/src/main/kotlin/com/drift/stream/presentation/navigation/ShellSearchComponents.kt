package com.drift.stream.presentation.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.drift.stream.presentation.search.RecentSearchesPopup
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.search_clear
import com.drift.stream.resources.search_placeholder
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShellSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    pendingFocus: Boolean,
    onFocusHandled: () -> Unit,
    modifier: Modifier = Modifier,
    layoutState: ShellLayoutState? = null,
    onKeyEvent: (KeyEvent) -> Boolean = layoutState?.onSearchKeyEvent ?: { false },
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = DriftTheme.shapes.button
    var fieldSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val popupGapPx = with(density) { DriftTheme.spacing.xs.roundToPx() }
    val recentsPopupWidth =
        maxOf(
            with(density) { fieldSize.width.toDp() },
            DriftTheme.dimensions.searchRecentsWidth,
        )

    LaunchedEffect(pendingFocus) {
        if (pendingFocus) {
            focusRequester.requestFocus()
            onFocusHandled()
        }
    }

    Box(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { fieldSize = it }
                    .driftFocusRing(focused = isFocused, shape = shape, textInput = true),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { onFocusChange(it.isFocused) }
                        .onPreviewKeyEvent(onKeyEvent),
                singleLine = true,
                interactionSource = interactionSource,
                shape = shape,
                placeholder = {
                    Text(
                        text = stringResource(Res.string.search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = NavIcons.Search,
                        contentDescription = stringResource(Res.string.search_placeholder),
                        modifier = Modifier.size(DriftTheme.dimensions.navIconSize),
                    )
                },
                trailingIcon =
                    if (query.isNotEmpty() && layoutState != null) {
                        {
                            ClearSearchButton(
                                onClick = {
                                    layoutState.onClearSearch()
                                    focusRequester.requestFocus()
                                },
                            )
                        }
                    } else {
                        null
                    },
            )
        }

        if (layoutState != null && layoutState.showRecentsPopup) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, fieldSize.height + popupGapPx),
                properties = PopupProperties(focusable = false),
            ) {
                RecentSearchesPopup(
                    history = layoutState.searchHistory,
                    highlightedIndex = layoutState.recentsHighlightedIndex,
                    onSelect = layoutState.onUseRecent,
                    onRemove = layoutState.onRemoveRecent,
                    onClearAll = layoutState.onClearHistory,
                    modifier = Modifier.width(recentsPopupWidth),
                )
            }
        }
    }
}

@Composable
private fun ClearSearchButton(onClick: () -> Unit) {
    var clearFocused by remember { mutableStateOf(false) }
    IconButton(
        onClick = onClick,
        modifier =
            Modifier
                .onFocusChanged { clearFocused = it.isFocused }
                .driftFocusRing(focused = clearFocused, shape = DriftTheme.shapes.button)
                .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Icon(
            imageVector = AddonIcons.Close,
            contentDescription = stringResource(Res.string.search_clear),
            modifier = Modifier.size(DriftTheme.dimensions.navIconSize),
        )
    }
}

@Composable
internal fun ShellSearchIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val searchLabel = stringResource(Res.string.search_placeholder)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val tint = navContentColor(selected = false, hovered = isHovered)
    val shape = DriftTheme.shapes.button

    Box(
        modifier =
            modifier
                .driftFocusRing(focused = isFocused, shape = shape)
                .size(DriftTheme.dimensions.searchButtonSize)
                .clip(shape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = NavIcons.Search,
            contentDescription = searchLabel,
            tint = tint,
            modifier = Modifier.size(DriftTheme.dimensions.navIconSize),
        )
    }
}

@Composable
internal fun TopSearchHeader(
    layoutState: ShellLayoutState,
    onQueryChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onFocusHandled: () -> Unit,
    leadingTitle: String? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = DriftTheme.spacing.xl, vertical = DriftTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (leadingTitle != null) Arrangement.SpaceBetween else Arrangement.End,
    ) {
        if (leadingTitle != null) {
            Text(
                text = leadingTitle,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ShellSearchField(
            query = layoutState.searchQuery,
            onQueryChange = onQueryChange,
            focusRequester = layoutState.searchFocusRequester,
            onFocusChange = onFocusChange,
            pendingFocus = layoutState.pendingSearchFocus,
            onFocusHandled = onFocusHandled,
            layoutState = layoutState,
            modifier = Modifier.width(DriftTheme.dimensions.searchFieldWidth),
        )
    }
}
