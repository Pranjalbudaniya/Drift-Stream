package com.drift.stream.presentation.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.poster.PosterSkeletonRow
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.retry
import com.drift.stream.resources.search_failed_some
import com.drift.stream.resources.search_no_results_body
import com.drift.stream.resources.search_no_results_title
import com.drift.stream.resources.search_too_short
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TooShortHintView() {
    val spacing = DriftTheme.spacing
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = spacing.xl, vertical = spacing.md),
        contentAlignment = Alignment.TopEnd,
    ) {
        Text(
            text = stringResource(Res.string.search_too_short),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SearchSkeletonRows() {
    val spacing = DriftTheme.spacing
    Column(modifier = Modifier.fillMaxSize()) {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(modifier = Modifier.height(spacing.md))
        PosterSkeletonRow()
        Spacer(modifier = Modifier.height(spacing.lg))
        PosterSkeletonRow()
    }
}

@Composable
internal fun NoResultsView(
    uiState: SearchUiState,
    onRetry: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    Column(
        modifier = Modifier.fillMaxSize().padding(spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(Res.string.search_no_results_title, uiState.normalizedQuery),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = stringResource(Res.string.search_no_results_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!uiState.isSearching && uiState.failedCount > 0) {
            Spacer(modifier = Modifier.height(spacing.md))
            PartialFailureBanner(failedCount = uiState.failedCount, onRetry = onRetry)
        }
    }
}

@Composable
internal fun PartialFailureBanner(
    failedCount: Int,
    onRetry: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    var retryFocused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl, vertical = spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = pluralStringResource(Res.plurals.search_failed_some, failedCount, failedCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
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
    }
}
