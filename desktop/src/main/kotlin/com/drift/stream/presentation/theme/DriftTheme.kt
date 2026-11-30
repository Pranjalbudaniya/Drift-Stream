package com.drift.stream.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.presentation.theme.tokens.DarkExtendedColors
import com.drift.stream.presentation.theme.tokens.Dimensions
import com.drift.stream.presentation.theme.tokens.Elevation
import com.drift.stream.presentation.theme.tokens.ExtendedColors
import com.drift.stream.presentation.theme.tokens.LightExtendedColors
import com.drift.stream.presentation.theme.tokens.LocalDimensions
import com.drift.stream.presentation.theme.tokens.LocalDriftShapes
import com.drift.stream.presentation.theme.tokens.LocalElevation
import com.drift.stream.presentation.theme.tokens.LocalExtendedColors
import com.drift.stream.presentation.theme.tokens.LocalMotion
import com.drift.stream.presentation.theme.tokens.LocalSpacing
import com.drift.stream.presentation.theme.tokens.Motion
import com.drift.stream.presentation.theme.tokens.Shapes
import com.drift.stream.presentation.theme.tokens.Spacing
import com.drift.stream.presentation.theme.tokens.driftShapes
import com.drift.stream.presentation.theme.tokens.driftTypography
import com.drift.stream.presentation.theme.tokens.materialShapes

/**
 * Ported from Android `presentation/theme/Theme.kt` (`NexusTheme`).
 */
@Composable
fun DriftTheme(
    settings: AppSettings = AppSettings(),
    systemDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val dark = isDarkTheme(settings.themeMode, systemDark)
    val colorScheme =
        remember(settings.themeMode, settings.accentColor, systemDark) {
            resolveScheme(settings = settings, systemDark = systemDark)
        }
    val extendedColors = if (dark) DarkExtendedColors else LightExtendedColors
    val shapes = remember { driftShapes() }
    val materialShapes = remember { materialShapes() }
    val typography = remember { driftTypography() }

    CompositionLocalProvider(
        LocalExtendedColors provides extendedColors,
        LocalSpacing provides Spacing(),
        LocalDimensions provides Dimensions(),
        LocalDriftShapes provides shapes,
        LocalMotion provides Motion(),
        LocalElevation provides Elevation(),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = materialShapes,
            content = content,
        )
    }
}

object DriftTheme {
    val spacing: Spacing
        @Composable get() = LocalSpacing.current

    val dimensions: Dimensions
        @Composable get() = LocalDimensions.current

    val shapes: Shapes
        @Composable get() = LocalDriftShapes.current

    val extended: ExtendedColors
        @Composable get() = LocalExtendedColors.current

    val motion: Motion
        @Composable get() = LocalMotion.current

    val elevation: Elevation
        @Composable get() = LocalElevation.current
}
