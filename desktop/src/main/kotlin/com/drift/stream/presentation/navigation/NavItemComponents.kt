package com.drift.stream.presentation.navigation

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.nav_addons
import com.drift.stream.resources.nav_discover
import com.drift.stream.resources.nav_downloads
import com.drift.stream.resources.nav_home
import com.drift.stream.resources.nav_library
import com.drift.stream.resources.nav_settings
import com.drift.stream.resources.search_placeholder
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

fun Destination.labelRes(): StringResource =
    when (this) {
        Destination.HOME -> Res.string.nav_home
        Destination.DISCOVER -> Res.string.nav_discover
        Destination.LIBRARY -> Res.string.nav_library
        Destination.DOWNLOADS -> Res.string.nav_downloads
        Destination.ADDONS -> Res.string.nav_addons
        Destination.SETTINGS -> Res.string.nav_settings
    }

fun Destination.icon(): ImageVector =
    when (this) {
        Destination.HOME -> NavIcons.Home
        Destination.DISCOVER -> NavIcons.Discover
        Destination.LIBRARY -> NavIcons.Library
        Destination.DOWNLOADS -> NavIcons.Downloads
        Destination.ADDONS -> NavIcons.Addons
        Destination.SETTINGS -> NavIcons.Settings
    }

@Composable
fun Modifier.driftFocusRing(
    focused: Boolean,
    shape: Shape,
): Modifier {
    val dimensions = DriftTheme.dimensions
    val ringColor = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent
    return border(width = dimensions.focusRingWidth, color = ringColor, shape = shape)
        .padding(dimensions.focusRingOffset)
}

internal fun Modifier.navArrowNavigation(
    focusManager: FocusManager,
    horizontal: Boolean,
): Modifier =
    onPreviewKeyEvent { event ->
        val direction =
            if (event.type == KeyEventType.KeyDown) {
                arrowFocusDirection(event.key, horizontal)
            } else {
                null
            }
        direction != null && focusManager.moveFocus(direction)
    }

private fun arrowFocusDirection(
    key: Key,
    horizontal: Boolean,
): FocusDirection? =
    when {
        horizontal && key == Key.DirectionLeft -> FocusDirection.Previous
        horizontal && key == Key.DirectionRight -> FocusDirection.Next
        !horizontal && key == Key.DirectionUp -> FocusDirection.Previous
        !horizontal && key == Key.DirectionDown -> FocusDirection.Next
        else -> null
    }

@Composable
fun ShellNavItem(
    destination: Destination,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(destination.labelRes())
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val shape = DriftTheme.shapes.button
    val containerColor =
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val contentColor =
        if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier =
            modifier
                .driftFocusRing(focused = isFocused, shape = shape)
                .height(dimensions.navItemHeight)
                .then(if (!showLabel) Modifier.semantics { contentDescription = label } else Modifier)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Tab,
                    onClick = onClick,
                ),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Icon(
                imageVector = destination.icon(),
                contentDescription = null,
                modifier = Modifier.size(dimensions.navIconSize),
            )
            if (showLabel) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun ShellSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = DriftTheme.shapes.button

    Box(modifier = modifier.driftFocusRing(focused = isFocused, shape = shape)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier =
                Modifier
                    .width(DriftTheme.dimensions.searchFieldWidth)
                    .focusRequester(focusRequester)
                    .onFocusChanged { onFocusChange(it.isFocused) },
            singleLine = true,
            interactionSource = interactionSource,
            shape = shape,
            placeholder = { Text(text = stringResource(Res.string.search_placeholder)) },
            leadingIcon = {
                Icon(
                    imageVector = NavIcons.Search,
                    contentDescription = stringResource(Res.string.search_placeholder),
                    modifier = Modifier.size(DriftTheme.dimensions.navIconSize),
                )
            },
        )
    }
}

@Composable
internal fun TopSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    leadingTitle: String? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = DriftTheme.spacing.xl, vertical = DriftTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (leadingTitle != null) Arrangement.SpaceBetween else Arrangement.End,
    ) {
        if (leadingTitle != null) {
            Text(
                text = leadingTitle,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ShellSearchField(
            query = query,
            onQueryChange = onQueryChange,
            focusRequester = focusRequester,
            onFocusChange = onFocusChange,
        )
    }
}
