package com.drift.stream.presentation.home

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_manager_add_cinemeta
import com.drift.stream.resources.addon_manager_retry
import com.drift.stream.resources.addon_manager_seed_failed_title
import com.drift.stream.resources.addon_manager_seed_loading
import com.drift.stream.resources.home_btn_addons
import com.drift.stream.resources.home_no_catalog_addons
import com.drift.stream.resources.home_offline_banner
import com.drift.stream.resources.home_retry_all
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun HomeOfflineBanner(
    onRetryAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    var retryFocused by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth().padding(horizontal = spacing.xl, vertical = spacing.xs),
        shape = DriftTheme.shapes.card,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.home_offline_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(end = spacing.sm),
            )
            Button(
                onClick = onRetryAll,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { retryFocused = it.isFocused }
                        .driftFocusRing(focused = retryFocused, shape = DriftTheme.shapes.button),
            ) {
                Text(stringResource(Res.string.home_retry_all))
            }
        }
    }
}

@Composable
internal fun HomeNoAddonsEmptyView(
    seedFailed: Boolean,
    onRetrySeed: () -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var retryFocused by remember { mutableStateOf(false) }
    var addCinemetaFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            if (seedFailed) {
                Text(
                    text = stringResource(Res.string.addon_manager_seed_failed_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onRetrySeed,
                        shape = DriftTheme.shapes.button,
                        modifier =
                            Modifier
                                .onFocusChanged { retryFocused = it.isFocused }
                                .driftFocusRing(focused = retryFocused, shape = DriftTheme.shapes.button),
                    ) {
                        Text(stringResource(Res.string.addon_manager_retry))
                    }
                    OutlinedButton(
                        onClick = onOpenAddons,
                        shape = DriftTheme.shapes.button,
                        modifier =
                            Modifier
                                .onFocusChanged { addCinemetaFocused = it.isFocused }
                                .driftFocusRing(focused = addCinemetaFocused, shape = DriftTheme.shapes.button),
                    ) {
                        Text(stringResource(Res.string.addon_manager_add_cinemeta))
                    }
                }
            } else {
                CircularProgressIndicator(modifier = Modifier.size(dimensions.addonProgressSize))
                Text(
                    text = stringResource(Res.string.addon_manager_seed_loading),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun HomeNoCatalogsEmptyView(
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    var openAddonsFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(
                text = stringResource(Res.string.home_no_catalog_addons),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onOpenAddons,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .onFocusChanged { openAddonsFocused = it.isFocused }
                        .driftFocusRing(focused = openAddonsFocused, shape = DriftTheme.shapes.button),
            ) {
                Text(stringResource(Res.string.home_btn_addons))
            }
        }
    }
}
