package com.drift.stream.presentation.poster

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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.common.PosterImage
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_DESC_MAX_LINES
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_MAX_GENRES
import com.drift.stream.presentation.theme.tokens.HOVER_CARD_TITLE_MAX_LINES
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.hover_card_add_watchlist
import com.drift.stream.resources.hover_card_add_watchlist_desc
import com.drift.stream.resources.hover_card_in_watchlist
import com.drift.stream.resources.hover_card_remove_watchlist_desc
import com.drift.stream.resources.poster_action_details
import com.drift.stream.resources.poster_action_play
import org.jetbrains.compose.resources.stringResource

internal fun computeHoverCardOffset(
    anchorBounds: IntRect,
    windowSize: IntSize,
    popupSize: IntSize,
    gapPx: Int,
    marginPx: Int,
): IntOffset {
    val rightX = anchorBounds.right + gapPx
    val leftX = anchorBounds.left - gapPx - popupSize.width
    val fitsRight = rightX + popupSize.width + marginPx <= windowSize.width
    val preferredX =
        when {
            fitsRight -> rightX
            leftX >= marginPx -> leftX
            else -> rightX
        }
    val maxX = (windowSize.width - popupSize.width - marginPx).coerceAtLeast(marginPx)
    val maxY = (windowSize.height - popupSize.height - marginPx).coerceAtLeast(marginPx)
    return IntOffset(
        x = preferredX.coerceIn(marginPx, maxX),
        y = anchorBounds.top.coerceIn(marginPx, maxY),
    )
}

internal fun formatHoverMetaLine(item: MetaPreview): String? {
    val year = extractReleaseYear(item.releaseInfo)
    val rating = item.imdbRating?.trim()?.takeIf { it.isNotEmpty() }
    val genres =
        item.genres
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(HOVER_CARD_MAX_GENRES)
            .toList()
    val parts =
        buildList {
            if (year != null) add(year)
            if (rating != null) add(rating)
            addAll(genres)
        }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private class BesidePosterPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset =
        computeHoverCardOffset(
            anchorBounds = anchorBounds,
            windowSize = windowSize,
            popupSize = popupContentSize,
            gapPx = gapPx,
            marginPx = marginPx,
        )
}

@Composable
internal fun PosterHoverEffect(
    cardKey: String,
    isHovered: Boolean,
    hoverConfig: PosterHoverConfig?,
) {
    val hoverController = hoverConfig?.controller ?: return
    val currentHoverConfig by rememberUpdatedState(hoverConfig)
    LaunchedEffect(hoverController, cardKey, isHovered) {
        val item = currentHoverConfig.item
        if (isHovered) {
            hoverController.onPosterEnter(HoverCardTarget(cardKey = cardKey, item = item))
        } else {
            hoverController.onPosterExit(cardKey)
        }
    }
    DisposableEffect(hoverController, cardKey) {
        onDispose { hoverController.onPosterExit(cardKey, disposed = true) }
    }
}

@Composable
internal fun PosterHoverCardPopup(
    item: MetaPreview,
    inWatchlist: Boolean,
    controller: HoverCardController,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDetails: () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val density = LocalDensity.current
    val inputModality = LocalInputModality.current
    val cardHoverSource = remember { MutableInteractionSource() }
    val isCardHovered by cardHoverSource.collectIsHoveredAsState()
    val gapPx = with(density) { dimensions.hoverCardAnchorGap.roundToPx() }
    val marginPx = with(density) { dimensions.hoverCardViewportMargin.roundToPx() }
    val positionProvider =
        remember(gapPx, marginPx) {
            BesidePosterPositionProvider(gapPx = gapPx, marginPx = marginPx)
        }

    LaunchedEffect(controller, isCardHovered) {
        controller.onCardHoverChanged(isCardHovered)
    }

    DisposableEffect(controller) {
        onDispose { controller.onCardHoverChanged(false) }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = { controller.dismiss() },
        properties = PopupProperties(focusable = false),
    ) {
        PosterHoverCardSurface(
            item = item,
            inWatchlist = inWatchlist,
            onPlay = {
                controller.dismiss(clearHover = true)
                onPlay()
            },
            onToggleWatchlist = onToggleWatchlist,
            onDetails = {
                controller.dismiss(clearHover = true)
                onDetails()
            },
            modifier =
                Modifier
                    .trackInputModality(inputModality)
                    .focusProperties { canFocus = false }
                    .hoverable(cardHoverSource),
        )
    }
}

@Composable
internal fun PosterHoverCardSurface(
    item: MetaPreview,
    inWatchlist: Boolean,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val metaLine = remember(item) { formatHoverMetaLine(item) }
    val description = remember(item.description) { item.description?.trim()?.takeIf { it.isNotEmpty() } }

    Surface(
        modifier = modifier.width(dimensions.hoverCardWidth),
        shape = DriftTheme.shapes.card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = spacing.sm,
        shadowElevation = spacing.sm,
    ) {
        Column {
            PosterImage(
                url = item.background ?: item.poster,
                name = item.name,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(dimensions.hoverCardImageHeight),
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = HOVER_CARD_TITLE_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metaLine != null) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (description != null) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = HOVER_CARD_DESC_MAX_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(spacing.xs))
                HoverCardActionsRow(
                    title = item.name,
                    inWatchlist = inWatchlist,
                    onPlay = onPlay,
                    onToggleWatchlist = onToggleWatchlist,
                    onDetails = onDetails,
                )
            }
        }
    }
}

@Composable
private fun HoverCardActionsRow(
    title: String,
    inWatchlist: Boolean,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDetails: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val buttonPadding = PaddingValues(horizontal = spacing.sm, vertical = spacing.xs)
    val watchlistA11y =
        if (inWatchlist) {
            stringResource(Res.string.hover_card_remove_watchlist_desc, title)
        } else {
            stringResource(Res.string.hover_card_add_watchlist_desc, title)
        }
    val watchlistLabel =
        if (inWatchlist) {
            stringResource(Res.string.hover_card_in_watchlist)
        } else {
            stringResource(Res.string.hover_card_add_watchlist)
        }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onPlay,
            shape = DriftTheme.shapes.button,
            contentPadding = buttonPadding,
            modifier = Modifier.focusProperties { canFocus = false }.pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(text = stringResource(Res.string.poster_action_play), maxLines = 1, softWrap = false)
        }

        if (inWatchlist) {
            FilledTonalButton(
                onClick = onToggleWatchlist,
                shape = DriftTheme.shapes.button,
                contentPadding = buttonPadding,
                modifier =
                    Modifier
                        .focusProperties { canFocus = false }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = watchlistA11y },
            ) {
                Icon(
                    imageVector = HomeIcons.Bookmark,
                    contentDescription = null,
                    modifier = Modifier.size(dimensions.posterBadgeIconSize),
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(text = watchlistLabel, maxLines = 1, softWrap = false)
            }
        } else {
            OutlinedButton(
                onClick = onToggleWatchlist,
                shape = DriftTheme.shapes.button,
                contentPadding = buttonPadding,
                modifier =
                    Modifier
                        .focusProperties { canFocus = false }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = watchlistA11y },
            ) {
                Icon(
                    imageVector = HomeIcons.BookmarkBorder,
                    contentDescription = null,
                    modifier = Modifier.size(dimensions.posterBadgeIconSize),
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(text = watchlistLabel, maxLines = 1, softWrap = false)
            }
        }

        OutlinedButton(
            onClick = onDetails,
            shape = DriftTheme.shapes.button,
            contentPadding = buttonPadding,
            modifier = Modifier.focusProperties { canFocus = false }.pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(text = stringResource(Res.string.poster_action_details), maxLines = 1, softWrap = false)
        }
    }
}

@Preview
@Composable
internal fun PosterHoverCardPreviewLight() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Box(modifier = Modifier.padding(DriftTheme.spacing.lg)) {
            PosterHoverCardSurface(
                item = sampleHoverPreviewMeta(),
                inWatchlist = false,
                onPlay = {},
                onToggleWatchlist = {},
                onDetails = {},
            )
        }
    }
}

@Preview
@Composable
internal fun PosterHoverCardPreviewDark() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Box(modifier = Modifier.padding(DriftTheme.spacing.lg)) {
            PosterHoverCardSurface(
                item = sampleHoverPreviewMeta(),
                inWatchlist = true,
                onPlay = {},
                onToggleWatchlist = {},
                onDetails = {},
            )
        }
    }
}

private fun sampleHoverPreviewMeta(): MetaPreview =
    MetaPreview(
        id = "tt1375666",
        type = "movie",
        name = "Inception",
        poster = null,
        posterShape = PosterShape.POSTER,
        background = null,
        logo = null,
        description =
            "A thief who steals corporate secrets through the use of dream-sharing technology " +
                "is given the inverse task of planting an idea into the mind of a CEO.",
        releaseInfo = "2010",
        imdbRating = "8.8",
        genres = listOf("Action", "Sci-Fi", "Thriller", "Mystery"),
    )
