package com.drift.stream.presentation.detail

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drift.stream.platform.UrlOpener
import com.drift.stream.resources.Res
import com.drift.stream.resources.detail_trailer_open_failed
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
    onOpenAddons: () -> Unit = {},
    viewModel: DetailViewModel = koinViewModel(key = "$type:$id", parameters = { parametersOf(type, id) }),
    urlOpener: UrlOpener = koinInject(),
    streamsDialog: @Composable (DetailUiState.Content, () -> Unit) -> Unit = { content, onDismiss ->
        StreamsPlaceholderDialog(
            videoId = content.streamsSheetVideoId,
            onDismiss = onDismiss,
        )
    },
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

    DetailScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBack = onBack,
        titleFallback = name,
        onOpenAddons = onOpenAddons,
        snackbarHostState = snackbarHostState,
        streamsDialog = streamsDialog,
        modifier = modifier,
    )
}
