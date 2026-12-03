package com.drift.stream.domain.settings

import kotlinx.coroutines.flow.Flow

interface AppSettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setAccentColor(argb: Long?)

    suspend fun setNavLayout(layout: NavLayout)
}
