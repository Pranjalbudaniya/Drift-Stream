package com.drift.stream.presentation.detail

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.model.PlayIntent
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.model.SeasonGroup
import com.drift.stream.domain.model.Video
import com.drift.stream.domain.repository.MetaSource
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.domain.usecase.cleanNames
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.detail_downloads_coming_soon
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val PREVIEW_POSITION_MS = 10_000L
private const val PREVIEW_DURATION_MS = 60_000L

@Composable
fun DetailScreen(
    uiState: DetailUiState,
    onEvent: (DetailEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    titleFallback: String = "",
    onOpenAddons: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    nowMillis: Long = System.currentTimeMillis(),
    streamsDialog: @Composable (DetailUiState.Content, () -> Unit) -> Unit = { content, onDismiss ->
        StreamsPlaceholderDialog(
            videoId = content.streamsSheetVideoId,
            onDismiss = onDismiss,
        )
    },
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val contentKey = (uiState as? DetailUiState.Content)?.meta?.id
    val downloadsPlaceholderMessage = stringResource(Res.string.detail_downloads_coming_soon)
    val snackScope = rememberCoroutineScope()
    val onDownloadAction: (String?) -> Unit = {
        snackScope.launch {
            snackbarHostState.showSnackbar(downloadsPlaceholderMessage)
        }
    }
    var watchlistMenuOpen by remember(contentKey) { mutableStateOf(false) }
    var openEpisodeMenuVideoId by remember(contentKey) { mutableStateOf<String?>(null) }
    val hasModalOpen = hasOpenDetailOverlay(uiState, watchlistMenuOpen, openEpisodeMenuVideoId)

    var allowRootFocus by remember { mutableStateOf(true) }
    var hasChildFocus by remember { mutableStateOf(false) }
    val rootFocusRequester = remember { FocusRequester() }

    LaunchedEffect(hasModalOpen) {
        if (!hasModalOpen && !hasChildFocus) {
            allowRootFocus = true
            withFrameNanos { }
            rootFocusRequester.requestFocus()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val headerHeight = remember(maxHeight) { headerHeightDp(maxHeight.value).dp }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .focusRequester(rootFocusRequester)
                    .onFocusChanged { state ->
                        hasChildFocus = state.hasFocus
                        if (!state.isFocused) {
                            allowRootFocus = false
                        }
                    }.focusProperties { canFocus = allowRootFocus }
                    .focusable()
                    .onPreviewKeyEvent { event ->
                        val isEsc = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                        if (isEsc && !hasModalOpen) {
                            onBack()
                            true
                        } else {
                            false
                        }
                    },
        ) {
            DetailBackButton(
                onBack = onBack,
                modifier =
                    Modifier
                        .zIndex(1f)
                        .align(Alignment.TopStart)
                        .padding(spacing.md),
            )

            when (uiState) {
                is DetailUiState.Loading -> {
                    DetailLoadingView(headerHeight = headerHeight)
                }

                is DetailUiState.Error -> {
                    DetailErrorView(
                        titleFallback = titleFallback,
                        error = uiState.error,
                        onRetry = { onEvent(DetailEvent.Retry) },
                        onOpenAddons = onOpenAddons,
                    )
                }

                is DetailUiState.Content -> {
                    DetailContentList(
                        state = uiState,
                        headerHeight = headerHeight,
                        watchlistMenuOpen = watchlistMenuOpen,
                        onWatchlistMenuOpenChange = { watchlistMenuOpen = it },
                        openEpisodeMenuVideoId = openEpisodeMenuVideoId,
                        onOpenEpisodeMenuChange = { openEpisodeMenuVideoId = it },
                        onDownload = onDownloadAction,
                        onEvent = onEvent,
                        nowMillis = nowMillis,
                    )
                }
            }

            if (uiState is DetailUiState.Content && uiState.isRefreshing) {
                LinearProgressIndicator(
                    modifier =
                        Modifier
                            .zIndex(1f)
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(dimensions.detailRefreshBarHeight),
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .zIndex(1f)
                        .align(Alignment.BottomCenter)
                        .padding(spacing.md),
            )
        }
    }

    if (uiState is DetailUiState.Content) {
        DetailScreenDialogs(
            state = uiState,
            onEvent = onEvent,
            streamsDialog = streamsDialog,
        )
    }
}

@Composable
private fun DetailContentList(
    state: DetailUiState.Content,
    headerHeight: Dp,
    watchlistMenuOpen: Boolean,
    onWatchlistMenuOpenChange: (Boolean) -> Unit,
    openEpisodeMenuVideoId: String?,
    onOpenEpisodeMenuChange: (String?) -> Unit,
    onDownload: (String?) -> Unit,
    onEvent: (DetailEvent) -> Unit,
    nowMillis: Long,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val meta = state.meta
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val episodeFocusController =
        remember(listState, focusManager) {
            EpisodeListFocusController(
                columnState = listState,
                scope = scope,
                focusManager = focusManager,
            )
        }

    val hasAnyChips =
        remember(meta.genres, meta.cast, meta.directors) {
            cleanNames(meta.genres).isNotEmpty() ||
                cleanNames(meta.cast).isNotEmpty() ||
                cleanNames(meta.directors).isNotEmpty()
        }
    val isSeries = meta.type.equals("series", ignoreCase = true) || state.seasons.isNotEmpty()
    val activeSeasonGroup =
        remember(state.seasons, state.selectedSeason) {
            resolveActiveSeasonGroup(state.seasons, state.selectedSeason)
        }
    val activeEpisodes = activeSeasonGroup?.episodes.orEmpty()

    val staleItemsCount = if (state.source == MetaSource.STALE) 1 else 0
    val chipsItemsCount = if (hasAnyChips) 1 else 0
    val seasonHeaderCount = if (isSeries && state.seasons.isNotEmpty()) 1 else 0
    val episodesStartIndex = 1 + staleItemsCount + chipsItemsCount + seasonHeaderCount
    episodeFocusController.updateLayout(
        count = if (isSeries) activeEpisodes.size else 0,
        firstLazyIndex = episodesStartIndex,
    )

    val centeredItemModifier =
        Modifier
            .padding(horizontal = spacing.xl)
            .widthIn(max = dimensions.detailContentMaxWidth)
            .fillMaxWidth()

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "header") {
            DetailHeaderSection(
                state = state,
                headerHeight = headerHeight,
                watchlistMenuOpen = watchlistMenuOpen,
                onWatchlistMenuOpenChange = onWatchlistMenuOpenChange,
                onDownloadClick = { onDownload(null) },
                onEvent = onEvent,
            )
        }

        if (state.source == MetaSource.STALE) {
            item(key = "stale_banner") {
                Box(modifier = centeredItemModifier) {
                    DetailStaleBanner(onRefresh = { onEvent(DetailEvent.Refresh) })
                }
            }
        }

        if (hasAnyChips) {
            item(key = "chips") {
                Box(modifier = centeredItemModifier) {
                    DetailChipSectionsBlock(
                        meta = meta,
                        onOpenAll = { onEvent(DetailEvent.OpenAll(it)) },
                    )
                }
            }
        }

        if (isSeries) {
            episodeListSection(
                config =
                    EpisodeListSectionConfig(
                        seasons = state.seasons,
                        selectedSeason = state.selectedSeason,
                        activeEpisodes = activeEpisodes,
                        episodeProgress = state.episodeProgress,
                        openEpisodeMenuVideoId = openEpisodeMenuVideoId,
                        onOpenEpisodeMenuChange = onOpenEpisodeMenuChange,
                        focusController = episodeFocusController,
                        onSelectSeason = { onEvent(DetailEvent.SelectSeason(it)) },
                        onPlayEpisode = { onEvent(DetailEvent.PlayEpisode(it)) },
                        onToggleWatched = { onEvent(DetailEvent.ToggleWatched(it)) },
                        onDownloadEpisode = { videoId -> onDownload(videoId) },
                        nowMillis = nowMillis,
                        containerModifier = centeredItemModifier,
                    ),
            )
        }
    }
}

@Composable
private fun DetailScreenDialogs(
    state: DetailUiState.Content,
    onEvent: (DetailEvent) -> Unit,
    streamsDialog: @Composable (DetailUiState.Content, () -> Unit) -> Unit,
) {
    state.allSheetKind?.let { kind ->
        AllItemsDialog(
            kind = kind,
            meta = state.meta,
            onDismiss = { onEvent(DetailEvent.DismissAllSheet) },
        )
    }

    state.pendingConfirmationAction?.let { action ->
        UnwatchConfirmDialog(
            action = action,
            onConfirm = { onEvent(DetailEvent.ConfirmPending) },
            onDismiss = { onEvent(DetailEvent.CancelPending) },
        )
    }

    if (state.showStreamsSheet) {
        streamsDialog(state) { onEvent(DetailEvent.DismissStreamsSheet) }
    }
}

private fun hasOpenDetailOverlay(
    uiState: DetailUiState,
    watchlistMenuOpen: Boolean,
    openEpisodeMenuVideoId: String?,
): Boolean {
    val content = uiState as? DetailUiState.Content
    val vmOverlayOpen =
        content != null &&
            (
                content.showStreamsSheet ||
                    content.showWatchOptionsSheet ||
                    content.pendingConfirmationAction != null ||
                    content.allSheetKind != null
            )
    return watchlistMenuOpen || openEpisodeMenuVideoId != null || vmOverlayOpen
}

private fun previewDetailContent(): DetailUiState.Content {
    val sampleVideo =
        Video(
            id = "tt0944947:1:1",
            title = "Winter Is Coming",
            released = "2011-04-17",
            season = 1,
            episode = 1,
            thumbnail = null,
            overview = "Lord Eddard Stark is asked to serve as Hand of the King.",
        )
    return DetailUiState.Content(
        meta =
            MetaDetail(
                id = "tt0944947",
                type = "series",
                name = "Game of Thrones",
                poster = null,
                posterShape = PosterShape.POSTER,
                background = null,
                logo = null,
                description = "Nine noble families fight for control over the lands of Westeros.",
                releaseInfo = "2011",
                released = "2011-04-17",
                runtime = "57 min",
                imdbRating = "9.2",
                genres = listOf("Action", "Adventure", "Drama"),
                cast = listOf("Sean Bean", "Emilia Clarke", "Peter Dinklage"),
                directors = listOf("Tim Van Patten"),
                country = null,
                language = null,
                website = null,
                links = emptyList(),
                trailers = emptyList(),
                videos = listOf(sampleVideo),
                defaultVideoId = null,
            ),
        source = MetaSource.FRESH,
        seasons = listOf(SeasonGroup(1, listOf(sampleVideo))),
        selectedSeason = 1,
        primaryPlay =
            PrimaryPlayState.Ready(
                PlayIntent.Resume("tt0944947:1:1", 1, 1, PREVIEW_POSITION_MS, PREVIEW_DURATION_MS),
                "tt0944947:1:1",
            ),
    )
}

@Preview
@Composable
internal fun DetailScreenLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            DetailScreen(
                uiState = previewDetailContent(),
                onEvent = {},
                onBack = {},
            )
        }
    }
}

@Preview
@Composable
internal fun DetailScreenDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            DetailScreen(
                uiState = previewDetailContent(),
                onEvent = {},
                onBack = {},
            )
        }
    }
}
