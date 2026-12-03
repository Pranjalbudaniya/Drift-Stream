package com.drift.stream.presentation.theme.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class Dimensions(
    val sidebarWidth: Dp = 220.dp,
    val iconRailCollapsedWidth: Dp = 72.dp,
    val iconRailExpandedWidth: Dp = 220.dp,
    val searchFieldWidth: Dp = 240.dp,
    val navItemHeight: Dp = 44.dp,
    val navIconSize: Dp = 20.dp,
    val heroIconSize: Dp = 48.dp,
    val focusRingWidth: Dp = 2.dp,
    val focusRingOffset: Dp = 2.dp,
    val swatchSize: Dp = 40.dp,
    val swatchSelectedBorderWidth: Dp = 2.dp,
    val swatchCheckSize: Dp = 18.dp,
    val accentDotSize: Dp = 14.dp,
    val settingsMaxWidth: Dp = 680.dp,
    val dividerThickness: Dp = 1.dp,
)

val LocalDimensions = staticCompositionLocalOf { Dimensions() }
