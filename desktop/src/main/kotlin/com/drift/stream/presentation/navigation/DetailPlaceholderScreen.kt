package com.drift.stream.presentation.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.tooling.preview.Preview
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.theme.DriftTheme
import com.drift.stream.resources.Res
import com.drift.stream.resources.action_back
import com.drift.stream.resources.detail_placeholder_body
import org.jetbrains.compose.resources.stringResource

@Composable
fun DetailPlaceholderScreen(
    name: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = DriftTheme.spacing
    var backFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize().padding(spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(Res.string.detail_placeholder_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        Button(
            onClick = onBack,
            shape = DriftTheme.shapes.button,
            modifier =
                Modifier
                    .onFocusChanged { backFocused = it.isFocused }
                    .driftFocusRing(focused = backFocused, shape = DriftTheme.shapes.button),
        ) {
            Text(stringResource(Res.string.action_back))
        }
    }
}

@Preview
@Composable
internal fun DetailPlaceholderScreenLightPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.LIGHT)) {
        Surface {
            DetailPlaceholderScreen(name = "Dune", onBack = {})
        }
    }
}

@Preview
@Composable
internal fun DetailPlaceholderScreenDarkPreview() {
    DriftTheme(settings = AppSettings(themeMode = ThemeMode.DARK)) {
        Surface {
            DetailPlaceholderScreen(name = "Dune", onBack = {})
        }
    }
}
