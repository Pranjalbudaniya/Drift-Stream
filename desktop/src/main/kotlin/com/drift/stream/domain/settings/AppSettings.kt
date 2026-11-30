package com.drift.stream.domain.settings

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class NavLayout {
    SIDEBAR,
    TOP_BAR,
    ICON_RAIL,
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: Long? = null,
    val navLayout: NavLayout = NavLayout.SIDEBAR,
)
