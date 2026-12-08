package com.drift.stream.presentation.addons

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.drift.stream.domain.model.AddonCategory
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_category_catalogs
import com.drift.stream.resources.addon_category_other
import com.drift.stream.resources.addon_category_streams
import com.drift.stream.resources.addon_category_subtitles
import com.drift.stream.resources.addon_empty_catalogs
import com.drift.stream.resources.addon_empty_other
import com.drift.stream.resources.addon_empty_streams
import com.drift.stream.resources.addon_empty_subtitles
import com.drift.stream.resources.addon_manager_add_cinemeta
import com.drift.stream.resources.addon_manager_empty_desc
import com.drift.stream.resources.addon_manager_empty_title
import com.drift.stream.resources.addon_manager_retry
import com.drift.stream.resources.addon_manager_seed_failed_title
import com.drift.stream.resources.addon_manager_seed_loading
import com.drift.stream.resources.addon_search_no_matches
import org.jetbrains.compose.resources.stringResource

@Composable
fun AddonSectionHeader(
    category: AddonCategory,
    modifier: Modifier = Modifier,
) {
    val titleRes =
        when (category) {
            AddonCategory.CATALOGS -> Res.string.addon_category_catalogs
            AddonCategory.STREAMS -> Res.string.addon_category_streams
            AddonCategory.SUBTITLES -> Res.string.addon_category_subtitles
            AddonCategory.OTHER -> Res.string.addon_category_other
        }
    Text(
        text = stringResource(titleRes),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier =
            modifier
                .semantics { heading() }
                .padding(top = DriftTheme.spacing.sm, bottom = DriftTheme.spacing.xs),
    )
}

@Composable
fun EmptyCategoryView(
    category: AddonCategory,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val emptyMessage =
        when (category) {
            AddonCategory.CATALOGS -> stringResource(Res.string.addon_empty_catalogs)
            AddonCategory.STREAMS -> stringResource(Res.string.addon_empty_streams)
            AddonCategory.SUBTITLES -> stringResource(Res.string.addon_empty_subtitles)
            AddonCategory.OTHER -> stringResource(Res.string.addon_empty_other)
        }
    Box(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun EmptySearchMatchesView(modifier: Modifier = Modifier) {
    val spacing = DriftTheme.spacing
    Box(
        modifier = modifier.fillMaxSize().padding(top = spacing.xl),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            text = stringResource(Res.string.addon_search_no_matches),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SeedingEmptyView(modifier: Modifier = Modifier) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    Box(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(dimensions.addonProgressSize))
            Text(
                text = stringResource(Res.string.addon_manager_seed_loading),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SeedFailedCard(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = DriftTheme.shapes.card,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.addon_manager_seed_failed_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onRetry,
                interactionSource = interactionSource,
                shape = DriftTheme.shapes.button,
                modifier = Modifier.driftFocusRing(isFocused, DriftTheme.shapes.button),
            ) {
                Text(
                    text = stringResource(Res.string.addon_manager_retry),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    onAddCinemeta: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    Box(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(
                text = stringResource(Res.string.addon_manager_empty_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.addon_manager_empty_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            OutlinedButton(
                onClick = onAddCinemeta,
                interactionSource = interactionSource,
                shape = DriftTheme.shapes.button,
                modifier = Modifier.driftFocusRing(isFocused, DriftTheme.shapes.button),
            ) {
                Text(stringResource(Res.string.addon_manager_add_cinemeta))
            }
        }
    }
}
