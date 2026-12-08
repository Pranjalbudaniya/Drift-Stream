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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drift.stream.domain.model.AddonManifest
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.LocalInputModality
import com.drift.stream.presentation.theme.tokens.icons.AddonIcons
import com.drift.stream.presentation.theme.trackInputModality
import com.drift.stream.resources.Res
import com.drift.stream.resources.addon_add_sheet_title
import com.drift.stream.resources.addon_already_installed_banner
import com.drift.stream.resources.addon_badge_18_plus
import com.drift.stream.resources.addon_badge_config_required
import com.drift.stream.resources.addon_badge_p2p
import com.drift.stream.resources.addon_btn_check
import com.drift.stream.resources.addon_btn_install
import com.drift.stream.resources.addon_btn_paste
import com.drift.stream.resources.addon_btn_update
import com.drift.stream.resources.addon_catalogs_count
import com.drift.stream.resources.addon_checking_loading
import com.drift.stream.resources.addon_config_required_warning
import com.drift.stream.resources.addon_dialog_cancel
import com.drift.stream.resources.addon_http_warning
import com.drift.stream.resources.addon_installing_loading
import com.drift.stream.resources.addon_open_config
import com.drift.stream.resources.addon_unusable_warning
import com.drift.stream.resources.addon_url_adult_blocked
import com.drift.stream.resources.addon_url_label
import com.drift.stream.resources.addon_url_placeholder
import org.jetbrains.compose.resources.stringResource
import java.awt.GraphicsEnvironment
import java.awt.HeadlessException
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.IOException

private const val PREVIEW_DESC_MAX_LINES = 3
private const val WARNING_BG_ALPHA = 0.15f

@Composable
fun AddAddonDialog(
    state: AddSheetState,
    onEvent: (AddonManagerEvent) -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state is AddSheetState.Closed) return

    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val inputModality = LocalInputModality.current

    Dialog(
        onDismissRequest = { onEvent(AddonManagerEvent.DismissAddSheet) },
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Surface(
            modifier =
                modifier
                    .widthIn(max = dimensions.addonDialogMaxWidth)
                    .fillMaxWidth()
                    .trackInputModality(inputModality)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Escape) {
                            onEvent(AddonManagerEvent.DismissAddSheet)
                            true
                        } else {
                            false
                        }
                    },
            shape = DriftTheme.shapes.card,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(spacing.lg)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.addon_add_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    val cancelInteraction = remember { MutableInteractionSource() }
                    val cancelFocused by cancelInteraction.collectIsFocusedAsState()
                    TextButton(
                        onClick = { onEvent(AddonManagerEvent.DismissAddSheet) },
                        interactionSource = cancelInteraction,
                        shape = DriftTheme.shapes.button,
                        modifier = Modifier.driftFocusRing(cancelFocused, DriftTheme.shapes.button),
                    ) {
                        Text(stringResource(Res.string.addon_dialog_cancel))
                    }
                }

                when (state) {
                    is AddSheetState.Input -> {
                        InputDialogContent(state = state, onEvent = onEvent)
                    }

                    is AddSheetState.Checking -> {
                        LoadingDialogContent(text = stringResource(Res.string.addon_checking_loading))
                    }

                    is AddSheetState.Preview -> {
                        PreviewCard(
                            preview = state,
                            onInstall = { onEvent(AddonManagerEvent.Install) },
                            onOpenUrl = onOpenUrl,
                        )
                    }

                    is AddSheetState.Installing -> {
                        LoadingDialogContent(text = stringResource(Res.string.addon_installing_loading))
                    }

                    AddSheetState.Closed -> {}
                }
            }
        }
    }
}

@Composable
private fun formatAddonError(error: AddonErrorText): String =
    when (error.formatArgs.size) {
        0 -> stringResource(error.resId)
        1 -> stringResource(error.resId, error.formatArgs[0])
        else -> stringResource(error.resId, error.formatArgs[0], error.formatArgs[1])
    }

@Composable
private fun InputDialogContent(
    state: AddSheetState.Input,
    onEvent: (AddonManagerEvent) -> Unit,
) {
    val spacing = DriftTheme.spacing
    val urlFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        urlFocusRequester.requestFocus()
    }

    OutlinedTextField(
        value = state.url,
        onValueChange = { onEvent(AddonManagerEvent.UrlChanged(it)) },
        modifier =
            Modifier
                .fillMaxWidth()
                .focusRequester(urlFocusRequester)
                .onPreviewKeyEvent { keyEvent ->
                    if (
                        keyEvent.type == KeyEventType.KeyDown &&
                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                    ) {
                        onEvent(AddonManagerEvent.Check)
                        true
                    } else {
                        false
                    }
                },
        singleLine = true,
        label = { Text(stringResource(Res.string.addon_url_label)) },
        placeholder = { Text(stringResource(Res.string.addon_url_placeholder)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onEvent(AddonManagerEvent.Check) }),
        isError = state.error != null,
        supportingText = {
            state.error?.let { err ->
                Text(text = formatAddonError(err), color = MaterialTheme.colorScheme.error)
            }
        },
        shape = DriftTheme.shapes.button,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.End),
    ) {
        val pasteInteraction = remember { MutableInteractionSource() }
        val pasteFocused by pasteInteraction.collectIsFocusedAsState()
        OutlinedButton(
            onClick = {
                val clipText = readClipboardText()
                if (clipText.isNotEmpty()) {
                    onEvent(AddonManagerEvent.UrlChanged(clipText))
                }
            },
            interactionSource = pasteInteraction,
            shape = DriftTheme.shapes.button,
            modifier = Modifier.driftFocusRing(pasteFocused, DriftTheme.shapes.button),
        ) {
            Text(stringResource(Res.string.addon_btn_paste))
        }

        val checkInteraction = remember { MutableInteractionSource() }
        val checkFocused by checkInteraction.collectIsFocusedAsState()
        Button(
            onClick = { onEvent(AddonManagerEvent.Check) },
            enabled = state.url.isNotBlank(),
            interactionSource = checkInteraction,
            shape = DriftTheme.shapes.button,
            modifier = Modifier.driftFocusRing(checkFocused, DriftTheme.shapes.button),
        ) {
            Text(stringResource(Res.string.addon_btn_check))
        }
    }
}

@Composable
private fun LoadingDialogContent(text: String) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.xl),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(dimensions.addonProgressSize))
        Spacer(modifier = Modifier.width(spacing.md))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun PreviewCard(
    preview: AddSheetState.Preview,
    onInstall: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val manifest = preview.manifest
    val installInteraction = remember { MutableInteractionSource() }
    val installFocused by installInteraction.collectIsFocusedAsState()

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = DriftTheme.shapes.card,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AddonLogo(addonName = manifest.name)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(spacing.xxs),
                ) {
                    Text(
                        text = manifest.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "v${manifest.version} • ${preview.displayHost}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (manifest.description.isNotBlank()) {
                Text(
                    text = manifest.description,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = PREVIEW_DESC_MAX_LINES,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            PreviewFlowChips(manifest = manifest)

            if (preview.alreadyInstalled) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(DriftTheme.shapes.card)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(spacing.sm),
                ) {
                    Text(
                        text = stringResource(Res.string.addon_already_installed_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (preview.isHttp) {
                WarningBanner(message = stringResource(Res.string.addon_http_warning))
            }

            if (manifest.behaviorHints.configurationRequired) {
                WarningBanner(
                    message = stringResource(Res.string.addon_config_required_warning),
                    actionLabel = stringResource(Res.string.addon_open_config),
                    onAction = {
                        val configUrl = "${preview.transportUrl.removeSuffix("/")}/configure"
                        onOpenUrl(configUrl)
                    },
                )
            }

            if (preview.isAdultBlocked) {
                WarningBanner(
                    message = stringResource(Res.string.addon_url_adult_blocked),
                    isError = true,
                )
            }

            if (!preview.usable) {
                WarningBanner(
                    message = stringResource(Res.string.addon_unusable_warning),
                    isError = true,
                )
            }

            val buttonLabel =
                if (preview.alreadyInstalled) {
                    stringResource(Res.string.addon_btn_update)
                } else {
                    stringResource(Res.string.addon_btn_install)
                }

            Button(
                onClick = onInstall,
                enabled = preview.usable && !preview.isAdultBlocked,
                interactionSource = installInteraction,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .driftFocusRing(installFocused, DriftTheme.shapes.button),
            ) {
                Text(buttonLabel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewFlowChips(
    manifest: AddonManifest,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        for (type in manifest.types) {
            BadgeChip(label = type, isWarning = false)
        }
        for (resource in manifest.resources) {
            BadgeChip(label = resource.name, isWarning = false)
        }
        if (manifest.catalogs.isNotEmpty()) {
            BadgeChip(
                label = stringResource(Res.string.addon_catalogs_count, manifest.catalogs.size),
                isWarning = false,
            )
        }
        if (manifest.behaviorHints.adult) {
            BadgeChip(label = stringResource(Res.string.addon_badge_18_plus), isWarning = true)
        }
        if (manifest.behaviorHints.p2p) {
            BadgeChip(label = stringResource(Res.string.addon_badge_p2p), isWarning = false)
        }
        if (manifest.behaviorHints.configurationRequired) {
            BadgeChip(label = stringResource(Res.string.addon_badge_config_required), isWarning = true)
        }
    }
}

@Composable
private fun BadgeChip(
    label: String,
    isWarning: Boolean,
) {
    val bg =
        if (isWarning) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        }
    val fg =
        if (isWarning) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        }
    Box(
        modifier =
            Modifier
                .clip(DriftTheme.shapes.chip)
                .background(bg)
                .padding(horizontal = DriftTheme.spacing.sm, vertical = DriftTheme.spacing.xxs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
        )
    }
}

@Composable
fun WarningBanner(
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val bg =
        if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            DriftTheme.extended.warning.copy(alpha = WARNING_BG_ALPHA)
        }
    val fg =
        if (isError) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            DriftTheme.extended.warning
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(DriftTheme.shapes.card)
                .background(bg)
                .padding(spacing.sm),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AddonIcons.Warning,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(dimensions.addonActionIconSize),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = fg,
                modifier = Modifier.weight(1f),
            )
        }
        if (actionLabel != null && onAction != null) {
            val actionInteraction = remember { MutableInteractionSource() }
            val actionFocused by actionInteraction.collectIsFocusedAsState()
            TextButton(
                onClick = onAction,
                interactionSource = actionInteraction,
                shape = DriftTheme.shapes.button,
                modifier =
                    Modifier
                        .align(Alignment.End)
                        .driftFocusRing(actionFocused, DriftTheme.shapes.button),
            ) {
                Text(text = actionLabel, color = fg, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun readClipboardText(): String {
    if (GraphicsEnvironment.isHeadless()) return ""
    return try {
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        val data = clipboard.getData(DataFlavor.stringFlavor) as? String
        data?.trim().orEmpty()
    } catch (_: HeadlessException) {
        ""
    } catch (_: IllegalStateException) {
        ""
    } catch (_: UnsupportedFlavorException) {
        ""
    } catch (_: IOException) {
        ""
    }
}
