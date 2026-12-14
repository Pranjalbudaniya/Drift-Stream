package com.drift.stream.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import com.drift.stream.domain.model.AppError
import com.drift.stream.domain.model.MetaPreview
import com.drift.stream.domain.model.PosterMark
import com.drift.stream.presentation.addons.formatAddonError
import com.drift.stream.presentation.addons.toUserMessage
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.poster.HoverCardController
import com.drift.stream.presentation.poster.MetaPosterRow
import com.drift.stream.presentation.poster.PosterSkeletonRow
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.retry
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HomeRowView(
    row: HomeRow,
    listState: LazyListState,
    focusController: HomeFocusController,
    onRetry: () -> Unit,
    onOpenDetail: (type: String, id: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
    posterMarks: Map<String, PosterMark> = emptyMap(),
    watchlistIds: Set<String> = emptySet(),
    onToggleWatchlist: (MetaPreview) -> Unit = {},
    hoverController: HoverCardController? = null,
    onMenuOpenChange: (Boolean) -> Unit = {},
) {
    val spacing = DriftTheme.spacing
    when (val status = row.status) {
        is RowStatus.Loaded -> {
            MetaPosterRow(
                rowKey = row.spec.key,
                title = row.spec.title,
                items = status.items,
                listState = listState,
                focusController = focusController,
                onOpenItem = { item -> onOpenDetail(item.type, item.id, item.name) },
                modifier = modifier,
                posterMarks = posterMarks,
                watchlistIds = watchlistIds,
                onToggleWatchlist = onToggleWatchlist,
                hoverController = hoverController,
                onMenuOpenChange = onMenuOpenChange,
            )
        }

        is RowStatus.Loading,
        is RowStatus.Failed,
        -> {
            Column(modifier = modifier.fillMaxWidth().padding(vertical = spacing.sm)) {
                Text(
                    text = row.spec.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = spacing.xl),
                )
                Spacer(modifier = Modifier.height(spacing.sm))
                if (status is RowStatus.Loading) {
                    PosterSkeletonRow()
                } else if (status is RowStatus.Failed) {
                    FailedRowCard(error = status.error, onRetry = onRetry)
                }
            }
        }
    }
}

@Composable
private fun FailedRowCard(
    error: AppError,
    onRetry: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val errorText = formatAddonError(error.toUserMessage())
    var retryFocused by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.xl),
        shape = DriftTheme.shapes.card,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Button(
                onClick = onRetry,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { retryFocused = it.isFocused }
                        .driftFocusRing(focused = retryFocused, shape = DriftTheme.shapes.button),
            ) {
                Text(stringResource(Res.string.retry))
            }
        }
    }
}
