package com.drift.stream.presentation.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.addons.formatAddonError
import com.drift.stream.presentation.addons.toUserMessage
import com.drift.stream.presentation.common.MessageView
import com.drift.stream.presentation.common.discoverTypeLabel
import com.drift.stream.presentation.poster.FocusableRowMeta
import com.drift.stream.presentation.poster.HoverCardController
import com.drift.stream.presentation.poster.HoverCardEffects
import com.drift.stream.presentation.poster.MetaPosterRow
import com.drift.stream.presentation.poster.PosterRowFocusController
import com.drift.stream.presentation.poster.WatchlistRemoveConfirmDialog
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.discover_open_addons
import com.drift.stream.resources.retry
import com.drift.stream.resources.search_unsupported
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SearchRoute(
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
    onRegisterTabForward: ((() -> Boolean) -> Unit) = {},
    viewModel: SearchViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    SearchResults(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onOpenDetail = onOpenDetail,
        onOpenAddons = onOpenAddons,
        onRegisterTabForward = onRegisterTabForward,
        modifier = modifier,
    )
}

@Composable
fun SearchResults(
    uiState: SearchUiState,
    onEvent: (SearchEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenAddons: () -> Unit = {},
    onRegisterTabForward: ((() -> Boolean) -> Unit) = {},
) {
    val columnState = rememberLazyListState()
    val rowListStates = rememberSearchRowListStates(uiState.rows)
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val focusController =
        remember(columnState, focusManager) {
            PosterRowFocusController(columnState = columnState, scope = scope, focusManager = focusManager)
        }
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

    updateSearchFocusLayout(focusController, uiState.rows, rowListStates)
    LaunchedEffect(focusController, uiState.phase, uiState.rows) {
        onRegisterTabForward {
            if (uiState.phase is SearchPhase.Results && uiState.rows.isNotEmpty()) {
                focusController.focusFirstRow()
            } else {
                false
            }
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    val isEsc = event.type == KeyEventType.KeyDown && event.key == Key.Escape
                    if (isEsc) hoverController.dismiss(clearHover = true) else false
                },
    ) {
        SearchPhaseBody(
            uiState = uiState,
            columnState = columnState,
            rowListStates = rowListStates,
            focusController = focusController,
            hoverController = hoverController,
            onMenuOpenChange = { open ->
                openMenuCount = (openMenuCount + if (open) 1 else -1).coerceAtLeast(0)
            },
            onEvent = onEvent,
            onOpenDetail = onOpenDetail,
            onOpenAddons = onOpenAddons,
        )
    }

    uiState.confirmRemoveItem?.let { (item, status) ->
        WatchlistRemoveConfirmDialog(
            status = status,
            onConfirm = { onEvent(SearchEvent.ConfirmRemoveWatchlist(item)) },
            onDismiss = { onEvent(SearchEvent.DismissRemoveDialog) },
        )
    }
}

@Composable
private fun SearchPhaseBody(
    uiState: SearchUiState,
    columnState: LazyListState,
    rowListStates: Map<String, LazyListState>,
    focusController: PosterRowFocusController,
    hoverController: HoverCardController,
    onMenuOpenChange: (Boolean) -> Unit,
    onEvent: (SearchEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddons: () -> Unit,
) {
    when (val phase = uiState.phase) {
        is SearchPhase.Idle -> {
            Box(modifier = Modifier.fillMaxSize())
        }

        is SearchPhase.TooShort -> {
            TooShortHintView()
        }

        is SearchPhase.NoSearchAddons -> {
            MessageView(
                title = stringResource(Res.string.search_unsupported),
                buttonText = stringResource(Res.string.discover_open_addons),
                onButtonClick = onOpenAddons,
            )
        }

        is SearchPhase.Searching -> {
            SearchSkeletonRows()
        }

        is SearchPhase.Results -> {
            SearchResultsRows(
                uiState = uiState,
                columnState = columnState,
                rowListStates = rowListStates,
                focusController = focusController,
                hoverController = hoverController,
                onMenuOpenChange = onMenuOpenChange,
                onEvent = onEvent,
                onOpenDetail = onOpenDetail,
            )
        }

        is SearchPhase.NoResults -> {
            NoResultsView(uiState = uiState, onRetry = { onEvent(SearchEvent.Retry) })
        }

        is SearchPhase.Error -> {
            MessageView(
                title = formatAddonError(phase.error.toUserMessage()),
                buttonText = stringResource(Res.string.retry),
                onButtonClick = { onEvent(SearchEvent.Retry) },
                isOutlinedButton = true,
            )
        }
    }
}

@Composable
private fun SearchResultsRows(
    uiState: SearchUiState,
    columnState: LazyListState,
    rowListStates: Map<String, LazyListState>,
    focusController: PosterRowFocusController,
    hoverController: HoverCardController,
    onMenuOpenChange: (Boolean) -> Unit,
    onEvent: (SearchEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
) {
    val spacing = DriftTheme.spacing
    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.isSearching) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
        if (!uiState.isSearching && uiState.failedCount > 0) {
            PartialFailureBanner(
                failedCount = uiState.failedCount,
                onRetry = { onEvent(SearchEvent.Retry) },
            )
        }
        LazyColumn(
            state = columnState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = spacing.sm, bottom = spacing.xxl),
        ) {
            items(
                items = uiState.rows,
                key = { it.catalog.key },
            ) { row ->
                val typeLabel = discoverTypeLabel(row.catalog.type)
                MetaPosterRow(
                    rowKey = row.catalog.key,
                    title = "${row.catalog.title} - $typeLabel",
                    items = row.items,
                    listState = rowListStates[row.catalog.key] ?: rememberLazyListState(),
                    focusController = focusController,
                    onOpenItem = { item ->
                        onEvent(SearchEvent.ResultOpened(item.type, item.id))
                        onOpenDetail(item.type, item.id, item.name)
                    },
                    posterMarks = uiState.posterMarks,
                    watchlistIds = uiState.watchlistIds,
                    onToggleWatchlist = { item -> onEvent(SearchEvent.ToggleWatchlist(item)) },
                    hoverController = hoverController,
                    onMenuOpenChange = onMenuOpenChange,
                )
            }
        }
    }
}

@Composable
private fun rememberSearchRowListStates(rows: List<SearchRow>): Map<String, LazyListState> {
    val pool = remember { mutableMapOf<String, LazyListState>() }
    val activeKeys = rows.map { it.catalog.key }.toSet()
    pool.keys.retainAll(activeKeys)
    return buildMap {
        for (row in rows) {
            val state = pool.getOrPut(row.catalog.key) { LazyListState() }
            put(row.catalog.key, state)
        }
    }
}

private fun updateSearchFocusLayout(
    focusController: PosterRowFocusController,
    rows: List<SearchRow>,
    rowListStates: Map<String, LazyListState>,
) {
    val posterRows = mutableListOf<FocusableRowMeta>()
    val tabOrder = mutableListOf<String>()
    for ((index, row) in rows.withIndex()) {
        val listState = rowListStates[row.catalog.key] ?: continue
        if (row.items.isNotEmpty()) {
            posterRows.add(
                FocusableRowMeta(
                    key = row.catalog.key,
                    itemCount = row.items.size,
                    lazyColumnIndex = index,
                    rowListState = listState,
                ),
            )
            tabOrder.add(row.catalog.key)
        }
    }
    focusController.updateLayout(posterRows = posterRows, tabOrderKeys = tabOrder)
}

@Preview
@Composable
internal fun SearchResultsLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            SearchResults(
                uiState = previewSearchUiState(),
                onEvent = {},
                onOpenDetail = { _, _, _ -> },
            )
        }
    }
}

@Preview
@Composable
internal fun SearchResultsDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            SearchResults(
                uiState = previewSearchUiState(),
                onEvent = {},
                onOpenDetail = { _, _, _ -> },
            )
        }
    }
}

private fun previewSearchUiState(): SearchUiState =
    SearchUiState(
        rawQuery = "inception",
        normalizedQuery = "inception",
        phase = SearchPhase.Results,
        failedCount = 1,
        rows =
            listOf(
                SearchRow(
                    catalog =
                        DiscoverCatalog(
                            key = "cinemeta|movie|top",
                            type = "movie",
                            catalogId = "top",
                            transportUrl = "https://v3-cinemeta.strem.io/manifest.json",
                            title = "Popular",
                            genre = null,
                            supportsSkip = false,
                        ),
                    items =
                        listOf(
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
                                genres = listOf("Sci-Fi", "Action"),
                            ),
                        ),
                ),
            ),
    )
