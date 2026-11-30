package com.drift.stream.presentation.theme.tokens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.drift.stream.resources.Res
import com.drift.stream.resources.accent_amber
import com.drift.stream.resources.accent_blue
import com.drift.stream.resources.accent_cyan
import com.drift.stream.resources.accent_green
import com.drift.stream.resources.accent_indigo
import com.drift.stream.resources.accent_lime
import com.drift.stream.resources.accent_neutral
import com.drift.stream.resources.accent_orange
import com.drift.stream.resources.accent_pink
import com.drift.stream.resources.accent_red
import com.drift.stream.resources.accent_teal
import com.drift.stream.resources.accent_violet
import org.jetbrains.compose.resources.StringResource

private const val ARGB_UNSIGNED_MASK = 0xFFFFFFFFL
private const val LIGHT_CHECK_LUMINANCE_THRESHOLD = 0.5f
private val LightSwatchCheckTint = Color(0xFF111111)
private val DarkSwatchCheckTint = Color(0xFFFFFFFF)

val BrandAccent = Color(0xFF6D5EF5)

data class AccentSwatch(
    val id: String,
    val nameRes: StringResource,
    val color: Color,
) {
    val argb: Long
        get() = color.toArgb().toLong() and ARGB_UNSIGNED_MASK

    val checkTint: Color
        get() = if (color.luminance() > LIGHT_CHECK_LUMINANCE_THRESHOLD) LightSwatchCheckTint else DarkSwatchCheckTint
}

object AccentTokens {
    val swatches: List<AccentSwatch> =
        listOf(
            AccentSwatch("violet", Res.string.accent_violet, BrandAccent),
            AccentSwatch("indigo", Res.string.accent_indigo, Color(0xFF3F51B5)),
            AccentSwatch("blue", Res.string.accent_blue, Color(0xFF2979C9)),
            AccentSwatch("cyan", Res.string.accent_cyan, Color(0xFF00ACC1)),
            AccentSwatch("teal", Res.string.accent_teal, Color(0xFF00897B)),
            AccentSwatch("green", Res.string.accent_green, Color(0xFF2E8B57)),
            AccentSwatch("lime", Res.string.accent_lime, Color(0xFF8BC34A)),
            AccentSwatch("amber", Res.string.accent_amber, Color(0xFFFFB300)),
            AccentSwatch("orange", Res.string.accent_orange, Color(0xFFF57C00)),
            AccentSwatch("red", Res.string.accent_red, Color(0xFFD32F4A)),
            AccentSwatch("pink", Res.string.accent_pink, Color(0xFFE91E8C)),
            AccentSwatch("neutral", Res.string.accent_neutral, Color(0xFF808080)),
        )
}
