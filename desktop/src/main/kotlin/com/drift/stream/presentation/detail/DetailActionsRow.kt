package com.drift.stream.presentation.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.usecase.WatchAction
import com.drift.stream.presentation.common.handleDropdownMenuKeyEvent
import com.drift.stream.presentation.common.isContextMenuShortcut
import com.drift.stream.presentation.common.toDisplayLabel
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.detail_choose_source_a11y
import com.drift.stream.resources.detail_download
import com.drift.stream.resources.detail_play
import com.drift.stream.resources.detail_trailer
import com.drift.stream.resources.detail_watch_options
import com.drift.stream.resources.detail_watchlist_add
import com.drift.stream.resources.detail_watchlist_add_desc
import com.drift.stream.resources.detail_watchlist_in
import com.drift.stream.resources.detail_watchlist_menu_desc
import com.drift.stream.resources.detail_watchlist_remove_desc
import com.drift.stream.resources.list_status_remove
import org.jetbrains.compose.resources.stringResource

private const val PILL_HALF_PERCENT = 50

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailActionsRow(
    state: DetailUiState.Content,
    watchlistMenuOpen: Boolean,
    onWatchlistMenuOpenChange: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onEvent: (DetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        PrimaryPlayButton(
            primaryPlay = state.primaryPlay,
            onPlayMain = { onEvent(DetailEvent.PlayMain) },
            onChooseSource = { onEvent(DetailEvent.ChooseSource) },
        )

        if (state.trailerUrl != null) {
            var trailerFocused by remember { mutableStateOf(false) }
            OutlinedButton(
                onClick = { onEvent(DetailEvent.OpenTrailer) },
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { trailerFocused = it.isFocused }
                        .driftFocusRing(focused = trailerFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    imageVector = HomeIcons.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(
                    text = stringResource(Res.string.detail_trailer),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        WatchlistControl(
            title = state.meta.name,
            inWatchlist = state.inWatchlist,
            listStatus = state.listStatus,
            menuOpen = watchlistMenuOpen,
            onMenuOpenChange = onWatchlistMenuOpenChange,
            onToggleWatchlist = { onEvent(DetailEvent.ToggleWatchlist) },
            onSelectStatus = { onEvent(DetailEvent.SetListStatus(it)) },
        )

        WatchOptionsControl(
            expanded = state.showWatchOptionsSheet,
            actions = state.watchActions,
            onOpen = { onEvent(DetailEvent.OpenWatchOptions) },
            onDismiss = { onEvent(DetailEvent.DismissWatchOptions) },
            onAction = { onEvent(DetailEvent.ApplyWatchAction(it)) },
        )

        if (state.meta.type.equals("movie", ignoreCase = true)) {
            var downloadFocused by remember { mutableStateOf(false) }
            OutlinedButton(
                onClick = onDownloadClick,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { downloadFocused = it.isFocused }
                        .driftFocusRing(focused = downloadFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    imageVector = NavIcons.Downloads,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(
                    text = stringResource(Res.string.detail_download),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PrimaryPlayButton(
    primaryPlay: PrimaryPlayState,
    onPlayMain: () -> Unit,
    onChooseSource: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val shape = DriftTheme.shapes.button
    var focused by remember { mutableStateOf(false) }

    when (primaryPlay) {
        is PrimaryPlayState.NotReady -> {
            Button(
                onClick = {},
                enabled = false,
                shape = shape,
                modifier =
                    Modifier
                        .onFocusChanged { focused = it.isFocused }
                        .driftFocusRing(focused = focused, shape = shape),
            ) {
                Icon(
                    imageVector = HomeIcons.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(stringResource(Res.string.detail_play))
            }
        }

        is PrimaryPlayState.Ready -> {
            val baseLabel = formatPrimaryLabel(primaryPlay)
            val resumeVisuals =
                (primaryPlay.intent as? PlayIntent.Resume)?.let { formatResumeVisuals(it) }
            val a11yDesc = resumeVisuals?.accessibilityDescription
            val isResumable = primaryPlay.intent is PlayIntent.Resume && primaryPlay.isEnabled
            val chooseSourceLabel = stringResource(Res.string.detail_choose_source_a11y)
            val a11yModifier =
                if (a11yDesc != null) {
                    Modifier.semantics { contentDescription = a11yDesc }
                } else {
                    Modifier
                }

            Box(modifier = Modifier.width(IntrinsicSize.Max).clip(shape)) {
                if (isResumable) {
                    val containerColor = MaterialTheme.colorScheme.primary
                    val contentColor = MaterialTheme.colorScheme.onPrimary
                    Surface(
                        shape = shape,
                        color = containerColor,
                        contentColor = contentColor,
                        modifier =
                            Modifier
                                .onFocusChanged { focused = it.isFocused }
                                .driftFocusRing(focused = focused, shape = shape)
                                .pointerHoverIcon(PointerIcon.Hand)
                                .combinedClickable(
                                    enabled = primaryPlay.isEnabled,
                                    onClick = onPlayMain,
                                    onLongClick = onChooseSource,
                                    onLongClickLabel = chooseSourceLabel,
                                    role = Role.Button,
                                ).then(a11yModifier),
                    ) {
                        PrimaryButtonContent(
                            baseLabel = baseLabel,
                            timeLeft = resumeVisuals?.timeLeft,
                            modifier =
                                Modifier
                                    .defaultMinSize(
                                        minWidth = ButtonDefaults.MinWidth,
                                        minHeight = ButtonDefaults.MinHeight,
                                    ).padding(ButtonDefaults.ContentPadding),
                        )
                    }
                } else {
                    Button(
                        onClick = onPlayMain,
                        enabled = primaryPlay.isEnabled,
                        shape = shape,
                        modifier =
                            Modifier
                                .onFocusChanged { focused = it.isFocused }
                                .driftFocusRing(focused = focused, shape = shape)
                                .then(
                                    if (primaryPlay.isEnabled) {
                                        Modifier.pointerHoverIcon(PointerIcon.Hand)
                                    } else {
                                        Modifier
                                    },
                                ).then(a11yModifier),
                    ) {
                        PrimaryButtonContent(
                            baseLabel = baseLabel,
                            timeLeft = resumeVisuals?.timeLeft,
                        )
                    }
                }

                if (resumeVisuals != null && resumeVisuals.progressFraction > 0f) {
                    LinearProgressIndicator(
                        progress = { resumeVisuals.progressFraction },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = spacing.md)
                                .align(Alignment.BottomCenter)
                                .height(dimensions.detailProgressBarHeight),
                        color = MaterialTheme.colorScheme.onPrimary,
                        trackColor = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryButtonContent(
    baseLabel: String,
    timeLeft: String?,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = HomeIcons.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Spacer(modifier = Modifier.width(spacing.xs))
        Text(
            text = baseLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (timeLeft != null) {
            Spacer(modifier = Modifier.width(spacing.xs))
            Text(
                text = timeLeft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WatchlistControl(
    title: String,
    inWatchlist: Boolean,
    listStatus: ListStatus?,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onToggleWatchlist: () -> Unit,
    onSelectStatus: (ListStatus?) -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var toggleFocused by remember { mutableStateOf(false) }
    var menuButtonFocused by remember { mutableStateOf(false) }
    val menuTriggerRequester = remember { FocusRequester() }
    var restoreTriggerFocusTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(restoreTriggerFocusTick) {
        if (restoreTriggerFocusTick > 0) {
            menuTriggerRequester.requestFocus()
        }
    }

    val buttonLabel =
        when {
            listStatus != null -> listStatus.toDisplayLabel()
            inWatchlist -> stringResource(Res.string.detail_watchlist_in)
            else -> stringResource(Res.string.detail_watchlist_add)
        }
    val toggleDesc =
        if (inWatchlist) {
            stringResource(Res.string.detail_watchlist_remove_desc, title)
        } else {
            stringResource(Res.string.detail_watchlist_add_desc, title)
        }
    val menuDesc = stringResource(Res.string.detail_watchlist_menu_desc, title)

    val leftHalfShape = RoundedCornerShape(topStartPercent = PILL_HALF_PERCENT, bottomStartPercent = PILL_HALF_PERCENT)
    val rightHalfShape = RoundedCornerShape(topEndPercent = PILL_HALF_PERCENT, bottomEndPercent = PILL_HALF_PERCENT)
    val toggleInteraction = remember { MutableInteractionSource() }
    val menuInteraction = remember { MutableInteractionSource() }

    Box {
        Surface(
            shape = DriftTheme.shapes.button,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            border = BorderStroke(dimensions.detailChipBorderWidth, MaterialTheme.colorScheme.outline),
            modifier = Modifier.height(ButtonDefaults.MinHeight),
        ) {
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .clip(leftHalfShape)
                            .onFocusChanged { toggleFocused = it.isFocused }
                            .driftFocusRing(focused = toggleFocused, shape = leftHalfShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                interactionSource = toggleInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onToggleWatchlist,
                            ).onPreviewKeyEvent { event ->
                                val openShortcut = event.isContextMenuShortcut()
                                if (openShortcut) {
                                    onMenuOpenChange(true)
                                }
                                openShortcut
                            }.semantics { contentDescription = toggleDesc }
                            .padding(start = spacing.lg, end = spacing.md),
                ) {
                    if (inWatchlist) {
                        Icon(
                            imageVector = HomeIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(modifier = Modifier.width(spacing.xs))
                    }
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .width(dimensions.detailChipBorderWidth)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outlineVariant),
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .clip(rightHalfShape)
                            .focusRequester(menuTriggerRequester)
                            .onFocusChanged { menuButtonFocused = it.isFocused }
                            .driftFocusRing(focused = menuButtonFocused, shape = rightHalfShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(
                                interactionSource = menuInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = { onMenuOpenChange(true) },
                            ).semantics { contentDescription = menuDesc }
                            .padding(start = spacing.sm, end = spacing.md),
                ) {
                    Icon(
                        imageVector = HomeIcons.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(dimensions.detailActionIconSize),
                    )
                }
            }
        }

        WatchlistStatusMenu(
            expanded = menuOpen,
            inWatchlist = inWatchlist,
            currentStatus = listStatus,
            onSelectStatus = { status ->
                onMenuOpenChange(false)
                onSelectStatus(status)
            },
            onDismiss = {
                onMenuOpenChange(false)
                restoreTriggerFocusTick++
            },
        )
    }
}

@Composable
private fun WatchlistStatusMenu(
    expanded: Boolean,
    inWatchlist: Boolean,
    currentStatus: ListStatus?,
    onSelectStatus: (ListStatus?) -> Unit,
    onDismiss: () -> Unit,
) {
    val statuses = ListStatus.entries
    val totalItems = statuses.size + if (inWatchlist) 1 else 0
    val itemRequesters = remember(totalItems) { List(totalItems) { FocusRequester() } }
    var focusedIndex by remember(totalItems) { mutableIntStateOf(0) }
    val inputModality = LocalInputModality.current

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier =
            Modifier
                .trackInputModality(inputModality)
                .onPreviewKeyEvent { event ->
                    handleDropdownMenuKeyEvent(
                        event = event,
                        itemCount = totalItems,
                        focusedIndex = focusedIndex,
                        onFocusIndex = { idx ->
                            focusedIndex = idx
                            itemRequesters.getOrNull(idx)?.requestFocus()
                        },
                        onDismiss = onDismiss,
                    )
                },
    ) {
        LaunchedEffect(expanded, totalItems) {
            if (expanded) {
                focusedIndex = 0
                withFrameNanos { }
                itemRequesters.firstOrNull()?.requestFocus()
            }
        }

        statuses.forEachIndexed { index, status ->
            val selected = status == currentStatus
            ActionDropdownItem(
                label = status.toDisplayLabel(),
                selected = selected,
                isDestructive = false,
                requester = itemRequesters[index],
                onFocused = { focusedIndex = index },
                onClick = { onSelectStatus(status) },
            )
        }

        if (inWatchlist) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val removeIndex = statuses.size
            ActionDropdownItem(
                label = stringResource(Res.string.list_status_remove),
                selected = false,
                isDestructive = true,
                requester = itemRequesters[removeIndex],
                onFocused = { focusedIndex = removeIndex },
                onClick = { onSelectStatus(null) },
            )
        }
    }
}

@Composable
private fun WatchOptionsControl(
    expanded: Boolean,
    actions: List<WatchAction>,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onAction: (WatchAction) -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var focused by remember { mutableStateOf(false) }
    val buttonRequester = remember { FocusRequester() }
    var restoreFocusTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(restoreFocusTick) {
        if (restoreFocusTick > 0) {
            buttonRequester.requestFocus()
        }
    }

    Box {
        OutlinedButton(
            onClick = onOpen,
            shape = DriftTheme.shapes.button,
            modifier =
                Modifier
                    .focusRequester(buttonRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .driftFocusRing(focused = focused, shape = DriftTheme.shapes.button)
                    .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(
                text = stringResource(Res.string.detail_watch_options),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Icon(
                imageVector = HomeIcons.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(dimensions.detailActionIconSize),
            )
        }

        WatchOptionsMenu(
            expanded = expanded,
            actions = actions,
            onDismiss = {
                onDismiss()
                restoreFocusTick++
            },
            onAction = onAction,
        )
    }
}

@Composable
private fun WatchOptionsMenu(
    expanded: Boolean,
    actions: List<WatchAction>,
    onDismiss: () -> Unit,
    onAction: (WatchAction) -> Unit,
) {
    val itemRequesters = remember(actions.size) { List(actions.size) { FocusRequester() } }
    var focusedIndex by remember(actions.size) { mutableIntStateOf(0) }
    val inputModality = LocalInputModality.current

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier =
            Modifier
                .trackInputModality(inputModality)
                .onPreviewKeyEvent { event ->
                    handleDropdownMenuKeyEvent(
                        event = event,
                        itemCount = actions.size,
                        focusedIndex = focusedIndex,
                        onFocusIndex = { idx ->
                            focusedIndex = idx
                            itemRequesters.getOrNull(idx)?.requestFocus()
                        },
                        onDismiss = onDismiss,
                    )
                },
    ) {
        LaunchedEffect(expanded, actions.size) {
            if (expanded) {
                focusedIndex = 0
                withFrameNanos { }
                itemRequesters.firstOrNull()?.requestFocus()
            }
        }

        actions.forEachIndexed { index, action ->
            ActionDropdownItem(
                label = formatWatchActionLabel(action),
                selected = false,
                isDestructive = action is WatchAction.RemoveFromContinue,
                requester = itemRequesters[index],
                onFocused = { focusedIndex = index },
                onClick = { onAction(action) },
            )
        }
    }
}

@Composable
private fun ActionDropdownItem(
    label: String,
    selected: Boolean,
    isDestructive: Boolean,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    var focused by remember { mutableStateOf(false) }
    val tint =
        if (isDestructive) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        }

    DropdownMenuItem(
        text = { Text(text = label, color = tint) },
        leadingIcon = {
            if (selected) {
                Icon(
                    imageVector = HomeIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(dimensions.detailActionIconSize),
                )
            } else {
                Spacer(modifier = Modifier.size(dimensions.detailActionIconSize))
            }
        },
        onClick = onClick,
        modifier =
            Modifier
                .focusRequester(requester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused) {
                        onFocused()
                    }
                }.driftFocusRing(focused = focused, shape = DriftTheme.shapes.button)
                .pointerHoverIcon(PointerIcon.Hand),
    )
}
