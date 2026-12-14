package com.drift.stream.presentation.poster

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.poster_action_add_watchlist
import com.drift.stream.resources.poster_action_details
import com.drift.stream.resources.poster_action_play
import com.drift.stream.resources.poster_action_remove_continue
import com.drift.stream.resources.poster_action_remove_watchlist
import org.jetbrains.compose.resources.stringResource

private data class MenuEntry(
    val label: String,
    val icon: ImageVector,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

internal fun KeyEvent.isContextMenuShortcut(): Boolean {
    val noModifiers = !isCtrlPressed && !isAltPressed && !isMetaPressed
    val matchesTrigger = (key == Key.Menu && !isShiftPressed) || (key == Key.F10 && isShiftPressed)
    return type == KeyEventType.KeyDown && noModifiers && matchesTrigger
}

@Composable
fun PosterContextMenu(
    expanded: Boolean,
    actions: PosterMenuActions,
    onDismiss: () -> Unit,
    onCloseAfterAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = buildPosterMenuEntries(actions)
    val itemRequesters = remember(entries.size) { List(entries.size) { FocusRequester() } }
    var focusedIndex by remember(entries.size) { mutableIntStateOf(0) }
    val inputModality = LocalInputModality.current

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier =
            modifier
                .trackInputModality(inputModality)
                .onPreviewKeyEvent { event ->
                    handleMenuKeyEvent(
                        event = event,
                        itemCount = entries.size,
                        focusedIndex = focusedIndex,
                        onFocusIndex = { index ->
                            focusedIndex = index
                            itemRequesters.getOrNull(index)?.requestFocus()
                        },
                        onDismiss = onDismiss,
                    )
                },
    ) {
        LaunchedEffect(entries.size) {
            focusedIndex = 0
            itemRequesters.firstOrNull()?.requestFocus()
        }

        entries.forEachIndexed { index, entry ->
            ContextMenuActionRow(
                entry = entry,
                requester = itemRequesters[index],
                onFocused = { focusedIndex = index },
                onActivate = {
                    onCloseAfterAction()
                    entry.onClick()
                },
            )
        }
    }
}

@Composable
private fun buildPosterMenuEntries(actions: PosterMenuActions): List<MenuEntry> {
    val playLabel = stringResource(Res.string.poster_action_play)
    val detailsLabel = stringResource(Res.string.poster_action_details)
    val watchlistLabel =
        if (actions.inWatchlist) {
            stringResource(Res.string.poster_action_remove_watchlist)
        } else {
            stringResource(Res.string.poster_action_add_watchlist)
        }
    val watchlistIcon =
        if (actions.inWatchlist) {
            HomeIcons.Bookmark
        } else {
            HomeIcons.BookmarkBorder
        }
    val removeContinueLabel = stringResource(Res.string.poster_action_remove_continue)

    return buildList {
        add(MenuEntry(label = playLabel, icon = HomeIcons.PlayArrow, onClick = actions.onPlay))
        add(MenuEntry(label = detailsLabel, icon = HomeIcons.Info, onClick = actions.onDetails))
        add(MenuEntry(label = watchlistLabel, icon = watchlistIcon, onClick = actions.onToggleWatchlist))
        val onRemoveContinue = actions.onRemoveContinue
        if (onRemoveContinue != null) {
            add(
                MenuEntry(
                    label = removeContinueLabel,
                    icon = HomeIcons.Delete,
                    isDestructive = true,
                    onClick = onRemoveContinue,
                ),
            )
        }
    }
}

private fun handleMenuKeyEvent(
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
private fun ContextMenuActionRow(
    entry: MenuEntry,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onActivate: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val tint =
        if (entry.isDestructive) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurface
        }

    DropdownMenuItem(
        text = { Text(text = entry.label, color = tint) },
        leadingIcon = {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = tint,
            )
        },
        onClick = onActivate,
        modifier =
            Modifier
                .focusRequester(requester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused) {
                        onFocused()
                    }
                }.driftFocusRing(focused = focused, shape = DriftTheme.shapes.button),
    )
}

@Preview
@Composable
internal fun PosterContextMenuPreviewLight() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            Box(modifier = Modifier.padding(DriftTheme.spacing.xl)) {
                PosterContextMenu(
                    expanded = true,
                    actions =
                        PosterMenuActions(
                            inWatchlist = false,
                            onPlay = {},
                            onDetails = {},
                            onToggleWatchlist = {},
                            onRemoveContinue = {},
                        ),
                    onDismiss = {},
                    onCloseAfterAction = {},
                )
            }
        }
    }
}

@Preview
@Composable
internal fun PosterContextMenuPreviewDark() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            Box(modifier = Modifier.padding(DriftTheme.spacing.xl)) {
                PosterContextMenu(
                    expanded = true,
                    actions =
                        PosterMenuActions(
                            inWatchlist = true,
                            onPlay = {},
                            onDetails = {},
                            onToggleWatchlist = {},
                            onRemoveContinue = null,
                        ),
                    onDismiss = {},
                    onCloseAfterAction = {},
                )
            }
        }
    }
}
