package com.drift.stream.presentation.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.GenreKind
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.addons.formatAddonError
import com.drift.stream.presentation.addons.toUserMessage
import com.drift.stream.presentation.common.MessageView
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.poster.HoverCardController
import com.drift.stream.presentation.poster.HoverCardEffects
import com.drift.stream.presentation.poster.WatchlistRemoveConfirmDialog
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_refresh
import com.drift.stream.resources.discover_empty_body
import com.drift.stream.resources.discover_empty_title
import com.drift.stream.resources.discover_no_addons
import com.drift.stream.resources.discover_no_catalogs
import com.drift.stream.resources.discover_open_addons
import com.drift.stream.resources.discover_refresh_failed
import com.drift.stream.resources.discover_refreshing_progress
import com.drift.stream.resources.nav_discover
import com.drift.stream.resources.retry
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DiscoverRoute(
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DiscoverViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailedMessage = stringResource(Res.string.discover_refresh_failed)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is DiscoverEffect.RefreshFailed -> {
                    snackbarHostState.showSnackbar(message = refreshFailedMessage)
                }
            }
        }
    }

    DiscoverScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onOpenDetail = onOpenDetail,
        onOpenAddons = onOpenAddons,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
fun DiscoverScreen(
    uiState: DiscoverUiState,
    onEvent: (DiscoverEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val hoverController = remember { HoverCardController() }
    var openMenuCount by remember { mutableIntStateOf(0) }
    val gridState =
        remember(uiState.selectedCatalogKey, uiState.genreUi?.selectedGenre) {
            LazyGridState()
        }

    HoverCardEffects(
        controller = hoverController,
        menusOrDialogOpen = openMenuCount > 0 || uiState.confirmRemoveItem != null,
    )

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            DiscoverHeaderRow(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { onEvent(DiscoverEvent.Refresh) },
            )
            DiscoverScreenBody(
                uiState = uiState,
                gridState = gridState,
                hoverController = hoverController,
                onEvent = onEvent,
                onOpenDetail = onOpenDetail,
                onOpenAddons = onOpenAddons,
                onMenuOpenChange = { open ->
                    openMenuCount = (openMenuCount + if (open) 1 else -1).coerceAtLeast(0)
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(DriftTheme.spacing.md),
        )
    }

    uiState.confirmRemoveItem?.let { (item, status) ->
        WatchlistRemoveConfirmDialog(
            status = status,
            onConfirm = { onEvent(DiscoverEvent.ConfirmRemoveWatchlist(item)) },
            onDismiss = { onEvent(DiscoverEvent.DismissRemoveDialog) },
        )
    }
}

@Composable
private fun DiscoverHeaderRow(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var refreshFocused by remember { mutableStateOf(false) }
    val refreshingDesc = stringResource(Res.string.discover_refreshing_progress)

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl, vertical = spacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.nav_discover),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        if (isRefreshing) {
            Box(
                modifier =
                    Modifier
                        .size(dimensions.homeRefreshButtonSize)
                        .semantics { contentDescription = refreshingDesc },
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
                        .driftFocusRing(focused = refreshFocused, shape = DriftTheme.shapes.button)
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
private fun DiscoverScreenBody(
    uiState: DiscoverUiState,
    gridState: LazyGridState,
    hoverController: HoverCardController,
    onEvent: (DiscoverEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onOpenAddons: () -> Unit,
    onMenuOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState.phase) {
        is DiscoverPhase.NoAddons -> {
            MessageView(
                title = stringResource(Res.string.discover_no_addons),
                buttonText = stringResource(Res.string.discover_open_addons),
                onButtonClick = onOpenAddons,
                modifier = modifier,
            )
        }

        is DiscoverPhase.NoCatalogs -> {
            MessageView(
                title = stringResource(Res.string.discover_no_catalogs),
                buttonText = stringResource(Res.string.discover_open_addons),
                onButtonClick = onOpenAddons,
                modifier = modifier,
            )
        }

        else -> {
            Column(modifier = modifier) {
                DiscoverFilterBar(
                    types = uiState.types,
                    selectedType = uiState.selectedType,
                    onSelectType = { onEvent(DiscoverEvent.SelectType(it)) },
                    catalogs = uiState.catalogs,
                    selectedCatalogKey = uiState.selectedCatalogKey,
                    onSelectCatalog = { onEvent(DiscoverEvent.SelectCatalog(it)) },
                    genreUi = uiState.genreUi,
                    onSelectGenre = { onEvent(DiscoverEvent.SelectGenre(it)) },
                )
                DiscoverPhaseContent(
                    uiState = uiState,
                    gridState = gridState,
                    hoverController = hoverController,
                    onEvent = onEvent,
                    onOpenDetail = onOpenDetail,
                    onMenuOpenChange = onMenuOpenChange,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DiscoverPhaseContent(
    uiState: DiscoverUiState,
    gridState: LazyGridState,
    hoverController: HoverCardController,
    onEvent: (DiscoverEvent) -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    onMenuOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        when (val phase = uiState.phase) {
            is DiscoverPhase.Loading -> {
                DiscoverSkeletonGrid(gridShape = uiState.gridShape)
            }

            is DiscoverPhase.Empty -> {
                MessageView(
                    title = stringResource(Res.string.discover_empty_title),
                    message = stringResource(Res.string.discover_empty_body),
                )
            }

            is DiscoverPhase.Error -> {
                MessageView(
                    title = formatAddonError(phase.error.toUserMessage()),
                    buttonText = stringResource(Res.string.retry),
                    onButtonClick = { onEvent(DiscoverEvent.Retry) },
                    isOutlinedButton = true,
                )
            }

            is DiscoverPhase.Content -> {
                val resetKey =
                    "${uiState.selectedCatalogKey.orEmpty()}|${uiState.genreUi?.selectedGenre.orEmpty()}"
                DiscoverGrid(
                    items = uiState.items,
                    gridShape = uiState.gridShape,
                    footer = uiState.footer,
                    isRefreshing = uiState.isRefreshing,
                    pagingResetKey = resetKey,
                    posterMarks = uiState.posterMarks,
                    watchlistIds = uiState.watchlistIds,
                    gridState = gridState,
                    hoverController = hoverController,
                    onOpenDetail = onOpenDetail,
                    onToggleWatchlist = { onEvent(DiscoverEvent.ToggleWatchlist(it)) },
                    onLoadMore = { onEvent(DiscoverEvent.LoadMore) },
                    onRetry = { onEvent(DiscoverEvent.Retry) },
                    onMenuOpenChange = onMenuOpenChange,
                )
            }

            is DiscoverPhase.NoAddons,
            is DiscoverPhase.NoCatalogs,
            -> {}
        }
    }
}

@Preview
@Composable
internal fun DiscoverScreenLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            DiscoverScreen(
                uiState = previewDiscoverUiState(),
                onEvent = {},
                onOpenDetail = { _, _, _ -> },
                onOpenAddons = {},
            )
        }
    }
}

@Preview
@Composable
internal fun DiscoverScreenDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            DiscoverScreen(
                uiState = previewDiscoverUiState(),
                onEvent = {},
                onOpenDetail = { _, _, _ -> },
                onOpenAddons = {},
            )
        }
    }
}

private fun previewDiscoverUiState(): DiscoverUiState {
    val catalogs =
        listOf(
            DiscoverCatalog(
                key = "cinemeta|movie|top",
                type = "movie",
                catalogId = "top",
                transportUrl = "https://v3-cinemeta.strem.io/manifest.json",
                title = "Popular",
                genre = null,
                supportsSkip = true,
            ),
            DiscoverCatalog(
                key = "cinemeta|movie|year",
                type = "movie",
                catalogId = "year",
                transportUrl = "https://v3-cinemeta.strem.io/manifest.json",
                title = "Featured",
                genre = null,
                supportsSkip = true,
            ),
        )
    val items =
        listOf("Inception", "Arrival", "Dune", "Interstellar").mapIndexed { index, title ->
            MetaPreview(
                id = "tt_preview_$index",
                type = "movie",
                name = title,
                poster = null,
                posterShape = PosterShape.POSTER,
                background = null,
                logo = null,
                description = null,
                releaseInfo = "2024",
                imdbRating = "8.5",
                genres = listOf("Sci-Fi"),
            )
        }
    return DiscoverUiState(
        phase = DiscoverPhase.Content,
        types = listOf("movie", "series"),
        selectedType = "movie",
        catalogs = catalogs,
        selectedCatalogKey = catalogs.first().key,
        genreUi =
            DiscoverGenreUi(
                options = listOf("Action", "Drama", "Sci-Fi"),
                selectedGenre = null,
                isRequired = false,
                kind = GenreKind.GENRE,
            ),
        items = items,
    )
}
