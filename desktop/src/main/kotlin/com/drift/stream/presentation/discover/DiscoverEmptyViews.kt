package com.drift.stream.presentation.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.drift.stream.domain.model.PosterShape
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.poster.posterWidthFor
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.home_loading_placeholder
import org.jetbrains.compose.resources.stringResource

private const val DISCOVER_SKELETON_COUNT = 12

@Composable
internal fun DiscoverSkeletonGrid(
    gridShape: PosterShape,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val cardWidth = posterWidthFor(gridShape)
    val posterShape = DriftTheme.shapes.poster
    val loadingDesc = stringResource(Res.string.home_loading_placeholder)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = cardWidth),
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = false,
        contentPadding =
            PaddingValues(
                start = spacing.xl,
                end = spacing.xl,
                top = spacing.sm,
                bottom = spacing.xxl,
            ),
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        items(DISCOVER_SKELETON_COUNT) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier =
                        Modifier
                            .width(cardWidth)
                            .height(dimensions.posterRowImageHeight)
                            .clip(posterShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .semantics { contentDescription = loadingDesc },
                )
            }
        }
    }
}

@Composable
internal fun DiscoverMessageView(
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
