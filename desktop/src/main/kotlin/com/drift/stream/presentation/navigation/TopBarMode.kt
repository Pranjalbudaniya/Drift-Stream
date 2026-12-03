package com.drift.stream.presentation.navigation

import com.drift.stream.presentation.theme.tokens.TopBarSizeTokens

enum class TopBarMode {
    FULL,
    ICONS_ONLY,
    ICONS_AND_SEARCH_BUTTON,
}

const val TOP_BAR_FULL_MIN_WIDTH_DP =
    TopBarSizeTokens.CONTAINER_OVERHEAD_DP +
        TopBarSizeTokens.BRAND_WITH_NAME_DP +
        TopBarSizeTokens.LABELLED_ITEMS_DP +
        TopBarSizeTokens.SEARCH_MIN_DP

const val TOP_BAR_ICONS_ONLY_MIN_WIDTH_DP =
    TopBarSizeTokens.CONTAINER_OVERHEAD_DP +
        TopBarSizeTokens.BRAND_WITH_NAME_DP +
        TopBarSizeTokens.ICON_ITEMS_DP +
        TopBarSizeTokens.SEARCH_MIN_DP

const val TOP_BAR_ICONS_AND_SEARCH_BUTTON_MIN_WIDTH_DP =
    TopBarSizeTokens.CONTAINER_OVERHEAD_DP +
        TopBarSizeTokens.BRAND_WITH_NAME_DP +
        TopBarSizeTokens.ICON_ITEMS_DP +
        TopBarSizeTokens.SEARCH_BUTTON_DP

fun topBarMode(availableWidthDp: Float): TopBarMode =
    when {
        availableWidthDp >= TOP_BAR_FULL_MIN_WIDTH_DP -> TopBarMode.FULL
        availableWidthDp >= TOP_BAR_ICONS_ONLY_MIN_WIDTH_DP -> TopBarMode.ICONS_ONLY
        else -> TopBarMode.ICONS_AND_SEARCH_BUTTON
    }
