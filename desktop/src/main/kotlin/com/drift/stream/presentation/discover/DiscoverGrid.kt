package com.drift.stream.presentation.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.poster.HoverCardController
import com.drift.stream.presentation.poster.PosterCard
import com.drift.stream.presentation.poster.PosterHoverConfig
import com.drift.stream.presentation.poster.PosterMenuActions
import com.drift.stream.presentation.poster.posterWidthFor
import com.drift.stream.presentation.poster.toPosterCardModel
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.discover_more_failed
import com.drift.stream.resources.retry
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource

private const val DISCOVER_PAGING_THRESHOLD = 12

@Composable
internal fun DiscoverGrid(
    items: List<MetaPreview>,
    gridShape: PosterShape,
    footer: DiscoverFooter,
    isRefreshing: Boolean,
    pagingResetKey: String,
    posterMarks: Map<String, PosterMark>,
    watchlistIds: Set<String>,
    gridState: LazyGridState,
    hoverController: HoverCardController,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onToggleWatchlist: (MetaPreview) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onMenuOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val minCardWidth = posterWidthFor(gridShape)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val focusController =
        remember(gridState, scope, focusManager) {
            DiscoverFocusController(gridState = gridState, scope = scope, focusManager = focusManager)
        }

    var lastTriggeredCount by remember(pagingResetKey) { mutableIntStateOf(-1) }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            lastTriggeredCount = -1
        }
    }
    LaunchedEffect(items.size) {
        if (items.size < lastTriggeredCount) {
            lastTriggeredCount = -1
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }.collect { scrolling ->
            hoverController.setDragging(scrolling)
        }
    }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
            .drop(1)
            .collect { hoverController.dismiss(clearHover = true) }
    }

    val horizontalPaddingPx = with(density) { (spacing.xl * 2).roundToPx() }
    val minCardWidthPx = with(density) { minCardWidth.roundToPx() }
    val horizontalSpacingPx = with(density) { spacing.md.roundToPx() }
    LaunchedEffect(gridState, items.size, minCardWidthPx, horizontalPaddingPx, horizontalSpacingPx) {
        snapshotFlow {
            val cols =
                calculateGridColumnCount(
                    viewportWidthPx = gridState.layoutInfo.viewportSize.width,
                    horizontalPaddingPx = horizontalPaddingPx,
                    minCardWidthPx = minCardWidthPx,
                    spacingPx = horizontalSpacingPx,
                )
            cols to countVisibleGridRows(gridState, items.size)
        }.collect { (cols, rows) ->
            focusController.updateLayout(itemCount = items.size, columns = cols, visibleRows = rows)
        }
    }

    val tailStart = (items.size - DISCOVER_PAGING_THRESHOLD).coerceAtLeast(0)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = minCardWidth),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = spacing.xl,
                end = spacing.xl,
                top = spacing.sm,
                bottom = spacing.xxl,
            ),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.id },
        ) { index, item ->
            if (footer is DiscoverFooter.None && index >= tailStart) {
                LaunchedEffect(pagingResetKey, items.size) {
                    if (lastTriggeredCount != items.size) {
                        lastTriggeredCount = items.size
                        onLoadMore()
                    }
                }
            }
            val inWatchlist = item.id in watchlistIds
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                PosterCard(
                    model =
                        item.toPosterCardModel(
                            mark = posterMarks[item.id],
                            inWatchlist = inWatchlist,
                            shape = gridShape,
                        ),
                    onClick = { onOpenDetail(item.type, item.id, item.name) },
                    rowKey = DISCOVER_GRID_ROW_KEY,
                    index = index,
                    focusController = focusController,
                    menuActions =
                        PosterMenuActions(
                            inWatchlist = inWatchlist,
                            onPlay = { onOpenDetail(item.type, item.id, item.name) },
                            onDetails = { onOpenDetail(item.type, item.id, item.name) },
                            onToggleWatchlist = { onToggleWatchlist(item) },
                        ),
                    hoverConfig =
                        PosterHoverConfig(
                            item = item,
                            controller = hoverController,
                            onPlay = { onOpenDetail(item.type, item.id, item.name) },
                            onDetails = { onOpenDetail(item.type, item.id, item.name) },
                            onToggleWatchlist = { onToggleWatchlist(item) },
                        ),
                    onMenuOpenChange = onMenuOpenChange,
                )
            }
        }

        if (footer !is DiscoverFooter.None) {
            item(
                key = "__discover_footer__",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                DiscoverGridFooterItem(footer = footer, onRetry = onRetry)
            }
        }
    }
}

@Composable
private fun DiscoverGridFooterItem(
    footer: DiscoverFooter,
    onRetry: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions

    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        when (footer) {
            is DiscoverFooter.Loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(dimensions.homeRefreshProgressSize),
                )
            }

            is DiscoverFooter.Error -> {
                var retryFocused by remember { mutableStateOf(false) }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.discover_more_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onRetry,
                        shape = DriftTheme.shapes.button,
                        modifier =
                            Modifier
                                .onFocusChanged { retryFocused = it.isFocused }
                                .driftFocusRing(focused = retryFocused, shape = DriftTheme.shapes.button)
                                .pointerHoverIcon(PointerIcon.Hand),
                    ) {
                        Text(stringResource(Res.string.retry))
                    }
                }
            }

            is DiscoverFooter.None -> {}
        }
    }
}
