package com.drift.stream.presentation.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.focusRingVisible
import com.drift.stream.presentation.theme.tokens.icons.DriftLogoTile
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.app_name
import com.drift.stream.resources.nav_addons
import com.drift.stream.resources.nav_discover
import com.drift.stream.resources.nav_downloads
import com.drift.stream.resources.nav_home
import com.drift.stream.resources.nav_library
import com.drift.stream.resources.nav_settings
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

internal val FocusRingVisible = SemanticsPropertyKey<Boolean>("FocusRingVisible")
private var SemanticsPropertyReceiver.focusRingVisible by FocusRingVisible

@Composable
fun Modifier.driftFocusRing(
    focused: Boolean,
    shape: Shape,
    textInput: Boolean = false,
): Modifier {
    val visible =
        focusRingVisible(
            focused = focused,
            textInput = textInput,
            keyboardActive = LocalInputModality.current.keyboardActive,
        )
    val dimensions = DriftTheme.dimensions
    val ringColor = if (visible) MaterialTheme.colorScheme.primary else Color.Transparent
    return semantics { focusRingVisible = visible }
        .border(width = dimensions.focusRingWidth, color = ringColor, shape = shape)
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
internal fun navContentColor(
    selected: Boolean,
    hovered: Boolean,
): Color =
    when {
        selected -> MaterialTheme.colorScheme.onSecondaryContainer
        hovered -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

@Composable
internal fun ShellBrandHeader(
    logoSize: Dp,
    titleStyle: TextStyle?,
    modifier: Modifier = Modifier,
) {
    val appName = stringResource(Res.string.app_name)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DriftTheme.spacing.sm),
    ) {
        Image(
            imageVector = DriftLogoTile,
            contentDescription = appName,
            modifier = Modifier.size(logoSize),
        )
        if (titleStyle != null) {
            Text(
                text = appName,
                style = titleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false,
            )
        }
    }
}

@Composable
fun ShellNavItem(
    destination: Destination,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = DriftTheme.spacing.lg,
    iconSpacing: Dp = DriftTheme.spacing.md,
) {
    val label = stringResource(destination.labelRes())
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val dimensions = DriftTheme.dimensions
    val shape = DriftTheme.shapes.button
    val containerColor =
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val contentColor = navContentColor(selected = selected, hovered = isHovered)

    Box(
        modifier =
            modifier
                .driftFocusRing(focused = isFocused, shape = shape)
                .height(dimensions.navItemHeight)
                .clip(shape)
                .background(containerColor)
                .pointerHoverIcon(PointerIcon.Hand)
                .then(if (!showLabel) Modifier.semantics { contentDescription = label } else Modifier)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = horizontalPadding)
                    .then(if (!showLabel) Modifier.fillMaxWidth() else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement =
                if (showLabel) {
                    Arrangement.spacedBy(iconSpacing)
                } else {
                    Arrangement.Center
                },
        ) {
            Icon(
                imageVector = destination.icon(),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(dimensions.navIconSize),
            )
            if (showLabel) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun IconRailNavItem(
    destination: Destination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(destination.labelRes())
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val keyboardFocusVisible = isFocused && LocalInputModality.current.keyboardActive
    val showLabel = isHovered || keyboardFocusVisible
    val dimensions = DriftTheme.dimensions
    val spacing = DriftTheme.spacing
    val pillColor =
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    val iconTint = navContentColor(selected = selected, hovered = isHovered)
    val labelColor =
        if (selected || isHovered || keyboardFocusVisible) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xs)
                .driftFocusRing(focused = isFocused, shape = DriftTheme.shapes.chip)
                .height(dimensions.iconRailItemHeight)
                .clip(DriftTheme.shapes.chip)
                .pointerHoverIcon(PointerIcon.Hand)
                .then(if (!showLabel) Modifier.semantics { contentDescription = label } else Modifier)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(width = dimensions.iconRailPillWidth, height = dimensions.iconRailPillHeight)
                        .clip(DriftTheme.shapes.button)
                        .background(pillColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = destination.icon(),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(dimensions.navIconSize),
                )
            }
            Box(
                modifier = Modifier.height(dimensions.iconRailLabelHeight),
                contentAlignment = Alignment.Center,
            ) {
                RailHoverLabel(
                    visible = showLabel,
                    label = label,
                    color = labelColor,
                )
            }
        }
    }
}

@Composable
private fun RailHoverLabel(
    visible: Boolean,
    label: String,
    color: Color,
) {
    val motion = DriftTheme.motion
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = motion.durationShort, easing = motion.standardEasing)),
        exit = fadeOut(tween(durationMillis = motion.durationShort, easing = motion.standardEasing)),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}
