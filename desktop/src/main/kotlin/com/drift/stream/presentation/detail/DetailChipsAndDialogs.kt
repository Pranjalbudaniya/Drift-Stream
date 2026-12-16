package com.drift.stream.presentation.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.domain.usecase.WatchAction
import com.drift.stream.domain.usecase.cleanNames
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.action_ok
import com.drift.stream.resources.detail_btn_all
import com.drift.stream.resources.detail_cast
import com.drift.stream.resources.detail_close
import com.drift.stream.resources.detail_directors_heading
import com.drift.stream.resources.detail_genres
import com.drift.stream.resources.detail_show_all_desc
import com.drift.stream.resources.detail_streams_dialog_message
import com.drift.stream.resources.detail_streams_dialog_video_id
import com.drift.stream.resources.detail_title
import com.drift.stream.resources.watch_options_unwatch_cancel
import com.drift.stream.resources.watch_options_unwatch_confirm
import com.drift.stream.resources.watch_options_unwatch_dialog_body
import org.jetbrains.compose.resources.stringResource

private const val CHIP_ROW_MAX_ITEMS = 8

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailChipRowSection(
    title: String,
    items: List<String>,
    onAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cleaned = remember(items) { cleanNames(items) }
    if (cleaned.isEmpty()) return

    val spacing = DriftTheme.spacing
    val visibleItems = remember(cleaned) { cleaned.take(CHIP_ROW_MAX_ITEMS) }
    val hasMore = cleaned.size > CHIP_ROW_MAX_ITEMS
    val allDescription = stringResource(Res.string.detail_show_all_desc, title)
    var allFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            if (hasMore) {
                TextButton(
                    onClick = onAll,
                    shape = DriftTheme.shapes.button,
                    modifier =
                        Modifier
                            .onFocusChanged { allFocused = it.isFocused }
                            .driftFocusRing(focused = allFocused, shape = DriftTheme.shapes.button)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .semantics { contentDescription = allDescription },
                ) {
                    Text(
                        text = stringResource(Res.string.detail_btn_all),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            for (name in visibleItems) {
                DetailMetadataChip(label = name)
            }
        }
    }
}

@Composable
private fun DetailMetadataChip(label: String) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions

    Surface(
        shape = DriftTheme.shapes.chip,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(dimensions.detailChipBorderWidth, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AllItemsDialog(
    kind: AllItemsKind,
    meta: MetaDetail,
    onDismiss: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val title =
        when (kind) {
            AllItemsKind.GENRES -> stringResource(Res.string.detail_genres)
            AllItemsKind.CAST -> stringResource(Res.string.detail_cast)
            AllItemsKind.DIRECTORS -> stringResource(Res.string.detail_directors_heading)
        }
    val rawItems =
        when (kind) {
            AllItemsKind.GENRES -> meta.genres
            AllItemsKind.CAST -> meta.cast
            AllItemsKind.DIRECTORS -> meta.directors
        }
    val cleaned = remember(rawItems) { cleanNames(rawItems) }
    val closeRequester = remember { FocusRequester() }
    var closeFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        closeRequester.requestFocus()
    }

    DetailModalDialogFrame(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                TextButton(
                    onClick = onDismiss,
                    shape = DriftTheme.shapes.button,
                    modifier =
                        Modifier
                            .focusRequester(closeRequester)
                            .onFocusChanged { closeFocused = it.isFocused }
                            .driftFocusRing(focused = closeFocused, shape = DriftTheme.shapes.button)
                            .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Text(stringResource(Res.string.detail_close))
                }
            }

            if (kind == AllItemsKind.GENRES) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    for (name in cleaned) {
                        DetailMetadataChip(label = name)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = dimensions.detailDialogListMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    items(cleaned, key = { it }) { name ->
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.xs),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun UnwatchConfirmDialog(
    action: WatchAction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val count =
        when (action) {
            is WatchAction.SetSeasonWatched -> action.count
            is WatchAction.SetAllWatched -> action.count
            else -> 0
        }
    val cancelRequester = remember { FocusRequester() }
    var cancelFocused by remember { mutableStateOf(false) }
    var confirmFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        cancelRequester.requestFocus()
    }

    DetailModalDialogFrame(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(
                text = stringResource(Res.string.detail_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.watch_options_unwatch_dialog_body, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
            ) {
                TextButton(
                    onClick = onDismiss,
                    shape = DriftTheme.shapes.button,
                    modifier =
                        Modifier
                            .focusRequester(cancelRequester)
                            .onFocusChanged { cancelFocused = it.isFocused }
                            .driftFocusRing(focused = cancelFocused, shape = DriftTheme.shapes.button)
                            .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Text(stringResource(Res.string.watch_options_unwatch_cancel))
                }
                Button(
                    onClick = onConfirm,
                    shape = DriftTheme.shapes.button,
                    modifier =
                        Modifier
                            .onFocusChanged { confirmFocused = it.isFocused }
                            .driftFocusRing(focused = confirmFocused, shape = DriftTheme.shapes.button)
                            .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Text(stringResource(Res.string.watch_options_unwatch_confirm))
                }
            }
        }
    }
}

@Composable
fun StreamsPlaceholderDialog(
    videoId: String?,
    onDismiss: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val okRequester = remember { FocusRequester() }
    var okFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        okRequester.requestFocus()
    }

    DetailModalDialogFrame(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(
                    text = stringResource(Res.string.detail_streams_dialog_message),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (videoId != null) {
                    Text(
                        text = stringResource(Res.string.detail_streams_dialog_video_id, videoId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onDismiss,
                    shape = DriftTheme.shapes.button,
                    modifier =
                        Modifier
                            .focusRequester(okRequester)
                            .onFocusChanged { okFocused = it.isFocused }
                            .driftFocusRing(focused = okFocused, shape = DriftTheme.shapes.button)
                            .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Text(stringResource(Res.string.action_ok))
                }
            }
        }
    }
}

@Composable
private fun DetailModalDialogFrame(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dimensions = DriftTheme.dimensions
    val inputModality = LocalInputModality.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = dimensions.detailDialogMaxWidth)
                    .fillMaxWidth()
                    .trackInputModality(inputModality)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Escape) {
                            onDismiss()
                            true
                        } else {
                            false
                        }
                    },
            shape = DriftTheme.shapes.card,
            color = MaterialTheme.colorScheme.surface,
        ) {
            content()
        }
    }
}
