package com.drift.stream.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.ContinueWatchingItem
import com.drift.stream.domain.model.HomeRowSpec
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.poster.FocusableRowMeta
import com.drift.stream.presentation.poster.HoverCardController
import com.drift.stream.presentation.poster.HoverCardEffects
import com.drift.stream.presentation.poster.WatchlistRemoveConfirmDialog
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_refresh
import com.drift.stream.resources.home_refreshing_progress
import com.drift.stream.resources.nav_home
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeRoute(
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    HomeScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onOpenDetail = onOpenDetail,
        onOpenAddons = onOpenAddons,
        modifier = modifier,
    )
}

@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenAddons: () -> Unit = {},
) {
    val columnState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val focusController =
        remember(columnState, focusManager) {
            HomeFocusController(columnState = columnState, scope = scope, focusManager = focusManager)
        }

    val continueListState = rememberLazyListState()
    val rowListStates = rememberRowListStates(uiState.rows)
    val hoverController = remember { HoverCardController() }
    var openMenuCount by remember { mutableIntStateOf(0) }

    HoverCardEffects(
        controller = hoverController,
        menusOrDialogOpen = openMenuCount > 0 || uiState.confirmRemoveItem != null,
    )

    LaunchedEffect(columnState, hoverController) {
        snapshotFlow {
            columnState.firstVisibleItemIndex to columnState.firstVisibleItemScrollOffset
        }.drop(1).collect {
            hoverController.dismiss(clearHover = true)
        }
    }

    updateFocusControllerLayout(
        focusController = focusController,
        uiState = uiState,
        continueListState = continueListState,
        rowListStates = rowListStates,
    )

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    val isEsc = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                    if (isEsc) hoverController.dismiss(clearHover = true) else false
                },
    ) {
        HomeHeaderRow(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { onEvent(HomeEvent.Refresh) },
            onTabForward = {
                if (!uiState.offline) focusController.focusFirstRow() else false
            },
        )

        if (uiState.offline) {
            HomeOfflineBanner(onRetryAll = { onEvent(HomeEvent.Refresh) })
        }

        HomeBodyContent(
            uiState = uiState,
            columnState = columnState,
            continueListState = continueListState,
            rowListStates = rowListStates,
            focusController = focusController,
            hoverController = hoverController,
            onMenuOpenChange = { open ->
                openMenuCount = (openMenuCount + if (open) 1 else -1).coerceAtLeast(0)
            },
            onEvent = onEvent,
            onOpenDetail = onOpenDetail,
            onOpenAddons = onOpenAddons,
            modifier = Modifier.weight(1f),
        )
    }

    uiState.confirmRemoveItem?.let { (item, status) ->
        WatchlistRemoveConfirmDialog(
            status = status,
            onConfirm = { onEvent(HomeEvent.ConfirmRemoveWatchlist(item)) },
            onDismiss = { onEvent(HomeEvent.DismissRemoveDialog) },
        )
    }
}

@Composable
private fun HomeBodyContent(
    uiState: HomeUiState,
    columnState: LazyListState,
    continueListState: LazyListState,
    rowListStates: Map<String, LazyListState>,
    focusController: HomeFocusController,
    hoverController: HoverCardController,
    onMenuOpenChange: (Boolean) -> Unit,
    onEvent: (HomeEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showRows =
        uiState.continueWatching.isNotEmpty() ||
            uiState.rows.isNotEmpty() ||
            (uiState.hasAddons && uiState.hasCatalogRows)

    when {
        !showRows && !uiState.hasAddons -> {
            HomeNoAddonsEmptyView(
                seedFailed = uiState.seedFailed,
                onRetrySeed = { onEvent(HomeEvent.RetrySeed) },
                onOpenAddons = onOpenAddons,
                modifier = modifier,
            )
        }

        !showRows -> {
            HomeNoCatalogsEmptyView(
                onOpenAddons = onOpenAddons,
                modifier = modifier,
            )
        }

        else -> {
            HomeRowsColumn(
                uiState = uiState,
                columnState = columnState,
                continueListState = continueListState,
                rowListStates = rowListStates,
                focusController = focusController,
                onEvent = onEvent,
                onOpenDetail = onOpenDetail,
                hoverController = hoverController,
                onMenuOpenChange = onMenuOpenChange,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun HomeHeaderRow(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onTabForward: () -> Boolean,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var refreshFocused by remember { mutableStateOf(false) }
    val refreshingLabel = stringResource(Res.string.home_refreshing_progress)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xl, vertical = spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.nav_home),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        if (isRefreshing) {
            Box(
                modifier =
                    Modifier
                        .size(dimensions.homeRefreshButtonSize)
                        .semantics { contentDescription = refreshingLabel },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(dimensions.homeRefreshProgressSize))
            }
        } else {
            IconButton(
                onClick = onRefresh,
                modifier =
                    Modifier
                        .size(dimensions.homeRefreshButtonSize)
                        .onFocusChanged { refreshFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            val isPlainTab =
                                event.type == KeyEventType.KeyDown &&
                                    event.key == Key.Tab &&
                                    !event.isShiftPressed &&
                                    !event.hasShortcutModifiers()
                            if (isPlainTab) onTabForward() else false
                        }.driftFocusRing(focused = refreshFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(
                    imageVector = AddonIcons.Refresh,
                    contentDescription = stringResource(Res.string.addon_refresh),
                )
            }
        }
    }
}

@Composable
private fun HomeRowsColumn(
    uiState: HomeUiState,
    columnState: LazyListState,
    continueListState: LazyListState,
    rowListStates: Map<String, LazyListState>,
    focusController: HomeFocusController,
    onEvent: (HomeEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    hoverController: HoverCardController,
    onMenuOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val metaById =
        remember(uiState.rows) {
            buildMap {
                for (row in uiState.rows) {
                    val loaded = row.status as? RowStatus.Loaded ?: continue
                    for (item in loaded.items) {
                        putIfAbsent(item.id, item)
                    }
                }
            }
        }

    LazyColumn(
        state = columnState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = spacing.xxl),
    ) {
        if (uiState.continueWatching.isNotEmpty()) {
            item(key = CONTINUE_WATCHING_ROW_KEY) {
                ContinueWatchingRow(
                    items = uiState.continueWatching,
                    listState = continueListState,
                    focusController = focusController,
                    onOpenDetail = onOpenDetail,
                    onRemove = { metaId -> onEvent(HomeEvent.RemoveContinue(metaId)) },
                    posterMarks = uiState.posterMarks,
                    watchlistIds = uiState.watchlistIds,
                    metaById = metaById,
                    onToggleWatchlist = { item -> onEvent(HomeEvent.ToggleWatchlist(item)) },
                    hoverController = hoverController,
                    onMenuOpenChange = onMenuOpenChange,
                )
            }
        }

        items(
            items = uiState.rows,
            key = { it.spec.key },
        ) { row ->
            HomeRowView(
                row = row,
                listState = rowListStates[row.spec.key] ?: rememberLazyListState(),
                focusController = focusController,
                onRetry = { onEvent(HomeEvent.Retry(row.spec.key)) },
                onOpenDetail = onOpenDetail,
                posterMarks = uiState.posterMarks,
                watchlistIds = uiState.watchlistIds,
                onToggleWatchlist = { item -> onEvent(HomeEvent.ToggleWatchlist(item)) },
                hoverController = hoverController,
                onMenuOpenChange = onMenuOpenChange,
            )
        }
    }
}

@Composable
private fun rememberRowListStates(rows: List<HomeRow>): Map<String, LazyListState> {
    val pool = remember { mutableMapOf<String, LazyListState>() }
    val activeKeys = rows.map { it.spec.key }.toSet()
    pool.keys.retainAll(activeKeys)
    return buildMap {
        for (row in rows) {
            val state = pool.getOrPut(row.spec.key) { LazyListState() }
            put(row.spec.key, state)
        }
    }
}

private fun updateFocusControllerLayout(
    focusController: HomeFocusController,
    uiState: HomeUiState,
    continueListState: LazyListState,
    rowListStates: Map<String, LazyListState>,
) {
    val posterRows = mutableListOf<FocusableRowMeta>()
    val tabOrder = mutableListOf<String>()
    var columnIndex = 0

    if (uiState.continueWatching.isNotEmpty()) {
        posterRows.add(
            FocusableRowMeta(
                key = CONTINUE_WATCHING_ROW_KEY,
                itemCount = uiState.continueWatching.size,
                lazyColumnIndex = columnIndex,
                rowListState = continueListState,
            ),
        )
        tabOrder.add(CONTINUE_WATCHING_ROW_KEY)
        columnIndex++
    }

    for (row in uiState.rows) {
        val status = row.status
        if (status is RowStatus.Loaded && status.items.isEmpty()) {
            continue
        }
        if (status is RowStatus.Loaded) {
            val listState = rowListStates[row.spec.key]
            if (listState != null) {
                posterRows.add(
                    FocusableRowMeta(
                        key = row.spec.key,
                        itemCount = status.items.size,
                        lazyColumnIndex = columnIndex,
                        rowListState = listState,
                    ),
                )
                tabOrder.add(row.spec.key)
            }
        } else if (status is RowStatus.Failed) {
            tabOrder.add(row.spec.key)
        }
        columnIndex++
    }

    focusController.updateLayout(posterRows = posterRows, tabOrderKeys = tabOrder)
}

@Preview
@Composable
internal fun HomeScreenLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            HomeScreen(
                uiState = previewHomeUiState(),
                onEvent = {},
                onOpenDetail = { _, _, _ -> },
            )
        }
    }
}

@Preview
@Composable
internal fun HomeScreenDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            HomeScreen(
                uiState = previewHomeUiState(),
                onEvent = {},
                onOpenDetail = { _, _, _ -> },
            )
        }
    }
}

private fun previewSampleItems(): List<MetaPreview> =
    listOf(
        MetaPreview(
            id = "tt0111161",
            type = "movie",
            name = "The Shawshank Redemption",
            poster = null,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = "1994",
            imdbRating = "9.3",
            genres = listOf("Drama"),
        ),
        MetaPreview(
            id = "tt1375666",
            type = "movie",
            name = "Inception",
            poster = null,
            posterShape = PosterShape.POSTER,
            background = null,
            logo = null,
            description = null,
            releaseInfo = "2010",
            imdbRating = "8.8",
            genres = listOf("Sci-Fi"),
        ),
    )

private fun previewHomeUiState(): HomeUiState {
    val sampleItems = previewSampleItems()
    return HomeUiState(
        hasAddons = true,
        hasCatalogRows = true,
        continueWatching =
            listOf(
                ContinueWatchingItem(
                    metaId = "tt0903747",
                    type = "series",
                    name = "Breaking Bad",
                    poster = null,
                    videoId = "tt0903747:1:3",
                    season = 1,
                    episode = 3,
                    positionMs = 1_500_000L,
                    durationMs = 2_800_000L,
                    updatedAt = 1000L,
                ),
            ),
        rows =
            listOf(
                HomeRow(
                    spec =
                        HomeRowSpec(
                            key = "cinemeta|movie|top",
                            title = "Popular - Movies",
                            transportUrl = "https://v3-cinemeta.strem.io/manifest.json",
                            type = "movie",
                            catalogId = "top",
                        ),
                    status = RowStatus.Loaded(sampleItems),
                ),
                HomeRow(
                    spec =
                        HomeRowSpec(
                            key = "cinemeta|series|top",
                            title = "Popular - Series",
                            transportUrl = "https://v3-cinemeta.strem.io/manifest.json",
                            type = "series",
                            catalogId = "top",
                        ),
                    status = RowStatus.Failed(AppError.Network),
                ),
            ),
    )
}
