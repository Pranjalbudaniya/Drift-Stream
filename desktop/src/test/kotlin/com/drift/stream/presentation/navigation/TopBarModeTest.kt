package com.drift.stream.presentation.navigation

import com.drift.stream.presentation.theme.tokens.TopBarSizeTokens
import org.junit.Test
import kotlin.test.assertEquals

class TopBarModeTest {
    @Test
    fun TB1_wideWidth_isFull() {
        val derivedFullThreshold =
            TopBarSizeTokens.CONTAINER_OVERHEAD_DP +
                TopBarSizeTokens.BRAND_WITH_NAME_DP +
                TopBarSizeTokens.LABELLED_ITEMS_DP +
                TopBarSizeTokens.SEARCH_MIN_DP
        assertEquals(946f, TOP_BAR_FULL_MIN_WIDTH_DP)
        assertEquals(derivedFullThreshold, TOP_BAR_FULL_MIN_WIDTH_DP)

        assertEquals(TopBarMode.FULL, topBarMode(TOP_BAR_FULL_MIN_WIDTH_DP))
        assertEquals(TopBarMode.FULL, topBarMode(TOP_BAR_FULL_MIN_WIDTH_DP + 1f))
        assertEquals(TopBarMode.FULL, topBarMode(960f))
    }

    @Test
    fun TB2_mediumWidth_isIconsOnly() {
        val derivedIconsOnlyThreshold =
            TopBarSizeTokens.CONTAINER_OVERHEAD_DP +
                TopBarSizeTokens.BRAND_WITH_NAME_DP +
                TopBarSizeTokens.ICON_ITEMS_DP +
                TopBarSizeTokens.SEARCH_MIN_DP
        assertEquals(644f, TOP_BAR_ICONS_ONLY_MIN_WIDTH_DP)
        assertEquals(derivedIconsOnlyThreshold, TOP_BAR_ICONS_ONLY_MIN_WIDTH_DP)

        assertEquals(TopBarMode.ICONS_ONLY, topBarMode(TOP_BAR_FULL_MIN_WIDTH_DP - 1f))
        assertEquals(TopBarMode.ICONS_ONLY, topBarMode(911f))
        assertEquals(TopBarMode.ICONS_ONLY, topBarMode(750f))
        assertEquals(TopBarMode.ICONS_ONLY, topBarMode(TOP_BAR_ICONS_ONLY_MIN_WIDTH_DP))
    }

    @Test
    fun TB3_narrowWidth_isIconsAndSearchButton() {
        assertEquals(532f, TOP_BAR_ICONS_AND_SEARCH_BUTTON_MIN_WIDTH_DP)
        assertEquals(
            TopBarMode.ICONS_AND_SEARCH_BUTTON,
            topBarMode(TOP_BAR_ICONS_ONLY_MIN_WIDTH_DP - 1f),
        )
        assertEquals(TopBarMode.ICONS_AND_SEARCH_BUTTON, topBarMode(640f))
        assertEquals(TopBarMode.ICONS_AND_SEARCH_BUTTON, topBarMode(320f))
    }
}
