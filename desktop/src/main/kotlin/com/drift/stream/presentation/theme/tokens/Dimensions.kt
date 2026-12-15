package com.drift.stream.presentation.theme.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object TopBarSizeTokens {
    const val CONTAINER_OVERHEAD_DP = 40f
    const val BRAND_WITH_NAME_DP = 136f
    const val LABELLED_ITEMS_DP = 610f
    const val ICON_ITEMS_DP = 308f
    const val SEARCH_MIN_DP = 160f
    const val SEARCH_BUTTON_DP = 48f
}

@Immutable
data class Dimensions(
    val sidebarWidth: Dp = 220.dp,
    val iconRailWidth: Dp = 72.dp,
    val sidebarLogoSize: Dp = 36.dp,
    val topBarLogoSize: Dp = 32.dp,
    val iconRailLogoSize: Dp = 40.dp,
    val iconRailItemHeight: Dp = 60.dp,
    val iconRailPillWidth: Dp = 48.dp,
    val iconRailPillHeight: Dp = 32.dp,
    val iconRailLabelHeight: Dp = 18.dp,
    val topBarIconItemWidth: Dp = 48.dp,
    val searchFieldWidth: Dp = 240.dp,
    val topBarSearchMinWidth: Dp = TopBarSizeTokens.SEARCH_MIN_DP.dp,
    val searchButtonSize: Dp = 44.dp,
    val searchRecentsWidth: Dp = 320.dp,
    val searchRecentsMaxHeight: Dp = 360.dp,
    val searchRecentsItemHeight: Dp = 40.dp,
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
    val addonLogoSize: Dp = 48.dp,
    val addonActionIconSize: Dp = 20.dp,
    val addonWarningIconSize: Dp = 18.dp,
    val addonProgressSize: Dp = 24.dp,
    val addonDialogMaxWidth: Dp = 520.dp,
    val addonListBottomPadding: Dp = 48.dp,
    val posterRowImageHeight: Dp = 264.dp,
    val posterCardWidth: Dp = 176.dp,
    val posterSquareWidth: Dp = 264.dp,
    val posterLandscapeWidth: Dp = 469.dp,
    val posterProgressHeight: Dp = 4.dp,
    val posterRemoveButtonSize: Dp = 28.dp,
    val posterRemoveIconSize: Dp = 16.dp,
    val posterBadgeSize: Dp = 24.dp,
    val posterBadgeIconSize: Dp = 14.dp,
    val homePagingButtonSize: Dp = 36.dp,
    val homePagingIconSize: Dp = 20.dp,
    val homeRefreshButtonSize: Dp = 40.dp,
    val homeRefreshProgressSize: Dp = 20.dp,
    val homeRatingIconSize: Dp = 14.dp,
    val probeWindowWidth: Dp = 760.dp,
    val probeWindowHeight: Dp = 640.dp,
    val probeTargetHeight: Dp = 140.dp,
    val probeBorderWidth: Dp = 1.dp,
    val rowScrollPxPerUnit: Dp = ROW_SCROLL_PX_PER_UNIT,
    val hoverCardWidth: Dp = HOVER_CARD_WIDTH,
    val hoverCardImageHeight: Dp = 180.dp,
    val hoverCardAnchorGap: Dp = 8.dp,
    val hoverCardViewportMargin: Dp = 12.dp,
    val detailContentMaxWidth: Dp = 1120.dp,
    val detailPosterOverlap: Dp = 88.dp,
    val detailPosterShadowElevation: Dp = 6.dp,
    val detailHeaderGap: Dp = 24.dp,
    val detailSplitButtonGap: Dp = 2.dp,
    val detailRefreshBarHeight: Dp = 3.dp,
    val detailProgressBarHeight: Dp = 4.dp,
    val detailEpisodeThumbWidth: Dp = 144.dp,
    val detailEpisodeThumbHeight: Dp = 81.dp,
    val detailEpisodeRowMinHeight: Dp = 96.dp,
    val detailCheckButtonSize: Dp = 40.dp,
    val detailCheckIconSize: Dp = 20.dp,
    val detailActionIconSize: Dp = 18.dp,
    val detailChipBorderWidth: Dp = 1.dp,
    val detailDialogMaxWidth: Dp = 560.dp,
    val detailDialogListMaxHeight: Dp = 420.dp,
    val detailErrorCardMaxWidth: Dp = 480.dp,
    val detailSkeletonTitleWidth: Dp = 280.dp,
    val detailSkeletonTitleHeight: Dp = 32.dp,
    val detailSkeletonSubtitleWidth: Dp = 220.dp,
    val detailSkeletonSubtitleHeight: Dp = 18.dp,
    val detailSkeletonButtonWidth: Dp = 112.dp,
    val detailSkeletonButtonHeight: Dp = 40.dp,
    val detailSkeletonLineHeight: Dp = 14.dp,
)

val ROW_SCROLL_PX_PER_UNIT: Dp = 96.dp
val ROW_X11_STEP_DP: Dp = 48.dp
val HOVER_CARD_WIDTH: Dp = 320.dp
const val HOVER_CARD_DELAY_MS: Long = 450L
const val HOVER_CARD_GRACE_MS: Long = 200L
const val HOVER_CARD_TITLE_MAX_LINES: Int = 2
const val HOVER_CARD_DESC_MAX_LINES: Int = 4
const val HOVER_CARD_MAX_GENRES: Int = 3

val LocalDimensions = staticCompositionLocalOf { Dimensions() }
