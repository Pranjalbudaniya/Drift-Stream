package com.drift.stream.presentation.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.placeholder_coming_soon
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlaceholderScreen(
    destination: Destination,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(destination.labelRes())
    val spacing = DriftTheme.spacing

    Column(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = destination.icon(),
            contentDescription = null,
            modifier = Modifier.size(DriftTheme.dimensions.heroIconSize),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(Res.string.placeholder_coming_soon, title),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview
@Composable
internal fun PlaceholderScreenLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            PlaceholderScreen(destination = Destination.HOME)
        }
    }
}

@Preview
@Composable
internal fun PlaceholderScreenDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            PlaceholderScreen(destination = Destination.HOME)
        }
    }
}
