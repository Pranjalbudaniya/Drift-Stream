package com.drift.stream.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.theme.tokens.BrandAccent
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme

/**
 * Ported from Android `presentation/theme/ThemeResolver.kt` (dynamic color and AMOLED
 * branches excluded in PC01; low-chroma seeds fall back to [PaletteStyle.Content]).
 */
fun isDarkTheme(
    mode: ThemeMode,
    systemDark: Boolean,
): Boolean =
    when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

fun accentSeed(accent: Long?): Color =
    if (accent == null) {
        BrandAccent
    } else {
        Color(accent.toInt()).copy(alpha = 1f)
    }

fun schemeFromAccent(
    seed: Color,
    dark: Boolean,
): ColorScheme {
    val normalized = normalizeSeed(seed)
    val style = if (isLowChroma(normalized)) PaletteStyle.Content else PaletteStyle.Fidelity
    return dynamicColorScheme(
        seedColor = normalized,
        isDark = dark,
        isAmoled = false,
        style = style,
    )
}

fun resolveScheme(
    settings: AppSettings,
    systemDark: Boolean,
): ColorScheme {
    val dark = isDarkTheme(settings.themeMode, systemDark)
    val seed = accentSeed(settings.accentColor)
    return schemeFromAccent(seed = seed, dark = dark)
}
