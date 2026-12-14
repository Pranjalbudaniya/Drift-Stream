package com.drift.stream.presentation.home

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import com.drift.stream.domain.model.ContinueKind
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.canRemove
import com.drift.stream.domain.model.progress
import com.drift.stream.presentation.poster.HorizontalPosterCarousel
import com.drift.stream.presentation.poster.HoverCardController
import com.drift.stream.presentation.poster.PosterCardModel
import com.drift.stream.presentation.poster.PosterHoverConfig
import com.drift.stream.presentation.poster.PosterMenuActions
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.continue_watching_remove_desc
import com.drift.stream.resources.continue_watching_title
import com.drift.stream.resources.home_continue_up_next
import com.drift.stream.resources.home_continue_up_next_a11y
import org.jetbrains.compose.resources.stringResource

const val CONTINUE_WATCHING_ROW_KEY = "__continue_watching__"

fun shouldScrollContinueToStart(
    previousHeadKey: String?,
    newHeadKey: String?,
    isUserScrolling: Boolean,
): Boolean = previousHeadKey != null && newHeadKey != null && previousHeadKey != newHeadKey && !isUserScrolling

@Composable
internal fun ContinueWatchingRow(
    items: List<ContinueWatchingItem>,
    listState: LazyListState,
    focusController: HomeFocusController,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onRemove: (metaId: String) -> Unit,
    modifier: Modifier = Modifier,
    posterMarks: Map<String, PosterMark> = emptyMap(),
    watchlistIds: Set<String> = emptySet(),
    metaById: Map<String, MetaPreview> = emptyMap(),
    onToggleWatchlist: (MetaPreview) -> Unit = {},
    hoverController: HoverCardController? = null,
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    if (items.isEmpty()) return

    val headKey = items.firstOrNull()?.metaId
    var previousHeadKey by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(headKey) {
        if (shouldScrollContinueToStart(previousHeadKey, headKey, listState.isScrollInProgress)) {
            listState.animateScrollToItem(0)
        }
        previousHeadKey = headKey
    }

    val spacing = DriftTheme.spacing
    val rowHoverSource = remember { MutableInteractionSource() }
    val isHovered by rowHoverSource.collectIsHoveredAsState()
    var hasFocus by remember { mutableStateOf(false) }

    val rowTitle = stringResource(Res.string.continue_watching_title)
    val upNextLabel = stringResource(Res.string.home_continue_up_next)
    val removeLabels =
        items.map { item ->
            stringResource(Res.string.continue_watching_remove_desc, item.name)
        }
    val cardDescriptions =
        items.map { item ->
            if (item.kind == ContinueKind.UP_NEXT) {
                stringResource(Res.string.home_continue_up_next_a11y, item.name)
            } else {
                null
            }
        }

    val cards =
        remember(items, upNextLabel, removeLabels, posterMarks, watchlistIds) {
            items.mapIndexed { index, item ->
                PosterCardModel(
                    id = item.metaId,
                    title = item.name,
                    posterUrl = item.poster,
                    shape = PosterShape.POSTER,
                    mark = posterMarks[item.metaId],
                    inWatchlist = item.metaId in watchlistIds,
                    progress = item.progress,
                    subtitle = continueSubtitle(item, upNextLabel),
                    removeLabel = if (item.canRemove) removeLabels[index] else null,
                    onRemove = if (item.canRemove) ({ onRemove(item.metaId) }) else null,
                )
            }
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = spacing.sm)
                .hoverable(rowHoverSource)
                .onFocusChanged { hasFocus = it.hasFocus },
    ) {
        Text(
            text = rowTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = spacing.xl),
        )
        Spacer(modifier = Modifier.height(spacing.sm))

        HorizontalPosterCarousel(
            rowKey = CONTINUE_WATCHING_ROW_KEY,
            title = rowTitle,
            cards = cards,
            listState = listState,
            focusController = focusController,
            showPagingButtons = isHovered || (hasFocus && LocalInputModality.current.keyboardActive),
            onCardClick = { index ->
                val item = items[index]
                onOpenDetail(item.type, item.metaId, item.name)
            },
            cardAccessibilityDescription = { index -> cardDescriptions[index] },
            cardMenuActions = { index ->
                val item = items[index]
                val resolvedMeta = metaById[item.metaId] ?: item.toMetaPreview()
                PosterMenuActions(
                    inWatchlist = item.metaId in watchlistIds,
                    onPlay = { onOpenDetail(item.type, item.metaId, item.name) },
                    onDetails = { onOpenDetail(item.type, item.metaId, item.name) },
                    onToggleWatchlist = { onToggleWatchlist(resolvedMeta) },
                    onRemoveContinue = if (item.canRemove) ({ onRemove(item.metaId) }) else null,
                )
            },
            hoverController = hoverController,
            cardHoverConfig = { index ->
                hoverController?.let { controller ->
                    val item = items[index]
                    val resolvedMeta = metaById[item.metaId] ?: item.toMetaPreview()
                    PosterHoverConfig(
                        item = resolvedMeta,
                        controller = controller,
                        onPlay = { onOpenDetail(item.type, item.metaId, item.name) },
                        onDetails = { onOpenDetail(item.type, item.metaId, item.name) },
                        onToggleWatchlist = { onToggleWatchlist(resolvedMeta) },
                    )
                }
            },
            onMenuOpenChange = onMenuOpenChange,
        )
    }
}

internal fun ContinueWatchingItem.toMetaPreview(): MetaPreview =
    MetaPreview(
        id = metaId,
        type = type,
        name = name,
        poster = poster,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description = null,
        releaseInfo = null,
        imdbRating = null,
        genres = emptyList(),
    )

private fun continueSubtitle(
    item: ContinueWatchingItem,
    upNextLabel: String,
): String? =
    if (item.kind == ContinueKind.UP_NEXT) {
        upNextLabel
    } else {
        when {
            item.season != null && item.episode != null -> "S${item.season} E${item.episode}"
            item.episode != null -> "E${item.episode}"
            item.season != null -> "S${item.season}"
            else -> null
        }
    }
