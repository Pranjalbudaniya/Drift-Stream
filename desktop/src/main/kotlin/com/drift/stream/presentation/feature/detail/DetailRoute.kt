package com.drift.stream.presentation.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drift.stream.domain.model.AppError
import com.drift.stream.platform.UrlOpener
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.action_back
import com.drift.stream.resources.action_ok
import com.drift.stream.resources.detail_episode_count
import com.drift.stream.resources.detail_loading_desc
import com.drift.stream.resources.detail_season_count
import com.drift.stream.resources.detail_seasons_episodes_summary
import com.drift.stream.resources.detail_streams_dialog_message
import com.drift.stream.resources.detail_streams_dialog_video_id
import com.drift.stream.resources.detail_trailer_open_failed
import com.drift.stream.resources.retry
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun DetailRoute(
    type: String,
    id: String,
    name: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetailViewModel = koinViewModel(key = "$type:$id", parameters = { parametersOf(type, id) }),
    urlOpener: UrlOpener = koinInject(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val trailerFailedMessage = stringResource(Res.string.detail_trailer_open_failed)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is DetailEffect.OpenUrl -> {
                    if (!urlOpener.open(effect.url)) {
                        snackbarHostState.showSnackbar(trailerFailedMessage)
                    }
                }

                is DetailEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.message)
                }
            }
        }
    }

    DetailPage(
        titleFallback = name,
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
internal fun DetailPage(
    titleFallback: String,
    uiState: DetailUiState,
    onEvent: (DetailEvent) -> Unit,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            is DetailUiState.Loading -> {
                DetailLoadingView(
                    titleFallback = titleFallback,
                    onBack = onBack,
                )
            }

            is DetailUiState.Error -> {
                DetailErrorView(
                    titleFallback = titleFallback,
                    error = uiState.error,
                    onRetry = { onEvent(DetailEvent.Retry) },
                    onBack = onBack,
                )
            }

            is DetailUiState.Content -> {
                DetailContentView(
                    state = uiState,
                    onEvent = onEvent,
                    onBack = onBack,
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun DetailLoadingView(
    titleFallback: String,
    onBack: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val loadingDesc = stringResource(Res.string.detail_loading_desc)

    Column(
        modifier = Modifier.fillMaxSize().padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = titleFallback,
            style = MaterialTheme.typography.headlineMedium,
        )
        CircularProgressIndicator(
            modifier = Modifier.semantics { contentDescription = loadingDesc },
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        DetailBackButton(onBack = onBack)
    }
}

@Composable
private fun DetailErrorView(
    titleFallback: String,
    error: AppError,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    var retryFocused by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = titleFallback,
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = formatDetailError(error),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Button(
                onClick = onRetry,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { retryFocused = it.isFocused }
                        .driftFocusRing(focused = retryFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Text(stringResource(Res.string.retry))
            }
            DetailBackButton(onBack = onBack)
        }
    }
}

@Composable
private fun DetailContentView(
    state: DetailUiState.Content,
    onEvent: (DetailEvent) -> Unit,
    onBack: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    var playFocused by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val meta = state.meta
    val metadataLine = remember(meta) { formatMetadataLine(meta) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(
            text = meta.name,
            style = MaterialTheme.typography.headlineMedium,
        )

        if (metadataLine != null) {
            Text(
                text = metadataLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (meta.type.equals("series", ignoreCase = true) || state.seasons.isNotEmpty()) {
            val seasonsText =
                pluralStringResource(Res.plurals.detail_season_count, state.seasons.size, state.seasons.size)
            val totalEpisodes = state.seasons.sumOf { it.episodes.size }
            val episodesText =
                pluralStringResource(Res.plurals.detail_episode_count, totalEpisodes, totalEpisodes)
            Text(
                text = stringResource(Res.string.detail_seasons_episodes_summary, seasonsText, episodesText),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val description = meta.description?.takeIf { it.isNotBlank() }
        if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = { onEvent(DetailEvent.PlayMain) },
                enabled = state.isPlayEnabled,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { playFocused = it.isFocused }
                        .driftFocusRing(focused = playFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Text(formatPrimaryLabel(state.primaryPlay))
            }

            DetailBackButton(onBack = onBack)
        }
    }

    if (state.showStreamsSheet) {
        StreamsPlaceholderDialog(
            videoId = state.streamsSheetVideoId,
            onDismiss = { onEvent(DetailEvent.DismissStreamsSheet) },
        )
    }
}

@Composable
private fun StreamsPlaceholderDialog(
    videoId: String?,
    onDismiss: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    var okFocused by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(
                    text = stringResource(Res.string.detail_streams_dialog_message),
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (videoId != null) {
                    Text(
                        text = stringResource(Res.string.detail_streams_dialog_video_id, videoId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { okFocused = it.isFocused }
                        .driftFocusRing(focused = okFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Text(stringResource(Res.string.action_ok))
            }
        },
    )
}

@Composable
private fun DetailBackButton(onBack: () -> Unit) {
    var backFocused by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = onBack,
        shape = DriftTheme.shapes.button,
        modifier =
            Modifier
                .onFocusChanged { backFocused = it.isFocused }
                .driftFocusRing(focused = backFocused, shape = DriftTheme.shapes.button)
                .pointerHoverIcon(PointerIcon.Hand),
    ) {
        Text(stringResource(Res.string.action_back))
    }
}
