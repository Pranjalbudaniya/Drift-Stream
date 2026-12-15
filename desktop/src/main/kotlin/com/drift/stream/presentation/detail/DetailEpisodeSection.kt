package com.drift.stream.presentation.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.drift.stream.domain.model.EpisodeProgress
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.usecase.isReleased
import com.drift.stream.presentation.common.PosterImage
import com.drift.stream.presentation.common.handleDropdownMenuKeyEvent
import com.drift.stream.presentation.common.isContextMenuShortcut
import com.drift.stream.presentation.home.hasShortcutModifiers
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.detail_download_desc
import com.drift.stream.resources.detail_episode_count
import com.drift.stream.resources.detail_episode_title
import com.drift.stream.resources.detail_mark_as_unwatched
import com.drift.stream.resources.detail_mark_as_watched
import com.drift.stream.resources.detail_no_episodes
import com.drift.stream.resources.detail_not_released
import com.drift.stream.resources.detail_play
import com.drift.stream.resources.detail_season_count
import com.drift.stream.resources.detail_seasons_episodes_summary
import com.drift.stream.resources.poster_mark_watched
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val MAX_FOCUS_WAIT_FRAMES = 6
private const val UNRELEASED_EPISODE_ALPHA = 0.55f
private const val EPISODE_OVERVIEW_MAX_LINES = 2
private const val EPISODE_MENU_ITEMS_COUNT = 2
private const val DISABLED_ICON_ALPHA = 0.38f

@Stable
internal class EpisodeListFocusController(
    private val columnState: LazyListState,
    private val scope: CoroutineScope,
    private val focusManager: FocusManager,
) {
    private var episodeCount = 0
    private var startLazyIndex = 0
    private var activeIndex by mutableIntStateOf(0)
    private var tabEscapeKeepIndex by mutableIntStateOf(-1)
    private val requesters = mutableMapOf<Int, FocusRequester>()
    private val attached = mutableStateMapOf<Int, Boolean>()
    private var scrollJob: Job? = null

    fun updateLayout(
        count: Int,
        firstLazyIndex: Int,
    ) {
        episodeCount = count.coerceAtLeast(0)
        startLazyIndex = firstLazyIndex
        if (episodeCount == 0) {
            activeIndex = 0
        } else {
            activeIndex = activeIndex.coerceIn(0, episodeCount - 1)
        }
    }

    fun requesterFor(index: Int): FocusRequester = requesters.getOrPut(index) { FocusRequester() }

    fun setAttached(
        index: Int,
        isAttached: Boolean,
    ) {
        if (isAttached) attached[index] = true else attached.remove(index)
    }

    fun recordFocused(index: Int) {
        activeIndex = index
    }

    fun canAcceptFocus(index: Int): Boolean =
        tabEscapeKeepIndex == index || (tabEscapeKeepIndex == -1 && index == activeIndex)

    fun handleKeyEvent(
        index: Int,
        event: KeyEvent,
        onActivate: () -> Unit,
        onOpenMenu: () -> Unit,
    ): Boolean =
        when {
            event.type != KeyEventType.KeyDown -> {
                false
            }

            event.isContextMenuShortcut() -> {
                onOpenMenu()
                true
            }

            event.hasShortcutModifiers() -> {
                false
            }

            else -> {
                dispatchEpisodeNavigationKey(index, event, onActivate)
            }
        }

    private fun dispatchEpisodeNavigationKey(
        index: Int,
        event: KeyEvent,
        onActivate: () -> Unit,
    ): Boolean =
        when (event.key) {
            Key.Enter, Key.NumPadEnter -> {
                onActivate()
                true
            }

            Key.Tab -> {
                handleTab(index, backwards = event.isShiftPressed)
                true
            }

            Key.DirectionUp -> {
                focusItem(index - 1)
            }

            Key.DirectionDown -> {
                focusItem(index + 1)
            }

            Key.MoveHome -> {
                focusItem(0)
            }

            Key.MoveEnd -> {
                focusItem(episodeCount - 1)
            }

            else -> {
                false
            }
        }

    private fun handleTab(
        index: Int,
        backwards: Boolean,
    ) {
        tabEscapeKeepIndex = index
        try {
            focusManager.moveFocus(if (backwards) FocusDirection.Previous else FocusDirection.Next)
        } finally {
            tabEscapeKeepIndex = -1
        }
    }

    private fun focusItem(targetIndex: Int): Boolean {
        if (episodeCount <= 0) return false
        val target = targetIndex.coerceIn(0, episodeCount - 1)
        activeIndex = target
        val requester = requesterFor(target)
        val lazyIndex = startLazyIndex + target
        if (attached[target] == true && isLazyItemFullyVisible(columnState, lazyIndex)) {
            requester.requestFocus()
        } else {
            scrollAndFocus(target, lazyIndex, requester)
        }
        return true
    }

    private fun scrollAndFocus(
        target: Int,
        lazyIndex: Int,
        requester: FocusRequester,
    ) {
        scrollJob?.cancel()
        scrollJob =
            scope.launch {
                columnState.scrollToItem(lazyIndex)
                repeat(MAX_FOCUS_WAIT_FRAMES) {
                    withFrameNanos { }
                    if (attached[target] == true) {
                        requester.requestFocus()
                        return@launch
                    }
                }
            }
    }
}

internal data class EpisodeListSectionConfig(
    val seasons: List<SeasonGroup>,
    val selectedSeason: Int?,
    val activeEpisodes: List<Video>,
    val episodeProgress: Map<String, EpisodeProgress>,
    val openEpisodeMenuVideoId: String?,
    val onOpenEpisodeMenuChange: (String?) -> Unit,
    val focusController: EpisodeListFocusController,
    val onSelectSeason: (Int?) -> Unit,
    val onPlayEpisode: (String) -> Unit,
    val onToggleWatched: (String) -> Unit,
    val onDownloadEpisode: (String) -> Unit,
    val nowMillis: Long,
    val containerModifier: Modifier,
)

private data class SeasonTabKeyInput(
    val index: Int,
    val lastIndex: Int,
    val event: KeyEvent,
    val focusManager: FocusManager,
)

private fun isLazyItemFullyVisible(
    listState: LazyListState,
    index: Int,
): Boolean {
    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    val start = listState.layoutInfo.viewportStartOffset
    val end = listState.layoutInfo.viewportEndOffset
    return info.offset >= start && (info.offset + info.size) <= end
}

internal fun LazyListScope.episodeListSection(config: EpisodeListSectionConfig) {
    if (config.seasons.isNotEmpty()) {
        item(key = "series_seasons") {
            SeriesSeasonHeader(
                seasons = config.seasons,
                selectedSeason = config.selectedSeason,
                onSelectSeason = config.onSelectSeason,
                modifier = config.containerModifier,
            )
        }
    }

    if (config.seasons.isEmpty() || config.activeEpisodes.isEmpty()) {
        item(key = "series_no_episodes") {
            Box(
                modifier = config.containerModifier.padding(vertical = DriftTheme.spacing.lg),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = stringResource(Res.string.detail_no_episodes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    itemsIndexed(
        items = config.activeEpisodes,
        key = { _, video -> video.id },
    ) { index, video ->
        Box(modifier = config.containerModifier) {
            EpisodeRowCard(
                index = index,
                video = video,
                progress = config.episodeProgress[video.id],
                isReleased = video.isReleased(config.nowMillis),
                menuExpanded = config.openEpisodeMenuVideoId == video.id,
                onMenuExpandedChange = { open ->
                    config.onOpenEpisodeMenuChange(if (open) video.id else null)
                },
                focusController = config.focusController,
                onPlay = { config.onPlayEpisode(video.id) },
                onToggleWatched = { config.onToggleWatched(video.id) },
                onDownload = { config.onDownloadEpisode(video.id) },
            )
        }
    }
}

@Composable
private fun SeriesSeasonHeader(
    seasons: List<SeasonGroup>,
    selectedSeason: Int?,
    onSelectSeason: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalEpisodes = remember(seasons) { seasons.sumOf { it.episodes.size } }
    val seasonsText = pluralStringResource(Res.plurals.detail_season_count, seasons.size, seasons.size)
    val episodesText = pluralStringResource(Res.plurals.detail_episode_count, totalEpisodes, totalEpisodes)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DriftTheme.spacing.xs),
    ) {
        Text(
            text = stringResource(Res.string.detail_seasons_episodes_summary, seasonsText, episodesText),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SeasonTabsRow(
            seasons = seasons,
            selectedSeason = selectedSeason,
            onSelectSeason = onSelectSeason,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeasonTabsRow(
    seasons: List<SeasonGroup>,
    selectedSeason: Int?,
    onSelectSeason: (Int?) -> Unit,
) {
    val spacing = DriftTheme.spacing
    val focusManager = LocalFocusManager.current
    val selectedIdx =
        remember(seasons, selectedSeason) {
            seasons.indexOfFirst { it.season == selectedSeason }.coerceAtLeast(0)
        }
    var focusedIndex by remember(seasons.size) { mutableIntStateOf(selectedIdx) }
    var tabEscapeKeepIndex by remember { mutableIntStateOf(-1) }
    var focusTick by remember { mutableIntStateOf(0) }
    val requesters = remember(seasons.size) { List(seasons.size) { FocusRequester() } }

    LaunchedEffect(selectedIdx) {
        focusedIndex = selectedIdx
    }
    LaunchedEffect(focusTick) {
        if (focusTick > 0) {
            requesters.getOrNull(focusedIndex)?.requestFocus()
        }
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        seasons.forEachIndexed { index, group ->
            var chipFocused by remember { mutableStateOf(false) }
            val selected = group.season == selectedSeason
            FilterChip(
                selected = selected,
                onClick = {
                    focusedIndex = index
                    requesters[index].requestFocus()
                    onSelectSeason(group.season)
                },
                label = {
                    Text(
                        text = formatSeasonTitle(group.season),
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                shape = DriftTheme.shapes.chip,
                modifier =
                    Modifier
                        .focusRequester(requesters[index])
                        .onFocusChanged { state ->
                            chipFocused = state.isFocused
                            if (state.isFocused) {
                                focusedIndex = index
                            }
                        }.focusProperties {
                            canFocus =
                                tabEscapeKeepIndex == index ||
                                (tabEscapeKeepIndex == -1 && index == focusedIndex)
                        }.onPreviewKeyEvent { event ->
                            handleSeasonTabKeyEvent(
                                input =
                                    SeasonTabKeyInput(
                                        index = index,
                                        lastIndex = seasons.lastIndex,
                                        event = event,
                                        focusManager = focusManager,
                                    ),
                                onTabEscapeIndex = { tabEscapeKeepIndex = it },
                                onMoveFocusIndex = { next ->
                                    focusedIndex = next
                                    focusTick++
                                    onSelectSeason(seasons[next].season)
                                },
                            )
                        }.driftFocusRing(focused = chipFocused, shape = DriftTheme.shapes.chip)
                        .pointerHoverIcon(PointerIcon.Hand),
            )
        }
    }
}

private fun handleSeasonTabKeyEvent(
    input: SeasonTabKeyInput,
    onTabEscapeIndex: (Int) -> Unit,
    onMoveFocusIndex: (Int) -> Unit,
): Boolean {
    val event = input.event
    if (event.type != KeyEventType.KeyDown || event.hasShortcutModifiers()) return false
    return when (event.key) {
        Key.DirectionLeft -> {
            if (input.index > 0) onMoveFocusIndex(input.index - 1)
            true
        }

        Key.DirectionRight -> {
            if (input.index < input.lastIndex) onMoveFocusIndex(input.index + 1)
            true
        }

        Key.MoveHome -> {
            onMoveFocusIndex(0)
            true
        }

        Key.MoveEnd -> {
            onMoveFocusIndex(input.lastIndex)
            true
        }

        Key.Tab -> {
            onTabEscapeIndex(input.index)
            try {
                input.focusManager.moveFocus(
                    if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next,
                )
            } finally {
                onTabEscapeIndex(-1)
            }
            true
        }

        else -> {
            false
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun EpisodeRowCard(
    index: Int,
    video: Video,
    progress: EpisodeProgress?,
    isReleased: Boolean,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    focusController: EpisodeListFocusController,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit,
    onDownload: () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val cardShape = DriftTheme.shapes.card
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    var isFocused by remember { mutableStateOf(false) }
    var restoreFocusTick by remember { mutableIntStateOf(0) }
    val requester = remember(index, focusController) { focusController.requesterFor(index) }
    val isWatched = progress?.watched == true
    val toggleLabel =
        stringResource(
            if (isWatched) Res.string.detail_mark_as_unwatched else Res.string.detail_mark_as_watched,
        )
    val currentOnOpenMenu by rememberUpdatedState { onMenuExpandedChange(true) }

    DisposableEffect(focusController, index) {
        focusController.setAttached(index, true)
        onDispose { focusController.setAttached(index, false) }
    }

    LaunchedEffect(restoreFocusTick) {
        if (restoreFocusTick > 0) {
            requester.requestFocus()
        }
    }

    val containerColor =
        if (isHovered) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = dimensions.detailEpisodeRowMinHeight)
                .alpha(if (isReleased) 1f else UNRELEASED_EPISODE_ALPHA)
                .focusRequester(requester)
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    if (focusState.isFocused) {
                        focusController.recordFocused(index)
                    }
                }.focusProperties {
                    canFocus = focusController.canAcceptFocus(index)
                }.onPreviewKeyEvent { event ->
                    focusController.handleKeyEvent(
                        index = index,
                        event = event,
                        onActivate = onPlay,
                        onOpenMenu = { onMenuExpandedChange(true) },
                    )
                }.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            if (event.type == PointerEventType.Press && event.button == PointerButton.Secondary) {
                                event.changes.forEach { it.consume() }
                                currentOnOpenMenu()
                            }
                        }
                    }
                }.driftFocusRing(focused = isFocused, shape = cardShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = hoverSource,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        focusController.recordFocused(index)
                        requester.requestFocus()
                        onPlay()
                    },
                ).semantics {
                    customActions =
                        listOf(
                            CustomAccessibilityAction(toggleLabel) {
                                onToggleWatched()
                                true
                            },
                        )
                },
    ) {
        Box {
            EpisodeRowContent(
                video = video,
                progress = progress,
                isReleased = isReleased,
                isWatched = isWatched,
                onDownload = onDownload,
            )

            EpisodeContextMenu(
                expanded = menuExpanded,
                toggleLabel = toggleLabel,
                onPlay = {
                    onMenuExpandedChange(false)
                    onPlay()
                },
                onToggleWatched = {
                    onMenuExpandedChange(false)
                    onToggleWatched()
                },
                onDismiss = {
                    onMenuExpandedChange(false)
                    restoreFocusTick++
                },
            )
        }
    }
}

@Composable
private fun EpisodeRowContent(
    video: Video,
    progress: EpisodeProgress?,
    isReleased: Boolean,
    isWatched: Boolean,
    onDownload: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val formattedDate = remember(video.released) { formatReleaseDate(video.released) }
    val titleText =
        if (video.episode != null) {
            stringResource(Res.string.detail_episode_title, video.episode, video.title)
        } else {
            video.title
        }

    Row(
        modifier = Modifier.fillMaxWidth().padding(spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = dimensions.detailEpisodeThumbWidth, height = dimensions.detailEpisodeThumbHeight)
                    .clip(DriftTheme.shapes.poster),
        ) {
            PosterImage(
                url = video.thumbnail,
                name = video.title,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            if (isWatched) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(spacing.xs)
                            .size(dimensions.posterBadgeSize)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                ) {
                    Icon(
                        imageVector = HomeIcons.Check,
                        contentDescription = stringResource(Res.string.poster_mark_watched),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(dimensions.posterBadgeIconSize),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (formattedDate != null) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!isReleased) {
                    Text(
                        text = stringResource(Res.string.detail_not_released),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            val overview = video.overview?.takeIf { it.isNotBlank() }
            if (overview != null) {
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = EPISODE_OVERVIEW_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val activeProgress = progress?.takeIf { !isWatched && it.positionMs > 0L && it.durationMs > 0L }
            if (activeProgress != null) {
                val fraction =
                    (activeProgress.positionMs.toFloat() / activeProgress.durationMs.toFloat())
                        .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().height(dimensions.detailProgressBarHeight),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }

        EpisodeDownloadButton(
            title = video.title,
            enabled = isReleased,
            onDownload = onDownload,
        )
    }
}

@Composable
private fun EpisodeDownloadButton(
    title: String,
    enabled: Boolean,
    onDownload: () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val downloadDesc = stringResource(Res.string.detail_download_desc, title)
    val iconTint =
        if (enabled) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_ICON_ALPHA)
        }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(dimensions.detailChipBorderWidth, MaterialTheme.colorScheme.outlineVariant),
        modifier =
            Modifier
                .size(dimensions.detailCheckButtonSize)
                .clip(CircleShape)
                .focusProperties { canFocus = false }
                .then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
                .semantics {
                    role = Role.Button
                    contentDescription = downloadDesc
                }.clickable(enabled = enabled, onClick = onDownload),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = NavIcons.Downloads,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(dimensions.detailCheckIconSize),
            )
        }
    }
}

@Composable
private fun EpisodeContextMenu(
    expanded: Boolean,
    toggleLabel: String,
    onPlay: () -> Unit,
    onToggleWatched: () -> Unit,
    onDismiss: () -> Unit,
) {
    val requesters = remember { List(EPISODE_MENU_ITEMS_COUNT) { FocusRequester() } }
    var focusedIndex by remember { mutableIntStateOf(0) }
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
                        itemCount = EPISODE_MENU_ITEMS_COUNT,
                        focusedIndex = focusedIndex,
                        onFocusIndex = { idx ->
                            focusedIndex = idx
                            requesters.getOrNull(idx)?.requestFocus()
                        },
                        onDismiss = onDismiss,
                    )
                },
    ) {
        LaunchedEffect(expanded) {
            if (expanded) {
                focusedIndex = 0
                withFrameNanos { }
                requesters.first().requestFocus()
            }
        }

        val entries =
            listOf(
                stringResource(Res.string.detail_play) to onPlay,
                toggleLabel to onToggleWatched,
            )
        entries.forEachIndexed { index, (label, action) ->
            var itemFocused by remember { mutableStateOf(false) }
            DropdownMenuItem(
                text = { Text(label) },
                onClick = action,
                modifier =
                    Modifier
                        .focusRequester(requesters[index])
                        .onFocusChanged { state ->
                            itemFocused = state.isFocused
                            if (state.isFocused) {
                                focusedIndex = index
                            }
                        }.driftFocusRing(focused = itemFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            )
        }
    }
}
