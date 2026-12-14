package com.drift.stream.presentation.poster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.list_status_completed
import com.drift.stream.resources.list_status_dropped
import com.drift.stream.resources.list_status_on_hold
import com.drift.stream.resources.list_status_plan_to_watch
import com.drift.stream.resources.list_status_watching
import com.drift.stream.resources.watchlist_remove_cancel_button
import com.drift.stream.resources.watchlist_remove_confirm_body
import com.drift.stream.resources.watchlist_remove_confirm_button
import com.drift.stream.resources.watchlist_remove_confirm_title
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun WatchlistRemoveConfirmDialog(
    status: ListStatus,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val inputModality = LocalInputModality.current
    val cancelFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        cancelFocusRequester.requestFocus()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = dimensions.addonDialogMaxWidth)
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
            Column(
                modifier = Modifier.fillMaxWidth().padding(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Text(
                    text = stringResource(Res.string.watchlist_remove_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(Res.string.watchlist_remove_confirm_body, status.toDisplayLabel()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
                ) {
                    var cancelFocused by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = onDismiss,
                        shape = DriftTheme.shapes.button,
                        modifier =
                            Modifier
                                .focusRequester(cancelFocusRequester)
                                .onFocusChanged { cancelFocused = it.isFocused }
                                .driftFocusRing(cancelFocused, DriftTheme.shapes.button),
                    ) {
                        Text(stringResource(Res.string.watchlist_remove_cancel_button))
                    }

                    var removeFocused by remember { mutableStateOf(false) }
                    TextButton(
                        onClick = onConfirm,
                        shape = DriftTheme.shapes.button,
                        modifier =
                            Modifier
                                .onFocusChanged { removeFocused = it.isFocused }
                                .driftFocusRing(removeFocused, DriftTheme.shapes.button),
                    ) {
                        Text(
                            text = stringResource(Res.string.watchlist_remove_confirm_button),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ListStatus.toDisplayLabel(): String =
    when (this) {
        ListStatus.PLAN_TO_WATCH -> stringResource(Res.string.list_status_plan_to_watch)
        ListStatus.WATCHING -> stringResource(Res.string.list_status_watching)
        ListStatus.COMPLETED -> stringResource(Res.string.list_status_completed)
        ListStatus.ON_HOLD -> stringResource(Res.string.list_status_on_hold)
        ListStatus.DROPPED -> stringResource(Res.string.list_status_dropped)
    }

@Preview
@Composable
internal fun WatchlistRemoveConfirmDialogPreviewLight() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        WatchlistRemoveConfirmDialog(
            status = ListStatus.WATCHING,
            onConfirm = {},
            onDismiss = {},
        )
    }
}

@Preview
@Composable
internal fun WatchlistRemoveConfirmDialogPreviewDark() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        WatchlistRemoveConfirmDialog(
            status = ListStatus.COMPLETED,
            onConfirm = {},
            onDismiss = {},
        )
    }
}
