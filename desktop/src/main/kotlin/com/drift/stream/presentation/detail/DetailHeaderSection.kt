package com.drift.stream.presentation.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.drift.stream.domain.model.MetaDetail
import com.drift.stream.presentation.common.PosterImage
import com.drift.stream.presentation.common.resolvePosterImageLoader
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.detail_cast
import com.drift.stream.resources.detail_directors_heading
import com.drift.stream.resources.detail_genres
import com.drift.stream.resources.detail_read_less
import com.drift.stream.resources.detail_read_more
import org.jetbrains.compose.resources.stringResource

private const val GRADIENT_MID_STOP = 0.45f
private const val TITLE_MAX_LINES = 2
private const val SYNOPSIS_COLLAPSED_LINES = 4

@Composable
internal fun DetailHeaderSection(
    state: DetailUiState.Content,
    headerHeight: Dp,
    watchlistMenuOpen: Boolean,
    onWatchlistMenuOpenChange: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onEvent: (DetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val meta = state.meta
    val backdropTopSpacer = (headerHeight - dimensions.detailPosterOverlap).coerceAtLeast(spacing.lg)
    val infoTopOffset = dimensions.detailPosterOverlap + spacing.sm

    Box(modifier = modifier.fillMaxWidth()) {
        DetailBackdropBox(
            backdropUrl = meta.background ?: meta.poster,
            title = meta.name,
            modifier = Modifier.fillMaxWidth().height(headerHeight),
        )

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = backdropTopSpacer, start = spacing.xl, end = spacing.xl),
            contentAlignment = Alignment.TopCenter,
        ) {
            Row(
                modifier = Modifier.widthIn(max = dimensions.detailContentMaxWidth).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimensions.detailHeaderGap),
                verticalAlignment = Alignment.Top,
            ) {
                DetailPosterTile(
                    posterUrl = meta.poster,
                    name = meta.name,
                )

                DetailHeaderInfoColumn(
                    state = state,
                    watchlistMenuOpen = watchlistMenuOpen,
                    onWatchlistMenuOpenChange = onWatchlistMenuOpenChange,
                    onDownloadClick = onDownloadClick,
                    onEvent = onEvent,
                    modifier = Modifier.weight(1f).padding(top = infoTopOffset),
                )
            }
        }
    }
}

@Composable
private fun DetailBackdropBox(
    backdropUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    val resolvedLoader = resolvePosterImageLoader()
    val gradientColor = MaterialTheme.colorScheme.background
    val trimmedUrl = backdropUrl?.trim()?.takeIf { it.isNotEmpty() }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (trimmedUrl != null) {
            val request =
                remember(trimmedUrl, platformContext) {
                    ImageRequest
                        .Builder(platformContext)
                        .data(trimmedUrl)
                        .crossfade(true)
                        .build()
                }
            AsyncImage(
                model = request,
                imageLoader = resolvedLoader,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            GRADIENT_MID_STOP to Color.Transparent,
                            1f to gradientColor,
                        ),
                    ),
        )
    }
}

@Composable
private fun DetailPosterTile(
    posterUrl: String?,
    name: String,
) {
    val dimensions = DriftTheme.dimensions
    val posterShape = DriftTheme.shapes.poster

    Surface(
        shape = posterShape,
        shadowElevation = dimensions.detailPosterShadowElevation,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.width(dimensions.posterCardWidth).height(dimensions.posterRowImageHeight),
    ) {
        PosterImage(
            url = posterUrl,
            name = name,
            contentDescription = name,
            modifier = Modifier.fillMaxSize().clip(posterShape),
        )
    }
}

@Composable
private fun DetailHeaderInfoColumn(
    state: DetailUiState.Content,
    watchlistMenuOpen: Boolean,
    onWatchlistMenuOpenChange: (Boolean) -> Unit,
    onDownloadClick: () -> Unit,
    onEvent: (DetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val meta = state.meta
    val metadataLine = remember(meta) { formatMetadataLine(meta) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Text(
            text = meta.name,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = TITLE_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
        )

        if (metadataLine != null) {
            Text(
                text = metadataLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(spacing.xs))

        DetailActionsRow(
            state = state,
            watchlistMenuOpen = watchlistMenuOpen,
            onWatchlistMenuOpenChange = onWatchlistMenuOpenChange,
            onDownloadClick = onDownloadClick,
            onEvent = onEvent,
        )

        val description = meta.description?.takeIf { it.isNotBlank() }
        if (description != null) {
            Spacer(modifier = Modifier.height(spacing.xs))
            DetailSynopsisSection(
                description = description,
                isExpanded = state.isSynopsisExpanded,
                onToggleSynopsis = { onEvent(DetailEvent.ToggleSynopsis) },
            )
        }
    }
}

@Composable
private fun DetailSynopsisSection(
    description: String,
    isExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    var canOverflow by remember(description) { mutableStateOf(false) }
    var toggleFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (isExpanded) Int.MAX_VALUE else SYNOPSIS_COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                val overflows =
                    if (isExpanded) {
                        result.lineCount > SYNOPSIS_COLLAPSED_LINES
                    } else {
                        result.hasVisualOverflow || result.lineCount > SYNOPSIS_COLLAPSED_LINES
                    }
                if (overflows) {
                    canOverflow = true
                }
            },
        )

        if (canOverflow) {
            TextButton(
                onClick = onToggleSynopsis,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { toggleFocused = it.isFocused }
                        .driftFocusRing(focused = toggleFocused, shape = DriftTheme.shapes.button)
                        .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Text(
                    text =
                        stringResource(
                            if (isExpanded) Res.string.detail_read_less else Res.string.detail_read_more,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
internal fun DetailChipSectionsBlock(
    meta: MetaDetail,
    onOpenAll: (AllItemsKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        DetailChipRowSection(
            title = stringResource(Res.string.detail_genres),
            items = meta.genres,
            onAll = { onOpenAll(AllItemsKind.GENRES) },
        )
        DetailChipRowSection(
            title = stringResource(Res.string.detail_cast),
            items = meta.cast,
            onAll = { onOpenAll(AllItemsKind.CAST) },
        )
        DetailChipRowSection(
            title = stringResource(Res.string.detail_directors_heading),
            items = meta.directors,
            onAll = { onOpenAll(AllItemsKind.DIRECTORS) },
        )
    }
}
