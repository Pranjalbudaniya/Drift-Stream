package com.drift.stream.presentation.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.search_recent_clear_all
import com.drift.stream.resources.search_recent_remove
import com.drift.stream.resources.search_recent_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun RecentSearchesPopup(
    history: List<String>,
    highlightedIndex: Int,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (history.isEmpty()) return

    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val listState = rememberLazyListState()

    LaunchedEffect(highlightedIndex, history.size) {
        if (highlightedIndex in history.indices) {
            listState.animateScrollToItem(highlightedIndex)
        }
    }

    Surface(
        shape = DriftTheme.shapes.card,
        tonalElevation = DriftTheme.elevation.level3,
        shadowElevation = DriftTheme.elevation.level3,
        border = BorderStroke(dimensions.dividerThickness, MaterialTheme.colorScheme.outlineVariant),
        modifier =
            modifier
                .widthIn(min = dimensions.searchRecentsWidth)
                .heightIn(max = dimensions.searchRecentsMaxHeight)
                .focusProperties { canFocus = false },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            RecentHeaderRow(onClearAll = onClearAll)
            HorizontalDivider(thickness = dimensions.dividerThickness)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = spacing.xs),
            ) {
                itemsIndexed(
                    items = history,
                    key = { _, query -> query },
                ) { index, query ->
                    RecentSearchItemRow(
                        query = query,
                        highlighted = index == highlightedIndex,
                        onSelect = { onSelect(query) },
                        onRemove = { onRemove(query) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentHeaderRow(onClearAll: () -> Unit) {
    val spacing = DriftTheme.spacing
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = spacing.md, end = spacing.xs, top = spacing.xs, bottom = spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.search_recent_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onClearAll,
            shape = DriftTheme.shapes.button,
            modifier =
                Modifier
                    .focusProperties { canFocus = false }
                    .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(stringResource(Res.string.search_recent_clear_all))
        }
    }
}

@Composable
private fun RecentSearchItemRow(
    query: String,
    highlighted: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val containerColor =
        when {
            highlighted -> MaterialTheme.colorScheme.secondaryContainer
            hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        }
    val contentColor =
        if (highlighted) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val rowShape = DriftTheme.shapes.chip

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xs)
                .heightIn(min = dimensions.searchRecentsItemHeight)
                .clip(rowShape)
                .background(containerColor)
                .hoverable(hoverSource)
                .focusProperties { canFocus = false }
                .semantics { selected = highlighted }
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onSelect)
                .padding(start = spacing.sm, end = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Icon(
            imageVector = NavIcons.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(dimensions.addonWarningIconSize),
        )
        Text(
            text = query,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onRemove,
            modifier =
                Modifier
                    .size(dimensions.posterRemoveButtonSize)
                    .focusProperties { canFocus = false }
                    .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Icon(
                imageVector = AddonIcons.Close,
                contentDescription = stringResource(Res.string.search_recent_remove, query),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(dimensions.posterRemoveIconSize),
            )
        }
    }
}

@Preview
@Composable
internal fun RecentSearchesPopupLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        RecentSearchesPopup(
            history = listOf("inception", "dune part two", "blade runner"),
            highlightedIndex = 1,
            onSelect = {},
            onRemove = {},
            onClearAll = {},
        )
    }
}

@Preview
@Composable
internal fun RecentSearchesPopupDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        RecentSearchesPopup(
            history = listOf("inception", "dune part two", "blade runner"),
            highlightedIndex = 0,
            onSelect = {},
            onRemove = {},
            onClearAll = {},
        )
    }
}
