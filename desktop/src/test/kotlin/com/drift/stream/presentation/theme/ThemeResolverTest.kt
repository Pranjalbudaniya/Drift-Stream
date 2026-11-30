package com.drift.stream.presentation.theme

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.drift.stream.domain.settings.AppSettings
import com.drift.stream.domain.settings.ThemeMode
import com.drift.stream.presentation.theme.tokens.BrandAccent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ThemeResolverTest {
    @Test
    fun TR1_modeSystem_followsSystemDark() {
        val lightScheme = resolveScheme(AppSettings(themeMode = ThemeMode.SYSTEM), systemDark = false)
        val darkScheme = resolveScheme(AppSettings(themeMode = ThemeMode.SYSTEM), systemDark = true)
        assertTrue(lightScheme.background.luminance() > darkScheme.background.luminance())
    }

    @Test
    fun TR2_modeLight_ignoresSystemDark() {
        val resolvedWhenSystemDark = resolveScheme(AppSettings(themeMode = ThemeMode.LIGHT), systemDark = true)
        val resolvedWhenSystemLight = resolveScheme(AppSettings(themeMode = ThemeMode.LIGHT), systemDark = false)
        assertEquals(resolvedWhenSystemLight.background, resolvedWhenSystemDark.background)
        assertTrue(resolvedWhenSystemDark.background.luminance() > 0.5f)
    }

    @Test
    fun TR3_modeDark_ignoresSystemLight() {
        val resolvedWhenSystemLight = resolveScheme(AppSettings(themeMode = ThemeMode.DARK), systemDark = false)
        val resolvedWhenSystemDark = resolveScheme(AppSettings(themeMode = ThemeMode.DARK), systemDark = true)
        assertEquals(resolvedWhenSystemDark.background, resolvedWhenSystemLight.background)
        assertTrue(resolvedWhenSystemLight.background.luminance() < 0.2f)
    }

    @Test
    fun TR4_nullAccent_usesBrandDefault() {
        val defaultScheme =
            resolveScheme(AppSettings(themeMode = ThemeMode.DARK, accentColor = null), systemDark = true)
        val explicitBrandScheme =
            resolveScheme(
                AppSettings(themeMode = ThemeMode.DARK, accentColor = BrandAccent.toArgb().toLong()),
                systemDark = true,
            )
        assertEquals(explicitBrandScheme.primary, defaultScheme.primary)
        assertEquals(explicitBrandScheme.surface, defaultScheme.surface)
    }

    @Test
    fun TR5_differentSeeds_giveDifferentPrimary() {
        val blueScheme =
            resolveScheme(
                AppSettings(themeMode = ThemeMode.DARK, accentColor = 0xFF2979C9L),
                systemDark = true,
            )
        val redScheme =
            resolveScheme(
                AppSettings(themeMode = ThemeMode.DARK, accentColor = 0xFFD32F4AL),
                systemDark = true,
            )
        assertNotEquals(blueScheme.primary, redScheme.primary)
    }

    @Test
    fun TR6_darkAndLight_differInBackgroundLuminance() {
        val light = resolveScheme(AppSettings(themeMode = ThemeMode.LIGHT), systemDark = false)
        val dark = resolveScheme(AppSettings(themeMode = ThemeMode.DARK), systemDark = false)
        assertTrue(light.background.luminance() - dark.background.luminance() > 0.5f)
    }
}
