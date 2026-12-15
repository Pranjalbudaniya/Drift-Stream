package com.drift.stream.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import com.drift.stream.domain.model.ListStatus
import com.drift.stream.domain.model.TypeDisplay
import com.drift.stream.domain.usecase.typeDisplay
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.discover_type_movie
import com.drift.stream.resources.discover_type_series
import com.drift.stream.resources.list_status_completed
import com.drift.stream.resources.list_status_dropped
import com.drift.stream.resources.list_status_on_hold
import com.drift.stream.resources.list_status_plan_to_watch
import com.drift.stream.resources.list_status_watching
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ListStatus.toDisplayLabel(): String =
    when (this) {
        ListStatus.PLAN_TO_WATCH -> stringResource(Res.string.list_status_plan_to_watch)
        ListStatus.WATCHING -> stringResource(Res.string.list_status_watching)
        ListStatus.COMPLETED -> stringResource(Res.string.list_status_completed)
        ListStatus.ON_HOLD -> stringResource(Res.string.list_status_on_hold)
        ListStatus.DROPPED -> stringResource(Res.string.list_status_dropped)
    }

internal fun KeyEvent.isContextMenuShortcut(): Boolean {
    val noModifiers = !isCtrlPressed && !isAltPressed && !isMetaPressed
    val matchesTrigger = (key == Key.Menu && !isShiftPressed) || (key == Key.F10 && isShiftPressed)
    return type == KeyEventType.KeyDown && noModifiers && matchesTrigger
}

internal fun handleDropdownMenuKeyEvent(
    event: KeyEvent,
    itemCount: Int,
    focusedIndex: Int,
    onFocusIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown || itemCount <= 0) return false
    return when (event.key) {
        Key.Escape -> {
            onDismiss()
            true
        }

        Key.DirectionDown -> {
            onFocusIndex((focusedIndex + 1) % itemCount)
            true
        }

        Key.DirectionUp -> {
            onFocusIndex((focusedIndex - 1 + itemCount) % itemCount)
            true
        }

        Key.MoveHome -> {
            onFocusIndex(0)
            true
        }

        Key.MoveEnd -> {
            onFocusIndex(itemCount - 1)
            true
        }

        else -> {
            false
        }
    }
}

@Composable
internal fun discoverTypeLabel(type: String): String =
    when (val display = typeDisplay(type)) {
        is TypeDisplay.Movie -> stringResource(Res.string.discover_type_movie)
        is TypeDisplay.Series -> stringResource(Res.string.discover_type_series)
        is TypeDisplay.Custom -> display.label
    }

@Composable
internal fun MessageView(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    buttonText: String? = null,
    onButtonClick: (() -> Unit)? = null,
    isOutlinedButton: Boolean = false,
) {
    val spacing = DriftTheme.spacing
    var buttonFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (message != null) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (buttonText != null && onButtonClick != null) {
                Spacer(modifier = Modifier.height(spacing.xs))
                val buttonModifier =
                    Modifier
                        .onFocusChanged { buttonFocused = it.isFocused }
                        .driftFocusRing(focused = buttonFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand)
                if (isOutlinedButton) {
                    OutlinedButton(
                        onClick = onButtonClick,
                        shape = DriftTheme.shapes.button,
                        modifier = buttonModifier,
                    ) {
                        Text(buttonText)
                    }
                } else {
                    Button(
                        onClick = onButtonClick,
                        shape = DriftTheme.shapes.button,
                        modifier = buttonModifier,
                    ) {
                        Text(buttonText)
                    }
                }
            }
        }
    }
}
