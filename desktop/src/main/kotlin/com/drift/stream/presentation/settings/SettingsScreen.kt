package com.drift.stream.presentation.settings

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.NavLayout
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.AccentSwatch
import com.drift.stream.presentation.theme.tokens.AccentTokens
import com.drift.stream.presentation.theme.tokens.BrandAccent
import com.drift.stream.presentation.theme.tokens.icons.NavIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.accent_default
import com.drift.stream.resources.nav_layout_icon_rail
import com.drift.stream.resources.nav_layout_sidebar
import com.drift.stream.resources.nav_layout_top_bar
import com.drift.stream.resources.settings_accent_title
import com.drift.stream.resources.settings_appearance_heading
import com.drift.stream.resources.settings_nav_layout_caption
import com.drift.stream.resources.settings_nav_layout_title
import com.drift.stream.resources.settings_theme_title
import com.drift.stream.resources.theme_mode_dark
import com.drift.stream.resources.theme_mode_light
import com.drift.stream.resources.theme_mode_system
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(spacing.xl),
    ) {
        Column(
            modifier = Modifier.widthIn(max = dimensions.settingsMaxWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            Text(
                text = stringResource(Res.string.settings_appearance_heading),
                style = MaterialTheme.typography.headlineSmall,
            )

            NavLayoutSection(
                selectedLayout = settings.navLayout,
                onSelect = { onEvent(SettingsEvent.SelectLayout(it)) },
            )

            HorizontalDivider(thickness = dimensions.dividerThickness)

            ThemeModeSection(
                selectedMode = settings.themeMode,
                onSelect = { onEvent(SettingsEvent.SelectMode(it)) },
            )

            HorizontalDivider(thickness = dimensions.dividerThickness)

            AccentColorSection(
                selectedArgb = settings.accentColor,
                onSelect = { onEvent(SettingsEvent.SelectAccent(it)) },
            )
        }
    }
}

@Composable
private fun NavLayoutSection(
    selectedLayout: NavLayout,
    onSelect: (NavLayout) -> Unit,
) {
    val spacing = DriftTheme.spacing

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text(
            text = stringResource(Res.string.settings_nav_layout_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(Res.string.settings_nav_layout_caption),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            NavLayout.entries.forEach { layout ->
                SettingsRadioRow(
                    label = stringResource(layout.labelRes()),
                    selected = layout == selectedLayout,
                    onClick = { onSelect(layout) },
                )
            }
        }
    }
}

@Composable
private fun ThemeModeSection(
    selectedMode: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
) {
    val spacing = DriftTheme.spacing

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Text(
            text = stringResource(Res.string.settings_theme_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            ThemeMode.entries.forEach { mode ->
                SettingsRadioRow(
                    label = stringResource(mode.labelRes()),
                    selected = mode == selectedMode,
                    onClick = { onSelect(mode) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentColorSection(
    selectedArgb: Long?,
    onSelect: (Long?) -> Unit,
) {
    val spacing = DriftTheme.spacing

    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Text(
            text = stringResource(Res.string.settings_accent_title),
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            DefaultAccentOption(
                selected = selectedArgb == null,
                onClick = { onSelect(null) },
            )
            AccentTokens.swatches.forEach { swatch ->
                AccentSwatchItem(
                    swatch = swatch,
                    selected = selectedArgb == swatch.argb,
                    onClick = { onSelect(swatch.argb) },
                )
            }
        }
    }
}

@Composable
private fun SettingsRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = DriftTheme.shapes.chip
    val spacing = DriftTheme.spacing

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .driftFocusRing(focused = isFocused, shape = shape)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun DefaultAccentOption(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(Res.string.accent_default)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = DriftTheme.shapes.button
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    val borderColor =
        if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline

    Surface(
        modifier =
            Modifier
                .driftFocusRing(focused = isFocused, shape = shape)
                .height(dimensions.swatchSize)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier =
                Modifier
                    .border(
                        width = dimensions.swatchSelectedBorderWidth,
                        color = borderColor,
                        shape = shape,
                    ).padding(horizontal = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(dimensions.accentDotSize)
                        .clip(CircleShape)
                        .background(BrandAccent),
            )
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            if (selected) {
                Icon(
                    imageVector = NavIcons.Check,
                    contentDescription = null,
                    modifier = Modifier.size(dimensions.swatchCheckSize),
                )
            }
        }
    }
}

@Composable
private fun AccentSwatchItem(
    swatch: AccentSwatch,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(swatch.nameRes)
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val dimensions = DriftTheme.dimensions
    val borderColor =
        if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent

    Box(
        modifier =
            Modifier
                .driftFocusRing(focused = isFocused, shape = CircleShape)
                .size(dimensions.swatchSize)
                .clip(CircleShape)
                .background(swatch.color)
                .border(
                    width = dimensions.swatchSelectedBorderWidth,
                    color = borderColor,
                    shape = CircleShape,
                ).semantics { contentDescription = label }
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.RadioButton,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = NavIcons.Check,
                contentDescription = null,
                tint = swatch.checkTint,
                modifier = Modifier.size(dimensions.swatchCheckSize),
            )
        }
    }
}

private fun NavLayout.labelRes(): StringResource =
    when (this) {
        NavLayout.SIDEBAR -> Res.string.nav_layout_sidebar
        NavLayout.TOP_BAR -> Res.string.nav_layout_top_bar
        NavLayout.ICON_RAIL -> Res.string.nav_layout_icon_rail
    }

private fun ThemeMode.labelRes(): StringResource =
    when (this) {
        ThemeMode.SYSTEM -> Res.string.theme_mode_system
        ThemeMode.LIGHT -> Res.string.theme_mode_light
        ThemeMode.DARK -> Res.string.theme_mode_dark
    }

@Preview
@Composable
internal fun SettingsScreenLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            SettingsScreen(settings = AppSettings(themeMode = ThemeMode.LIGHT), onEvent = {})
        }
    }
}

@Preview
@Composable
internal fun SettingsScreenDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            SettingsScreen(settings = AppSettings(themeMode = ThemeMode.DARK), onEvent = {})
        }
    }
}
