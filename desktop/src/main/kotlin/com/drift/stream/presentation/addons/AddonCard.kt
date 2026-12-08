package com.drift.stream.presentation.addons

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.usecase.toDisplayHost
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_badge_18_plus
import com.drift.stream.resources.addon_catalogs_chip
import com.drift.stream.resources.addon_configure
import com.drift.stream.resources.addon_copy_url
import com.drift.stream.resources.addon_enabled_label
import com.drift.stream.resources.addon_hidden_by_family_mode
import com.drift.stream.resources.addon_meta_chip
import com.drift.stream.resources.addon_move_down
import com.drift.stream.resources.addon_move_up
import com.drift.stream.resources.addon_overflow_description
import com.drift.stream.resources.addon_refresh
import com.drift.stream.resources.addon_refresh_failed_label
import com.drift.stream.resources.addon_remove
import com.drift.stream.resources.addon_streams_chip
import com.drift.stream.resources.addon_subtitles_chip
import org.jetbrains.compose.resources.stringResource

private const val STREAM_RESOURCE = "stream"
private const val META_RESOURCE = "meta"
private const val SUBTITLES_RESOURCE = "subtitles"
private const val DISABLED_ALPHA = 0.5f
private const val FULL_ALPHA = 1f
private const val DESCRIPTION_MAX_LINES = 2

@Composable
fun AddonLogo(
    addonName: String,
    modifier: Modifier = Modifier,
    size: Dp = DriftTheme.dimensions.addonLogoSize,
) {
    val initial = addonName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Box(
        modifier =
            modifier
                .size(size)
                .clip(DriftTheme.shapes.chip)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun AddonCard(
    addon: Addon,
    isFirst: Boolean,
    isLast: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRefresh: () -> Unit,
    onConfigure: () -> Unit,
    onCopyUrl: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    isFamilyMode: Boolean = false,
    failedRefresh: Boolean = false,
) {
    val spacing = DriftTheme.spacing
    val host = remember(addon.transportUrl) { addon.transportUrl.toDisplayHost() }
    val isLockedAdult = isFamilyMode && addon.isAdult
    val contentAlpha = if (addon.enabled && !isLockedAdult) FULL_ALPHA else DISABLED_ALPHA

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = DriftTheme.shapes.card,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            AddonCardHeader(
                addon = addon,
                contentAlpha = contentAlpha,
                failedRefresh = failedRefresh,
            )

            if (addon.manifest.description.isNotBlank()) {
                Text(
                    text = addon.manifest.description,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = DESCRIPTION_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alpha(contentAlpha),
                )
            }

            AddonChipsFlowRow(
                addon = addon,
                host = host,
                modifier = Modifier.alpha(contentAlpha),
            )

            AddonCardActions(
                addon = addon,
                isLockedAdult = isLockedAdult,
                isFirst = isFirst,
                isLast = isLast,
                onToggleEnabled = onToggleEnabled,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onRefresh = onRefresh,
                onConfigure = onConfigure,
                onCopyUrl = onCopyUrl,
                onRemove = onRemove,
            )
        }
    }
}

@Composable
private fun AddonCardHeader(
    addon: Addon,
    contentAlpha: Float,
    failedRefresh: Boolean,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    Row(
        modifier = Modifier.fillMaxWidth().alpha(contentAlpha),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AddonLogo(addonName = addon.manifest.name)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
            Text(
                text = addon.manifest.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "v${addon.manifest.version}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (failedRefresh) {
                val failedText = stringResource(Res.string.addon_refresh_failed_label)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    Icon(
                        imageVector = AddonIcons.Warning,
                        contentDescription = failedText,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(dimensions.addonWarningIconSize),
                    )
                    Text(
                        text = failedText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddonCardActions(
    addon: Addon,
    isLockedAdult: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRefresh: () -> Unit,
    onConfigure: () -> Unit,
    onCopyUrl: () -> Unit,
    onRemove: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            val enabledDescription = stringResource(Res.string.addon_enabled_label, addon.manifest.name)
            val switchInteraction = remember { MutableInteractionSource() }
            val switchFocused by switchInteraction.collectIsFocusedAsState()
            Switch(
                checked = if (isLockedAdult) false else addon.enabled,
                enabled = !isLockedAdult,
                interactionSource = switchInteraction,
                onCheckedChange = { if (!isLockedAdult) onToggleEnabled(it) },
                modifier =
                    Modifier
                        .driftFocusRing(switchFocused, DriftTheme.shapes.button)
                        .semantics { contentDescription = enabledDescription },
            )
            if (isLockedAdult) {
                AddonFamilyModeLock()
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            CardIconButton(
                icon = AddonIcons.ArrowUpward,
                contentDescription = stringResource(Res.string.addon_move_up),
                enabled = !isFirst,
                onClick = onMoveUp,
            )
            CardIconButton(
                icon = AddonIcons.ArrowDownward,
                contentDescription = stringResource(Res.string.addon_move_down),
                enabled = !isLast,
                onClick = onMoveDown,
            )
            CardIconButton(
                icon = AddonIcons.Refresh,
                contentDescription = stringResource(Res.string.addon_refresh),
                enabled = true,
                onClick = onRefresh,
            )
            AddonOverflowMenu(
                addon = addon,
                onConfigure = onConfigure,
                onCopyUrl = onCopyUrl,
                onRemove = onRemove,
            )
        }
    }
}

@Composable
private fun CardIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier =
            Modifier
                .driftFocusRing(isFocused, DriftTheme.shapes.button)
                .semantics { this.contentDescription = contentDescription },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(DriftTheme.dimensions.addonActionIconSize),
        )
    }
}

@Composable
private fun AddonOverflowMenu(
    addon: Addon,
    onConfigure: () -> Unit,
    onCopyUrl: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val menuDesc = stringResource(Res.string.addon_overflow_description, addon.manifest.name)
    val menuInteraction = remember { MutableInteractionSource() }
    val menuFocused by menuInteraction.collectIsFocusedAsState()

    Box {
        IconButton(
            onClick = { menuExpanded = true },
            interactionSource = menuInteraction,
            modifier =
                Modifier
                    .driftFocusRing(menuFocused, DriftTheme.shapes.button)
                    .semantics { contentDescription = menuDesc },
        ) {
            Icon(
                imageVector = AddonIcons.MoreVert,
                contentDescription = null,
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            if (addon.manifest.behaviorHints.configurable) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.addon_configure)) },
                    onClick = {
                        menuExpanded = false
                        onConfigure()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.addon_copy_url)) },
                onClick = {
                    menuExpanded = false
                    onCopyUrl()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(Res.string.addon_remove),
                        color = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    menuExpanded = false
                    onRemove()
                },
            )
        }
    }
}

@Composable
private fun AddonFamilyModeLock() {
    val spacing = DriftTheme.spacing
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Box(
            modifier =
                Modifier
                    .clip(DriftTheme.shapes.chip)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = spacing.sm, vertical = spacing.xxs),
        ) {
            Text(
                text = stringResource(Res.string.addon_badge_18_plus),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        Text(
            text = stringResource(Res.string.addon_hidden_by_family_mode),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonChipsFlowRow(
    addon: Addon,
    host: String,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        if (addon.manifest.catalogs.isNotEmpty()) {
            CapabilityBadge(stringResource(Res.string.addon_catalogs_chip), emphasized = true)
        }
        if (addon.manifest.resources.any { it.name == META_RESOURCE }) {
            CapabilityBadge(stringResource(Res.string.addon_meta_chip), emphasized = true)
        }
        if (addon.manifest.resources.any { it.name == STREAM_RESOURCE }) {
            CapabilityBadge(stringResource(Res.string.addon_streams_chip), emphasized = true)
        }
        if (addon.manifest.resources.any { it.name == SUBTITLES_RESOURCE }) {
            CapabilityBadge(stringResource(Res.string.addon_subtitles_chip), emphasized = true)
        }
        CapabilityBadge(host, emphasized = false)
    }
}

@Composable
private fun CapabilityBadge(
    label: String,
    emphasized: Boolean,
) {
    val spacing = DriftTheme.spacing
    val bg =
        if (emphasized) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    val fg =
        if (emphasized) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    Surface(
        shape = DriftTheme.shapes.chip,
        color = bg,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs),
        )
    }
}
