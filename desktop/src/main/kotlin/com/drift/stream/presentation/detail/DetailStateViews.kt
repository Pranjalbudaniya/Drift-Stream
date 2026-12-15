package com.drift.stream.presentation.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.drift.stream.domain.model.AppError
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.DetailIcons
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.action_back
import com.drift.stream.resources.detail_btn_addons
import com.drift.stream.resources.detail_loading_desc
import com.drift.stream.resources.detail_refresh
import com.drift.stream.resources.detail_stale_banner
import com.drift.stream.resources.retry
import org.jetbrains.compose.resources.stringResource

private const val BACK_SURFACE_ALPHA = 0.85f
private const val SKELETON_LINE_COUNT = 4

@Composable
internal fun DetailBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val shape = DriftTheme.shapes.button
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val label = stringResource(Res.string.action_back)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = BACK_SURFACE_ALPHA),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier =
            modifier
                .onFocusChanged { focused = it.isFocused }
                .driftFocusRing(focused = focused, shape = shape)
                .clip(shape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onBack,
                ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            Icon(
                imageVector = DetailIcons.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(dimensions.detailActionIconSize),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun DetailLoadingView(
    headerHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val loadingDesc = stringResource(Res.string.detail_loading_desc)

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .semantics { contentDescription = loadingDesc },
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                modifier = Modifier.widthIn(max = dimensions.detailContentMaxWidth).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimensions.detailHeaderGap),
            ) {
                Box(
                    modifier =
                        Modifier
                            .padding(top = spacing.lg)
                            .size(width = dimensions.posterCardWidth, height = dimensions.posterRowImageHeight)
                            .clip(DriftTheme.shapes.poster)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                Column(
                    modifier = Modifier.weight(1f).padding(top = spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    DetailSkeletonBlock(
                        width = dimensions.detailSkeletonTitleWidth,
                        height = dimensions.detailSkeletonTitleHeight,
                    )
                    DetailSkeletonBlock(
                        width = dimensions.detailSkeletonSubtitleWidth,
                        height = dimensions.detailSkeletonSubtitleHeight,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        DetailSkeletonBlock(
                            width = dimensions.detailSkeletonButtonWidth,
                            height = dimensions.detailSkeletonButtonHeight,
                        )
                        DetailSkeletonBlock(
                            width = dimensions.detailSkeletonButtonWidth,
                            height = dimensions.detailSkeletonButtonHeight,
                        )
                    }
                    repeat(SKELETON_LINE_COUNT) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .height(dimensions.detailSkeletonLineHeight)
                                    .clip(DriftTheme.shapes.button)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSkeletonBlock(
    width: Dp,
    height: Dp,
) {
    Box(
        modifier =
            Modifier
                .size(width = width, height = height)
                .clip(DriftTheme.shapes.button)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

@Composable
internal fun DetailErrorView(
    titleFallback: String,
    error: AppError,
    onRetry: () -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var retryFocused by remember { mutableStateOf(false) }
    var addonsFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            shape = DriftTheme.shapes.card,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier.widthIn(max = dimensions.detailErrorCardMaxWidth).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                if (titleFallback.isNotBlank()) {
                    Text(
                        text = titleFallback,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = formatDetailError(error),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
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
                    if (error is AppError.NotFound) {
                        OutlinedButton(
                            onClick = onOpenAddons,
                            shape = DriftTheme.shapes.button,
                            modifier =
                                Modifier
                                    .onFocusChanged { addonsFocused = it.isFocused }
                                    .driftFocusRing(focused = addonsFocused, shape = DriftTheme.shapes.button)
                                    .pointerHoverIcon(PointerIcon.Hand),
                        ) {
                            Text(stringResource(Res.string.detail_btn_addons))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailStaleBanner(
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var refreshFocused by remember { mutableStateOf(false) }

    Card(
        shape = DriftTheme.shapes.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.md, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                Icon(
                    imageVector = HomeIcons.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(dimensions.detailActionIconSize),
                )
                Text(
                    text = stringResource(Res.string.detail_stale_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(spacing.sm))
            TextButton(
                onClick = onRefresh,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { refreshFocused = it.isFocused }
                        .driftFocusRing(focused = refreshFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Text(stringResource(Res.string.detail_refresh))
            }
        }
    }
}
