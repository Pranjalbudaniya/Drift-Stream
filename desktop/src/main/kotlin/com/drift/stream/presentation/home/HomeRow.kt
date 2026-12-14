package com.drift.stream.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.presentation.addons.formatAddonError
import com.drift.stream.presentation.addons.toUserMessage
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.poster.HoverCardController
import com.drift.stream.presentation.poster.PosterCard
import com.drift.stream.presentation.poster.PosterCardModel
import com.drift.stream.presentation.poster.PosterHoverConfig
import com.drift.stream.presentation.poster.PosterMenuActions
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.home_loading_placeholder
import com.drift.stream.resources.home_row_page_next
import com.drift.stream.resources.home_row_page_previous
import com.drift.stream.resources.retry
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val SKELETON_COUNT = 8

@Composable
internal fun HomeRowView(
    row: HomeRow,
    listState: LazyListState,
    focusController: HomeFocusController,
    onRetry: () -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
    posterMarks: Map<String, PosterMark> = emptyMap(),
    watchlistIds: Set<String> = emptySet(),
    onToggleWatchlist: (MetaPreview) -> Unit = {},
    hoverController: HoverCardController? = null,
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    val status = row.status
    if (status is RowStatus.Loaded && status.items.isEmpty()) return

    val spacing = DriftTheme.spacing
    val rowHoverSource = remember { MutableInteractionSource() }
    val isHovered by rowHoverSource.collectIsHoveredAsState()
    var hasFocus by remember { mutableStateOf(false) }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = spacing.sm)
                .hoverable(rowHoverSource)
                .onFocusChanged { hasFocus = it.hasFocus },
    ) {
        Text(
            text = row.spec.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = spacing.xl),
        )
        Spacer(modifier = Modifier.height(spacing.sm))

        when (status) {
            is RowStatus.Loading -> {
                LoadingSkeletonRow()
            }

            is RowStatus.Loaded -> {
                val cards =
                    remember(status.items, posterMarks, watchlistIds) {
                        status.items.map { item ->
                            item.toPosterCardModel(
                                mark = posterMarks[item.id],
                                inWatchlist = item.id in watchlistIds,
                            )
                        }
                    }
                HorizontalPosterCarousel(
                    rowKey = row.spec.key,
                    title = row.spec.title,
                    cards = cards,
                    listState = listState,
                    focusController = focusController,
                    showPagingButtons = isHovered || (hasFocus && LocalInputModality.current.keyboardActive),
                    onCardClick = { index ->
                        val item = status.items[index]
                        onOpenDetail(item.type, item.id, item.name)
                    },
                    cardMenuActions = { index ->
                        val item = status.items[index]
                        PosterMenuActions(
                            inWatchlist = item.id in watchlistIds,
                            onPlay = { onOpenDetail(item.type, item.id, item.name) },
                            onDetails = { onOpenDetail(item.type, item.id, item.name) },
                            onToggleWatchlist = { onToggleWatchlist(item) },
                        )
                    },
                    hoverController = hoverController,
                    cardHoverConfig = { index ->
                        hoverController?.let { controller ->
                            val item = status.items[index]
                            PosterHoverConfig(
                                item = item,
                                controller = controller,
                                onPlay = { onOpenDetail(item.type, item.id, item.name) },
                                onDetails = { onOpenDetail(item.type, item.id, item.name) },
                                onToggleWatchlist = { onToggleWatchlist(item) },
                            )
                        }
                    },
                    onMenuOpenChange = onMenuOpenChange,
                )
            }

            is RowStatus.Failed -> {
                FailedRowCard(
                    error = status.error,
                    onRetry = onRetry,
                )
            }
        }
    }
}

@Composable
internal fun HorizontalPosterCarousel(
    rowKey: String,
    title: String,
    cards: List<PosterCardModel>,
    listState: LazyListState,
    focusController: HomeFocusController,
    showPagingButtons: Boolean,
    onCardClick: (Int) -> Unit,
    cardAccessibilityDescription: (Int) -> String? = { null },
    cardMenuActions: (Int) -> PosterMenuActions? = { null },
    hoverController: HoverCardController? = null,
    cardHoverConfig: (Int) -> PosterHoverConfig? = { null },
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    val spacing = DriftTheme.spacing
    val scope = rememberCoroutineScope()
    val toolkitClassName = LocalToolkitClassName.current
    val dragState =
        rememberDraggableState { delta ->
            listState.dispatchRawDelta(-delta)
        }

    if (hoverController != null) {
        LaunchedEffect(listState, hoverController) {
            snapshotFlow {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }.drop(1).collect {
                hoverController.dismiss(clearHover = true)
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusGroup()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Horizontal,
                        onDragStarted = { hoverController?.setDragging(true) },
                        onDragStopped = { hoverController?.setDragging(false) },
                    ).rowScrollInput(
                        state = listState,
                        onScrollActivity = { hoverController?.dismiss(clearHover = true) },
                        toolkitClassName = toolkitClassName,
                    ),
        ) {
            itemsIndexed(
                items = cards,
                key = { _, item -> item.id },
            ) { index, model ->
                PosterCard(
                    model = model,
                    onClick = { onCardClick(index) },
                    rowKey = rowKey,
                    index = index,
                    focusController = focusController,
                    cardAccessibilityDescription = cardAccessibilityDescription(index),
                    menuActions = cardMenuActions(index),
                    hoverConfig = cardHoverConfig(index),
                    onMenuOpenChange = onMenuOpenChange,
                )
            }
        }

        if (showPagingButtons && listState.canScrollBackward) {
            EdgePagingButton(
                icon = HomeIcons.ChevronLeft,
                description = stringResource(Res.string.home_row_page_previous, title),
                onClick = {
                    val target = pageTargetIndex(listState, itemCount = cards.size, forward = false)
                    scope.launch { listState.animateScrollToItem(target) }
                },
                modifier = Modifier.align(Alignment.CenterStart).padding(start = spacing.sm),
            )
        }

        if (showPagingButtons && listState.canScrollForward) {
            EdgePagingButton(
                icon = HomeIcons.ChevronRight,
                description = stringResource(Res.string.home_row_page_next, title),
                onClick = {
                    val target = pageTargetIndex(listState, itemCount = cards.size, forward = true)
                    scope.launch { listState.animateScrollToItem(target) }
                },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = spacing.sm),
            )
        }
    }
}

@Composable
private fun EdgePagingButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensions = DriftTheme.dimensions
    FilledTonalIconButton(
        onClick = onClick,
        shape = CircleShape,
        modifier =
            modifier
                .size(dimensions.homePagingButtonSize)
                .focusProperties { canFocus = false }
                .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(dimensions.homePagingIconSize),
        )
    }
}

@Composable
private fun LoadingSkeletonRow() {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val posterShape = DriftTheme.shapes.poster
    val loadingDesc = stringResource(Res.string.home_loading_placeholder)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xl)
                .clipToBounds(),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        repeat(SKELETON_COUNT) {
            Box(
                modifier =
                    Modifier
                        .width(dimensions.posterCardWidth)
                        .height(dimensions.posterRowImageHeight)
                        .clip(posterShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .semantics { contentDescription = loadingDesc },
            )
        }
    }
}

@Composable
private fun FailedRowCard(
    error: AppError,
    onRetry: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val errorText = formatAddonError(error.toUserMessage())
    var retryFocused by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl),
        shape = DriftTheme.shapes.card,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Button(
                onClick = onRetry,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { retryFocused = it.isFocused }
                        .driftFocusRing(focused = retryFocused, shape = DriftTheme.shapes.button),
            ) {
                Text(stringResource(Res.string.retry))
            }
        }
    }
}

internal fun pageTargetIndex(
    listState: LazyListState,
    itemCount: Int,
    forward: Boolean,
): Int {
    if (itemCount <= 0) return 0
    val viewportEnd = listState.layoutInfo.viewportEndOffset
    val visibleCards =
        listState.layoutInfo.visibleItemsInfo.count { info ->
            val clampedStart = maxOf(0, info.offset)
            val clampedEnd = minOf(viewportEnd, info.offset + info.size)
            val visiblePx = clampedEnd - clampedStart
            visiblePx > 0 && visiblePx * 2 >= info.size
        }
    val step = maxOf(1, visibleCards - 1)
    return if (forward) {
        (listState.firstVisibleItemIndex + step).coerceAtMost(itemCount - 1)
    } else {
        (listState.firstVisibleItemIndex - step).coerceAtLeast(0)
    }
}

private fun MetaPreview.toPosterCardModel(
    mark: PosterMark?,
    inWatchlist: Boolean,
): PosterCardModel =
    PosterCardModel(
        id = id,
        title = name,
        posterUrl = poster,
        shape = posterShape,
        releaseInfo = releaseInfo,
        rating = imdbRating,
        mark = mark,
        inWatchlist = inWatchlist,
    )
