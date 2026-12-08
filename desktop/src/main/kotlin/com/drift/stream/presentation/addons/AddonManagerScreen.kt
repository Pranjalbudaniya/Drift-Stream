package com.drift.stream.presentation.addons

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drift.stream.domain.model.Addon
import com.drift.stream.domain.model.AddonCapabilities
import com.drift.stream.domain.model.AddonCategory
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.domain.model.AddonSource
import com.drift.stream.domain.model.ManifestHints
import com.drift.stream.domain.model.ResourceSpec
import com.drift.stream.domain.model.isBoardCatalog
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.domain.usecase.AddonFilters
import com.drift.stream.platform.ClipboardWriter
import com.drift.stream.platform.UrlOpener
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_banner_no_catalog
import com.drift.stream.resources.addon_banner_no_stream
import com.drift.stream.resources.addon_category_all
import com.drift.stream.resources.addon_category_catalogs
import com.drift.stream.resources.addon_category_chip_count
import com.drift.stream.resources.addon_category_other
import com.drift.stream.resources.addon_category_streams
import com.drift.stream.resources.addon_category_subtitles
import com.drift.stream.resources.addon_copy_failed
import com.drift.stream.resources.addon_dialog_cancel
import com.drift.stream.resources.addon_dialog_remove
import com.drift.stream.resources.addon_manager_add_button
import com.drift.stream.resources.addon_open_url_failed
import com.drift.stream.resources.addon_refreshing_progress
import com.drift.stream.resources.addon_remove_dialog_body
import com.drift.stream.resources.addon_remove_dialog_body_last_catalog
import com.drift.stream.resources.addon_remove_dialog_title
import com.drift.stream.resources.addon_search_clear
import com.drift.stream.resources.addon_search_placeholder
import com.drift.stream.resources.addon_toolbar_refresh_all
import com.drift.stream.resources.nav_addons
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AddonManagerRoute(
    modifier: Modifier = Modifier,
    viewModel: AddonManagerViewModel = koinViewModel(),
    urlOpener: UrlOpener = koinInject(),
    clipboard: ClipboardWriter = koinInject(),
    onTextInputFocusChange: (Boolean) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    AddonManagerScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        effects = viewModel.effects,
        urlOpener = urlOpener,
        clipboard = clipboard,
        modifier = modifier,
        onTextInputFocusChange = onTextInputFocusChange,
    )
}

@Composable
fun AddonManagerScreen(
    uiState: AddonManagerUiState,
    onEvent: (AddonManagerEvent) -> Unit,
    effects: Flow<AddonManagerEffect>,
    urlOpener: UrlOpener,
    clipboard: ClipboardWriter,
    modifier: Modifier = Modifier,
    onTextInputFocusChange: (Boolean) -> Unit = {},
) {
    val spacing = DriftTheme.spacing
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var filterFocused by remember { mutableStateOf(false) }
    val hasOpenDialog = uiState.addSheetState !is AddSheetState.Closed || uiState.removeTarget != null

    LaunchedEffect(filterFocused, hasOpenDialog) {
        onTextInputFocusChange(filterFocused || hasOpenDialog)
    }
    DisposableEffect(Unit) {
        onDispose { onTextInputFocusChange(false) }
    }

    LaunchedEffect(effects) {
        effects.collect { effect ->
            handleAddonEffect(
                effect = effect,
                snackbarHostState = snackbarHostState,
                urlOpener = urlOpener,
                clipboard = clipboard,
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            AddonManagerHeaderRow(uiState = uiState, onEvent = onEvent)

            AddonFilterAndChipsBar(
                uiState = uiState,
                onEvent = onEvent,
                onFilterFocusChange = { filterFocused = it },
            )

            if (!uiState.capabilities.hasStreams && uiState.addons.isNotEmpty()) {
                WarningBanner(message = stringResource(Res.string.addon_banner_no_stream))
            }
            if (!uiState.capabilities.hasCatalogs && uiState.addons.isNotEmpty()) {
                WarningBanner(message = stringResource(Res.string.addon_banner_no_catalog))
            }
            if (uiState.seedFailed) {
                SeedFailedCard(onRetry = { onEvent(AddonManagerEvent.RetrySeed) })
            }

            AddonManagerList(
                uiState = uiState,
                onEvent = onEvent,
                modifier = Modifier.weight(1f),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(spacing.lg),
        )
    }

    uiState.removeTarget?.let { target ->
        RemoveConfirmDialog(
            target = target,
            allAddons = uiState.addons,
            onConfirm = { onEvent(AddonManagerEvent.ConfirmRemove) },
            onCancel = { onEvent(AddonManagerEvent.CancelRemove) },
        )
    }

    AddAddonDialog(
        state = uiState.addSheetState,
        onEvent = onEvent,
        onOpenUrl = { url ->
            if (!urlOpener.open(url)) {
                scope.launch { snackbarHostState.showSnackbar(getString(Res.string.addon_open_url_failed)) }
            }
        },
    )
}

@Composable
private fun AddonManagerHeaderRow(
    uiState: AddonManagerUiState,
    onEvent: (AddonManagerEvent) -> Unit,
) {
    val spacing = DriftTheme.spacing
    val refreshInteraction = remember { MutableInteractionSource() }
    val refreshFocused by refreshInteraction.collectIsFocusedAsState()
    val addInteraction = remember { MutableInteractionSource() }
    val addFocused by addInteraction.collectIsFocusedAsState()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.nav_addons),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isRefreshing = uiState.isRefreshingAll
            OutlinedButton(
                onClick = { onEvent(AddonManagerEvent.RefreshAll) },
                enabled = !isRefreshing && uiState.addons.isNotEmpty(),
                interactionSource = refreshInteraction,
                shape = DriftTheme.shapes.button,
                modifier = Modifier.driftFocusRing(refreshFocused, DriftTheme.shapes.button),
            ) {
                val label =
                    if (isRefreshing) {
                        val progress = uiState.refreshProgress ?: (0 to 0)
                        stringResource(
                            Res.string.addon_refreshing_progress,
                            progress.first,
                            progress.second,
                        )
                    } else {
                        stringResource(Res.string.addon_toolbar_refresh_all)
                    }
                Text(label)
            }
            Button(
                onClick = { onEvent(AddonManagerEvent.OpenAdd()) },
                interactionSource = addInteraction,
                shape = DriftTheme.shapes.button,
                modifier = Modifier.driftFocusRing(addFocused, DriftTheme.shapes.button),
            ) {
                Text(stringResource(Res.string.addon_manager_add_button))
            }
        }
    }
}

@Composable
private fun AddonFilterAndChipsBar(
    uiState: AddonManagerUiState,
    onEvent: (AddonManagerEvent) -> Unit,
    onFilterFocusChange: (Boolean) -> Unit,
) {
    val spacing = DriftTheme.spacing
    val totalCount =
        if (uiState.searchQuery.isBlank()) {
            uiState.addons.size
        } else {
            AddonFilters.filterInstalled(uiState.addons, uiState.searchQuery, null).size
        }
    val categoryOptions =
        listOf(
            null to stringResource(Res.string.addon_category_all),
            AddonCategory.CATALOGS to stringResource(Res.string.addon_category_catalogs),
            AddonCategory.STREAMS to stringResource(Res.string.addon_category_streams),
            AddonCategory.SUBTITLES to stringResource(Res.string.addon_category_subtitles),
            AddonCategory.OTHER to stringResource(Res.string.addon_category_other),
        )

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = { onEvent(AddonManagerEvent.SearchQueryChanged(it)) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFilterFocusChange(it.isFocused) },
            placeholder = { Text(stringResource(Res.string.addon_search_placeholder)) },
            leadingIcon = {
                Icon(imageVector = NavIcons.Search, contentDescription = null)
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    val clearInteraction = remember { MutableInteractionSource() }
                    val clearFocused by clearInteraction.collectIsFocusedAsState()
                    IconButton(
                        onClick = { onEvent(AddonManagerEvent.ClearSearch) },
                        interactionSource = clearInteraction,
                        modifier = Modifier.driftFocusRing(clearFocused, DriftTheme.shapes.button),
                    ) {
                        Icon(
                            imageVector = AddonIcons.Close,
                            contentDescription = stringResource(Res.string.addon_search_clear),
                        )
                    }
                }
            },
            singleLine = true,
            shape = DriftTheme.shapes.button,
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            items(categoryOptions, key = { it.first?.name ?: "ALL" }) { (category, title) ->
                val count = if (category == null) totalCount else (uiState.categoryCounts[category] ?: 0)
                val chipInteraction = remember { MutableInteractionSource() }
                val chipFocused by chipInteraction.collectIsFocusedAsState()
                FilterChip(
                    selected = uiState.selectedCategory == category,
                    onClick = { onEvent(AddonManagerEvent.SelectCategory(category)) },
                    interactionSource = chipInteraction,
                    label = {
                        Text(
                            text = stringResource(Res.string.addon_category_chip_count, title, count),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    shape = DriftTheme.shapes.chip,
                    modifier = Modifier.driftFocusRing(chipFocused, DriftTheme.shapes.chip),
                )
            }
        }
    }
}

@Composable
private fun RemoveConfirmDialog(
    target: Addon,
    allAddons: List<Addon>,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val inputModality = LocalInputModality.current
    val cancelFocusRequester = remember { FocusRequester() }
    val targetHasBoardCatalog = target.enabled && target.manifest.catalogs.any { it.isBoardCatalog }
    val otherCatalogsCount =
        allAddons.count { addon ->
            addon.transportUrl != target.transportUrl &&
                addon.enabled &&
                addon.manifest.catalogs.any { it.isBoardCatalog }
        }
    val isLastCatalog = targetHasBoardCatalog && otherCatalogsCount == 0
    val bodyText =
        buildString {
            append(stringResource(Res.string.addon_remove_dialog_body))
            if (isLastCatalog) {
                append("\n\n")
                append(stringResource(Res.string.addon_remove_dialog_body_last_catalog))
            }
        }

    LaunchedEffect(Unit) {
        cancelFocusRequester.requestFocus()
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Surface(
            modifier =
                Modifier
                    .widthIn(max = dimensions.addonDialogMaxWidth)
                    .fillMaxWidth()
                    .trackInputModality(inputModality)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Escape) {
                            onCancel()
                            true
                        } else {
                            false
                        }
                    },
            shape = DriftTheme.shapes.card,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(spacing.lg),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Text(
                    text = stringResource(Res.string.addon_remove_dialog_title, target.manifest.name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
                ) {
                    val cancelInteraction = remember { MutableInteractionSource() }
                    val cancelFocused by cancelInteraction.collectIsFocusedAsState()
                    TextButton(
                        onClick = onCancel,
                        interactionSource = cancelInteraction,
                        shape = DriftTheme.shapes.button,
                        modifier =
                            Modifier
                                .focusRequester(cancelFocusRequester)
                                .driftFocusRing(cancelFocused, DriftTheme.shapes.button),
                    ) {
                        Text(stringResource(Res.string.addon_dialog_cancel))
                    }
                    val confirmInteraction = remember { MutableInteractionSource() }
                    val confirmFocused by confirmInteraction.collectIsFocusedAsState()
                    TextButton(
                        onClick = onConfirm,
                        interactionSource = confirmInteraction,
                        shape = DriftTheme.shapes.button,
                        modifier = Modifier.driftFocusRing(confirmFocused, DriftTheme.shapes.button),
                    ) {
                        Text(
                            text = stringResource(Res.string.addon_dialog_remove),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

private suspend fun handleAddonEffect(
    effect: AddonManagerEffect,
    snackbarHostState: SnackbarHostState,
    urlOpener: UrlOpener,
    clipboard: ClipboardWriter,
) {
    when (effect) {
        is AddonManagerEffect.ShowMessage -> {
            val message =
                when (effect.formatArgs.size) {
                    0 -> getString(effect.messageRes)
                    1 -> getString(effect.messageRes, effect.formatArgs[0])
                    else -> getString(effect.messageRes, effect.formatArgs[0], effect.formatArgs[1])
                }
            snackbarHostState.showSnackbar(message)
        }

        is AddonManagerEffect.CopyToClipboard -> {
            if (!clipboard.copy(effect.text)) {
                snackbarHostState.showSnackbar(getString(Res.string.addon_copy_failed))
            }
        }

        is AddonManagerEffect.OpenUrl -> {
            if (!urlOpener.open(effect.url)) {
                snackbarHostState.showSnackbar(getString(Res.string.addon_open_url_failed))
            }
        }
    }
}

@Preview
@Composable
internal fun AddonManagerScreenLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            AddonManagerScreen(
                uiState = previewAddonUiState(),
                onEvent = {},
                effects = emptyFlow(),
                urlOpener =
                    object : UrlOpener {
                        override fun open(url: String): Boolean = false
                    },
                clipboard =
                    object : ClipboardWriter {
                        override fun copy(text: String): Boolean = false
                    },
            )
        }
    }
}

@Preview
@Composable
internal fun AddonManagerScreenDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            AddonManagerScreen(
                uiState = previewAddonUiState(),
                onEvent = {},
                effects = emptyFlow(),
                urlOpener =
                    object : UrlOpener {
                        override fun open(url: String): Boolean = false
                    },
                clipboard =
                    object : ClipboardWriter {
                        override fun copy(text: String): Boolean = false
                    },
            )
        }
    }
}

private fun previewAddonUiState(): AddonManagerUiState =
    AddonManagerUiState(
        addons =
            listOf(
                Addon(
                    transportUrl = "https://v3-cinemeta.strem.io/manifest.json",
                    manifest =
                        AddonManifest(
                            id = "org.stremio.cinemeta",
                            version = "3.0.14",
                            name = "Cinemeta",
                            description = "Official movie and series directory",
                            logo = null,
                            background = null,
                            types = listOf("movie", "series"),
                            idPrefixes = listOf("tt"),
                            resources = listOf(ResourceSpec("catalog", null, null)),
                            catalogs = emptyList(),
                            behaviorHints =
                                ManifestHints(
                                    adult = false,
                                    p2p = false,
                                    configurable = false,
                                    configurationRequired = false,
                                ),
                        ),
                    enabled = true,
                    position = 0,
                    source = AddonSource.LOCAL,
                    installedAt = 0L,
                ),
            ),
        capabilities = AddonCapabilities(hasCatalogs = true, hasStreams = false),
    )
