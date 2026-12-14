package com.drift.stream.presentation.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import com.drift.stream.domain.model.DiscoverCatalog
import com.drift.stream.domain.model.FilterControl
import com.drift.stream.domain.model.GenreKind
import com.drift.stream.domain.model.TypeDisplay
import com.drift.stream.domain.model.filterControlOf
import com.drift.stream.domain.usecase.typeDisplay
import com.drift.stream.presentation.navigation.driftFocusRing
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.presentation.theme.tokens.icons.HomeIcons
import com.drift.stream.resources.Res
import com.drift.stream.resources.discover_filter_catalog_label
import com.drift.stream.resources.discover_filter_genre_label
import com.drift.stream.resources.discover_filter_type_label
import com.drift.stream.resources.discover_filter_year_label
import com.drift.stream.resources.discover_genre_all
import com.drift.stream.resources.discover_type_movie
import com.drift.stream.resources.discover_type_series
import com.drift.stream.resources.discover_year_all
import org.jetbrains.compose.resources.stringResource

private data class DiscoverDropdownOption<T>(
    val value: T,
    val label: String,
    val selected: Boolean,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscoverFilterBar(
    types: List<String>,
    selectedType: String?,
    onSelectType: (String) -> Unit,
    catalogs: List<DiscoverCatalog>,
    selectedCatalogKey: String?,
    onSelectCatalog: (String) -> Unit,
    genreUi: DiscoverGenreUi?,
    onSelectGenre: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    val catalogControl = filterControlOf(catalogs.size)
    val genreEntryCount =
        when {
            genreUi == null -> 0
            genreUi.isRequired -> genreUi.options.size
            else -> genreUi.options.size + 1
        }
    val genreControl = filterControlOf(genreEntryCount)

    if (types.isEmpty() && catalogControl == FilterControl.Hidden && genreControl == FilterControl.Hidden) {
        return
    }

    FlowRow(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xl, vertical = spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (types.isNotEmpty()) {
            TypeFilterGroup(
                types = types,
                selectedType = selectedType,
                onSelectType = onSelectType,
            )
        }
        CatalogFilterGroup(
            control = catalogControl,
            catalogs = catalogs,
            selectedCatalogKey = selectedCatalogKey,
            onSelectCatalog = onSelectCatalog,
        )
        if (genreUi != null && genreControl != FilterControl.Hidden) {
            GenreFilterGroup(
                control = genreControl,
                genreUi = genreUi,
                onSelectGenre = onSelectGenre,
            )
        }
    }
}

@Composable
private fun TypeFilterGroup(
    types: List<String>,
    selectedType: String?,
    onSelectType: (String) -> Unit,
) {
    val spacing = DriftTheme.spacing
    FilterLabeledSlot(label = stringResource(Res.string.discover_filter_type_label)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (type in types) {
                var chipFocused by remember { mutableStateOf(false) }
                val isSelected = type.equals(selectedType, ignoreCase = true)
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectType(type) },
                    label = {
                        Text(
                            text = discoverTypeLabel(type),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    shape = DriftTheme.shapes.chip,
                    modifier =
                        Modifier
                            .onFocusChanged { chipFocused = it.isFocused }
                            .driftFocusRing(focused = chipFocused, shape = DriftTheme.shapes.chip)
                            .pointerHoverIcon(PointerIcon.Hand),
                )
            }
        }
    }
}

@Composable
private fun CatalogFilterGroup(
    control: FilterControl,
    catalogs: List<DiscoverCatalog>,
    selectedCatalogKey: String?,
    onSelectCatalog: (String) -> Unit,
) {
    if (control == FilterControl.Hidden || catalogs.isEmpty()) return

    val label = stringResource(Res.string.discover_filter_catalog_label)
    FilterLabeledSlot(label = label) {
        when (control) {
            FilterControl.Hidden -> {}

            FilterControl.Text -> {
                Text(
                    text = catalogs.first().title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilterControl.Dropdown -> {
                val currentCatalog = catalogs.find { it.key == selectedCatalogKey } ?: catalogs.first()
                val options =
                    catalogs.map { catalog ->
                        DiscoverDropdownOption(
                            value = catalog.key,
                            label = catalog.title,
                            selected = catalog.key == selectedCatalogKey,
                        )
                    }
                DiscoverDropdownSelector(
                    selectedLabel = currentCatalog.title,
                    options = options,
                    onSelect = onSelectCatalog,
                )
            }
        }
    }
}

@Composable
private fun GenreFilterGroup(
    control: FilterControl,
    genreUi: DiscoverGenreUi,
    onSelectGenre: (String?) -> Unit,
) {
    val isYear = genreUi.kind == GenreKind.YEAR
    val groupLabel =
        stringResource(
            if (isYear) Res.string.discover_filter_year_label else Res.string.discover_filter_genre_label,
        )
    val allLabel = stringResource(if (isYear) Res.string.discover_year_all else Res.string.discover_genre_all)

    FilterLabeledSlot(label = groupLabel) {
        when (control) {
            FilterControl.Hidden -> {}

            FilterControl.Text -> {
                val singleText = if (genreUi.isRequired) genreUi.options.first() else allLabel
                Text(
                    text = singleText,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilterControl.Dropdown -> {
                val options: List<DiscoverDropdownOption<String?>> =
                    if (genreUi.isRequired) {
                        genreUi.options.map { option ->
                            DiscoverDropdownOption(
                                value = option,
                                label = option,
                                selected = option == genreUi.selectedGenre,
                            )
                        }
                    } else {
                        listOf(
                            DiscoverDropdownOption<String?>(
                                value = null,
                                label = allLabel,
                                selected = genreUi.selectedGenre == null,
                            ),
                        ) +
                            genreUi.options.map { option ->
                                DiscoverDropdownOption<String?>(
                                    value = option,
                                    label = option,
                                    selected = option == genreUi.selectedGenre,
                                )
                            }
                    }
                val selectedLabel = genreUi.selectedGenre ?: allLabel
                DiscoverDropdownSelector(
                    selectedLabel = selectedLabel,
                    options = options,
                    onSelect = onSelectGenre,
                )
            }
        }
    }
}

@Composable
private fun FilterLabeledSlot(
    label: String,
    content: @Composable () -> Unit,
) {
    val spacing = DriftTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

@Composable
private fun <T> DiscoverDropdownSelector(
    selectedLabel: String,
    options: List<DiscoverDropdownOption<T>>,
    onSelect: (T) -> Unit,
) {
    val spacing = DriftTheme.spacing
    val dimensions = DriftTheme.dimensions
    var expanded by remember { mutableStateOf(false) }
    var buttonFocused by remember { mutableStateOf(false) }

    Box {
        OutlinedButton(
            onClick = { expanded = true },
            shape = DriftTheme.shapes.chip,
            modifier =
                Modifier
                    .onFocusChanged { buttonFocused = it.isFocused }
                    .driftFocusRing(focused = buttonFocused, shape = DriftTheme.shapes.chip)
                    .pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(
                text = selectedLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(spacing.xs))
            Icon(
                imageVector = HomeIcons.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(dimensions.addonWarningIconSize),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            for (option in options) {
                var itemFocused by remember { mutableStateOf(false) }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        if (option.selected) {
                            Icon(
                                imageVector = HomeIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(dimensions.addonWarningIconSize),
                            )
                        } else {
                            Spacer(modifier = Modifier.size(dimensions.addonWarningIconSize))
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(option.value)
                    },
                    modifier =
                        Modifier
                            .onFocusChanged { itemFocused = it.isFocused }
                            .driftFocusRing(focused = itemFocused, shape = DriftTheme.shapes.button)
                            .pointerHoverIcon(PointerIcon.Hand),
                )
            }
        }
    }
}

@Composable
internal fun discoverTypeLabel(type: String): String =
    when (val display = typeDisplay(type)) {
        is TypeDisplay.Movie -> stringResource(Res.string.discover_type_movie)
        is TypeDisplay.Series -> stringResource(Res.string.discover_type_series)
        is TypeDisplay.Custom -> display.label
    }
