package com.drift.stream.presentation.poster

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.presentation.common.PosterImage
import com.drift.stream.presentation.common.isContextMenuShortcut
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.poster_mark_watched
import com.drift.stream.resources.poster_mark_watching
import com.drift.stream.resources.poster_mark_watchlist
import org.jetbrains.compose.resources.stringResource

private const val REMOVE_SURFACE_ALPHA = 0.85f
private val YEAR_REGEX = Regex("""\b(\d{4})\b""")

data class PosterMenuActions(
    val inWatchlist: Boolean,
    val onPlay: () -> Unit,
    val onDetails: () -> Unit,
    val onToggleWatchlist: () -> Unit,
    val onRemoveContinue: (() -> Unit)? = null,
)

data class PosterCardModel(
    val id: String,
    val title: String,
    val posterUrl: String?,
    val shape: PosterShape = PosterShape.POSTER,
    val releaseInfo: String? = null,
    val rating: String? = null,
    val mark: PosterMark? = null,
    val inWatchlist: Boolean = false,
    val progress: Float? = null,
    val subtitle: String? = null,
    val removeLabel: String? = null,
    val onRemove: (() -> Unit)? = null,
)

@Composable
fun PosterCard(
    model: PosterCardModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rowKey: String = "",
    index: Int = 0,
    focusController: PosterFocusController? = null,
    cardAccessibilityDescription: String? = null,
    menuActions: PosterMenuActions? = null,
    hoverConfig: PosterHoverConfig? = null,
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val posterShape = DriftTheme.shapes.poster
    val width = posterWidthFor(model.shape)
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    var isFocused by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var reportedMenuOpen by remember { mutableStateOf(false) }
    var restoreFocusTick by remember { mutableIntStateOf(0) }
    val cardKey = "$rowKey|$index|${model.id}"
    val hoverController = hoverConfig?.controller
    val keyboardActive = LocalInputModality.current.keyboardActive
    val localRequester =
        remember(rowKey, index, focusController) {
            focusController?.requesterFor(rowKey, index) ?: FocusRequester()
        }

    LaunchedEffect(menuExpanded) {
        if (reportedMenuOpen != menuExpanded) {
            reportedMenuOpen = menuExpanded
            onMenuOpenChange(menuExpanded)
        }
    }

    PosterHoverEffect(cardKey = cardKey, isHovered = isHovered, hoverConfig = hoverConfig)

    DisposableEffect(Unit) {
        onDispose {
            if (reportedMenuOpen) {
                reportedMenuOpen = false
                onMenuOpenChange(false)
            }
        }
    }

    LaunchedEffect(restoreFocusTick) {
        if (restoreFocusTick > 0) {
            localRequester.requestFocus()
        }
    }

    if (focusController != null) {
        DisposableEffect(focusController, rowKey, index) {
            focusController.setAttached(rowKey, index, true)
            onDispose { focusController.setAttached(rowKey, index, false) }
        }
    }

    val year = remember(model.releaseInfo) { extractReleaseYear(model.releaseInfo) }
    val rating = remember(model.rating) { model.rating?.trim()?.takeIf { it.isNotEmpty() } }
    val showRemove =
        model.onRemove != null &&
            model.removeLabel != null &&
            (isHovered || (isFocused && keyboardActive))

    Column(
        modifier =
            modifier
                .width(width)
                .focusRequester(localRequester)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    if (focusState.isFocused) {
                        focusController?.recordFocused(rowKey, index)
                    }
                }.focusProperties {
                    canFocus = focusController?.canAcceptFocus(rowKey, index) ?: true
                }.cardKeyNavigation(
                    controller = focusController,
                    rowKey = rowKey,
                    index = index,
                    onActivate = onClick,
                    onDelete = model.onRemove,
                ).posterOverlayTriggers(
                    menuActions = menuActions,
                    onOpenMenu = {
                        hoverController?.dismiss(clearHover = true)
                        menuExpanded = true
                    },
                ).driftFocusRing(focused = isFocused, shape = posterShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = hoverSource,
                    indication = null,
                    onClick = {
                        localRequester.requestFocus()
                        onClick()
                    },
                ).then(
                    if (cardAccessibilityDescription != null) {
                        Modifier.semantics { contentDescription = cardAccessibilityDescription }
                    } else {
                        Modifier
                    },
                ),
    ) {
        PosterArtworkBox(
            model = model,
            showRemove = showRemove,
            height = dimensions.posterRowImageHeight,
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = model.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        PosterMetadataLine(
            subtitle = model.subtitle,
            year = year,
            rating = rating,
        )
        PosterCardOverlays(
            cardKey = cardKey,
            inWatchlist = model.inWatchlist,
            menuActions = menuActions,
            menuExpanded = menuExpanded,
            hoverConfig = hoverConfig,
            onDismissMenu = {
                menuExpanded = false
                restoreFocusTick++
            },
            onCloseAfterAction = { menuExpanded = false },
        )
    }
}

@Composable
private fun PosterCardOverlays(
    cardKey: String,
    inWatchlist: Boolean,
    menuActions: PosterMenuActions?,
    menuExpanded: Boolean,
    hoverConfig: PosterHoverConfig?,
    onDismissMenu: () -> Unit,
    onCloseAfterAction: () -> Unit,
) {
    if (menuActions != null) {
        PosterContextMenu(
            expanded = menuExpanded,
            actions = menuActions,
            onDismiss = onDismissMenu,
            onCloseAfterAction = onCloseAfterAction,
        )
    }
    if (hoverConfig != null && hoverConfig.controller.openTarget?.cardKey == cardKey) {
        PosterHoverCardPopup(
            item = hoverConfig.item,
            inWatchlist = inWatchlist,
            controller = hoverConfig.controller,
            onPlay = hoverConfig.onPlay,
            onToggleWatchlist = hoverConfig.onToggleWatchlist,
            onDetails = hoverConfig.onDetails,
        )
    }
}

@Composable
private fun Modifier.posterOverlayTriggers(
    menuActions: PosterMenuActions?,
    onOpenMenu: () -> Unit,
): Modifier {
    if (menuActions == null) return this
    return onPreviewKeyEvent { event ->
        val triggered = event.isContextMenuShortcut()
        if (triggered) onOpenMenu()
        triggered
    }.posterContextMenuTrigger(enabled = true, onOpen = onOpenMenu)
}

@Composable
private fun PosterArtworkBox(
    model: PosterCardModel,
    showRemove: Boolean,
    height: Dp,
) {
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val posterShape = DriftTheme.shapes.poster

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(posterShape),
    ) {
        PosterImage(
            url = model.posterUrl,
            name = model.title,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        if (model.progress != null) {
            val clamped = model.progress.coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { clamped },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(dimensions.posterProgressHeight),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        if (showRemove && model.removeLabel != null && model.onRemove != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = REMOVE_SURFACE_ALPHA),
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(spacing.xs)
                        .size(dimensions.posterRemoveButtonSize)
                        .clip(CircleShape)
                        .focusProperties { canFocus = false }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics {
                            role = Role.Button
                            contentDescription = model.removeLabel
                        }.clickable(onClick = model.onRemove),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AddonIcons.Close,
                        contentDescription = null,
                        modifier = Modifier.size(dimensions.posterRemoveIconSize),
                    )
                }
            }
        } else if (model.mark != null || model.inWatchlist) {
            PosterArtworkBadges(
                mark = model.mark,
                inWatchlist = model.inWatchlist,
                modifier = Modifier.align(Alignment.TopEnd).padding(spacing.xs),
            )
        }
    }
}

@Composable
private fun PosterArtworkBadges(
    mark: PosterMark?,
    inWatchlist: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (inWatchlist) {
            PosterStatusBadge(
                icon = HomeIcons.Bookmark,
                contentDescription = stringResource(Res.string.poster_mark_watchlist),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        if (mark != null) {
            val icon =
                when (mark) {
                    PosterMark.WATCHED -> HomeIcons.Check
                    PosterMark.WATCHING -> HomeIcons.PlayArrow
                }
            val desc =
                when (mark) {
                    PosterMark.WATCHED -> stringResource(Res.string.poster_mark_watched)
                    PosterMark.WATCHING -> stringResource(Res.string.poster_mark_watching)
                }
            PosterStatusBadge(
                icon = icon,
                contentDescription = desc,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
private fun PosterStatusBadge(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
) {
    val dimensions = DriftTheme.dimensions
    Box(
        modifier =
            Modifier
                .size(dimensions.posterBadgeSize)
                .clip(CircleShape)
                .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(dimensions.posterBadgeIconSize),
        )
    }
}

@Composable
private fun PosterMetadataLine(
    subtitle: String?,
    year: String?,
    rating: String?,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions

    when {
        !subtitle.isNullOrBlank() -> {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        year != null || rating != null -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (year != null) {
                    Text(
                        text = year,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (rating != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = HomeIcons.Star,
                            contentDescription = null,
                            tint = DriftTheme.extended.ratingStar,
                            modifier = Modifier.size(dimensions.homeRatingIconSize),
                        )
                        Text(
                            text = rating,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun posterWidthFor(shape: PosterShape): Dp {
    val dimensions = DriftTheme.dimensions
    return when (shape) {
        PosterShape.POSTER -> dimensions.posterCardWidth
        PosterShape.SQUARE -> dimensions.posterSquareWidth
        PosterShape.LANDSCAPE -> dimensions.posterLandscapeWidth
    }
}

internal fun extractReleaseYear(releaseInfo: String?): String? =
    releaseInfo
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.let { YEAR_REGEX.find(it)?.groupValues?.getOrNull(1) }

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.posterContextMenuTrigger(
    enabled: Boolean,
    onOpen: () -> Unit,
): Modifier {
    if (!enabled) return this
    val currentOnOpen by rememberUpdatedState(onOpen)
    return pointerInput(enabled) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.type == PointerEventType.Press && event.button == PointerButton.Secondary) {
                    event.changes.forEach { it.consume() }
                    currentOnOpen()
                }
            }
        }
    }
}

internal fun MetaPreview.toPosterCardModel(
    mark: PosterMark?,
    inWatchlist: Boolean,
    shape: PosterShape = posterShape,
): PosterCardModel =
    PosterCardModel(
        id = id,
        title = name,
        posterUrl = poster,
        shape = shape,
        releaseInfo = releaseInfo,
        rating = imdbRating,
        mark = mark,
        inWatchlist = inWatchlist,
    )
